package id.periyadi.pydroid.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.File
import kotlin.coroutines.coroutineContext

/** Satu item di penyimpanan cloud (lewat Storage Access Framework / aplikasi cloud terpasang). */
data class CloudNode(
    val tree: Uri,
    val docId: String,
    val name: String,
    val mime: String,
    val size: Long,
    val modified: Long,
    val flags: Int,
) {
    val isDir: Boolean get() = mime == Document.MIME_TYPE_DIR
    val uri: Uri get() = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
    val canDelete: Boolean get() = (flags and Document.FLAG_SUPPORTS_DELETE) != 0
    val canRename: Boolean get() = (flags and Document.FLAG_SUPPORTS_RENAME) != 0
}

data class CloudRoot(val tree: Uri, val label: String, val app: String)

/**
 * Akses cloud lewat aplikasi cloud yang terpasang (OneDrive, Dropbox, Nextcloud, dll.).
 * Login & sinkron ditangani aplikasi cloud-nya; PY-Droid hanya memakai izin folder yang Anda pilih.
 */
object CloudOps {
    private val projection = arrayOf(
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS,
    )

    fun roots(ctx: Context): List<CloudRoot> = ctx.contentResolver.persistedUriPermissions
        .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) }
        .map { p ->
            val u = p.uri
            val auth = u.authority ?: ""
            val app = try {
                ctx.packageManager.resolveContentProvider(auth, 0)?.loadLabel(ctx.packageManager)?.toString()
            } catch (_: Throwable) { null } ?: auth
            val name = try { node(ctx, u, DocumentsContract.getTreeDocumentId(u))?.name } catch (_: Throwable) { null }
            CloudRoot(u, name ?: app, app)
        }

    fun connect(ctx: Context, tree: Uri) {
        ctx.contentResolver.takePersistableUriPermission(
            tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
    }

    fun disconnect(ctx: Context, tree: Uri) {
        runCatching {
            ctx.contentResolver.releasePersistableUriPermission(
                tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }

    fun rootDocId(tree: Uri): String = DocumentsContract.getTreeDocumentId(tree)

    fun node(ctx: Context, tree: Uri, docId: String): CloudNode? {
        val u = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
        ctx.contentResolver.query(u, projection, null, null, null)?.use { c ->
            if (c.moveToFirst()) return read(tree, c)
        }
        return null
    }

    private fun read(tree: Uri, c: android.database.Cursor) = CloudNode(
        tree = tree,
        docId = c.getString(0),
        name = c.getString(1) ?: "?",
        mime = c.getString(2) ?: "application/octet-stream",
        size = if (c.isNull(3)) 0L else c.getLong(3),
        modified = if (c.isNull(4)) 0L else c.getLong(4),
        flags = if (c.isNull(5)) 0 else c.getInt(5),
    )

    /** Isi folder. Aplikasi cloud kadang memuat dari internet dulu (EXTRA_LOADING), jadi dicoba ulang sebentar. */
    suspend fun list(ctx: Context, tree: Uri, parentDocId: String, showHidden: Boolean): List<CloudNode> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId)
        var out: List<CloudNode> = emptyList()
        for (attempt in 0 until 15) {
            coroutineContext.ensureActive()
            var loading = false
            val tmp = ArrayList<CloudNode>()
            ctx.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                loading = c.extras?.getBoolean(DocumentsContract.EXTRA_LOADING) == true
                while (c.moveToNext()) tmp.add(read(tree, c))
            }
            out = tmp
            if (!loading) break
            delay(1000)
        }
        return out.filter { showHidden || !it.name.startsWith(".") }
            .sortedWith(compareBy<CloudNode> { !it.isDir }.thenBy { it.name.lowercase() })
    }

    fun mkdir(ctx: Context, tree: Uri, parentDocId: String, name: String): Boolean = try {
        DocumentsContract.createDocument(
            ctx.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, parentDocId), Document.MIME_TYPE_DIR, name.trim(),
        ) != null
    } catch (_: Throwable) {
        false
    }

    fun rename(ctx: Context, n: CloudNode, newName: String): Boolean = try {
        DocumentsContract.renameDocument(ctx.contentResolver, n.uri, newName.trim()) != null
    } catch (_: Throwable) {
        false
    }

    fun delete(ctx: Context, uris: Collection<Uri>): Pair<Int, Int> {
        var ok = 0
        var fail = 0
        uris.forEach { u ->
            if (runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, u) }.getOrDefault(false)) ok++ else fail++
        }
        return ok to fail
    }

    fun mimeFor(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

    /** Nama tampilan untuk uri dokumen tunggal (hasil "Ambil file dari cloud"). */
    fun displayName(ctx: Context, u: Uri): String {
        ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) return c.getString(0)
        }
        return u.lastPathSegment?.substringAfterLast('/') ?: "file"
    }

    // ---------------- Salin / pindah ----------------

    /** Salin isi uri dokumen (file atau folder di cloud) ke folder lokal. */
    suspend fun copyToLocal(ctx: Context, src: CloudNode, dir: File, onFile: (String) -> Unit) {
        coroutineContext.ensureActive()
        val dst = FileOps.uniqueTarget(dir, src.name)
        if (src.isDir) {
            dst.mkdirs()
            list(ctx, src.tree, src.docId, true).forEach { copyToLocal(ctx, it, dst, onFile) }
        } else {
            ctx.contentResolver.openInputStream(src.uri)!!.use { i -> dst.outputStream().use { o -> i.copyTo(o, 256 * 1024) } }
            if (src.modified > 0) dst.setLastModified(src.modified)
        }
        onFile(src.name)
    }

    /** Salin uri dokumen tunggal (tanpa pohon folder) ke folder lokal. */
    fun copyUriToLocal(ctx: Context, u: Uri, dir: File): File {
        val dst = FileOps.uniqueTarget(dir, displayName(ctx, u))
        ctx.contentResolver.openInputStream(u)!!.use { i -> dst.outputStream().use { o -> i.copyTo(o, 256 * 1024) } }
        return dst
    }

    /** Salin file/folder lokal ke folder cloud. */
    suspend fun copyLocalToCloud(ctx: Context, src: File, tree: Uri, parentDocId: String, onFile: (String) -> Unit) {
        coroutineContext.ensureActive()
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, parentDocId)
        if (src.isDirectory) {
            val d = DocumentsContract.createDocument(ctx.contentResolver, parent, Document.MIME_TYPE_DIR, src.name)
                ?: error(tr("Gagal membuat folder ${src.name}", "Could not create folder ${src.name}"))
            val id = DocumentsContract.getDocumentId(d)
            src.listFiles()?.forEach { copyLocalToCloud(ctx, it, tree, id, onFile) }
        } else {
            val d = DocumentsContract.createDocument(ctx.contentResolver, parent, mimeFor(src.name), src.name)
                ?: error(tr("Gagal membuat ${src.name}", "Could not create ${src.name}"))
            src.inputStream().use { i -> ctx.contentResolver.openOutputStream(d, "w")!!.use { o -> i.copyTo(o, 256 * 1024) } }
        }
        onFile(src.name)
    }

    /** Salin antar-lokasi cloud. */
    suspend fun copyCloudToCloud(ctx: Context, src: CloudNode, tree: Uri, parentDocId: String, onFile: (String) -> Unit) {
        coroutineContext.ensureActive()
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, parentDocId)
        if (src.isDir) {
            val d = DocumentsContract.createDocument(ctx.contentResolver, parent, Document.MIME_TYPE_DIR, src.name) ?: error("mkdir")
            val id = DocumentsContract.getDocumentId(d)
            list(ctx, src.tree, src.docId, true).forEach { copyCloudToCloud(ctx, it, tree, id, onFile) }
        } else {
            val d = DocumentsContract.createDocument(ctx.contentResolver, parent, src.mime, src.name) ?: error("create")
            ctx.contentResolver.openInputStream(src.uri)!!.use { i -> ctx.contentResolver.openOutputStream(d, "w")!!.use { o -> i.copyTo(o, 256 * 1024) } }
        }
        onFile(src.name)
    }

    /** Upload satu file lokal ke uri hasil "Simpan ke…" (ACTION_CREATE_DOCUMENT, mis. Google Drive). */
    fun writeLocalTo(ctx: Context, src: File, dst: Uri) {
        src.inputStream().use { i -> ctx.contentResolver.openOutputStream(dst, "w")!!.use { o -> i.copyTo(o, 256 * 1024) } }
    }

    fun open(ctx: Context, n: CloudNode) {
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(n.uri, n.mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Throwable) {
            android.widget.Toast.makeText(ctx, tr("Tidak ada aplikasi untuk membuka file ini", "No app can open this file"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun share(ctx: Context, nodes: List<CloudNode>) {
        val uris = ArrayList(nodes.filter { !it.isDir }.map { it.uri })
        if (uris.isEmpty()) return
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).setType(nodes.first { !it.isDir }.mime).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, tr("Bagikan", "Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
