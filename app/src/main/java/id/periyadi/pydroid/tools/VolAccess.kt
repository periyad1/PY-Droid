package id.periyadi.pydroid.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import java.io.File
import java.io.InputStream

/**
 * Akses tulis ke kartu SD / flashdisk USB (OTG).
 *
 * Di banyak HP (terutama Samsung), memori lepasan hanya bisa DIBACA lewat jalur file biasa walau izin
 * "Akses semua file" aktif; menulis, menghapus, dan mengganti nama ditolak. Solusi resmi Android: pengguna
 * memberi izin sekali untuk memori itu lewat pemilih folder sistem, lalu operasi dilakukan lewat
 * DocumentsContract. Izin disimpan permanen sampai memori dilepas/diformat.
 */
object VolAccess {
    private const val AUTH = "com.android.externalstorage.documents"

    /** Memori lepasan yang perlu izin tambahan, dilempar oleh operasi berkas. */
    class NeedGrant(val vol: Volumes.Vol) : Exception("need grant: ${vol.label}")

    private fun uuid(vol: Volumes.Vol) = File(vol.path).name

    /** Izin yang tersimpan untuk memori ini (akar memori), bila ada. */
    fun tree(ctx: Context, vol: Volumes.Vol): Uri? =
        ctx.contentResolver.persistedUriPermissions.firstOrNull {
            it.isWritePermission && it.uri.authority == AUTH &&
                runCatching { DocumentsContract.getTreeDocumentId(it.uri) }.getOrNull() == "${uuid(vol)}:"
        }?.uri

    /** Intent pemilih folder sistem yang langsung membuka akar memori tersebut. */
    fun grantIntent(ctx: Context, vol: Volumes.Vol): Intent {
        val sv = ctx.getSystemService(StorageManager::class.java)?.getStorageVolume(File(vol.path))
        return sv?.createOpenDocumentTreeIntent() ?: Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
    }

    /** Simpan izin dari pemilih folder. true bila yang dipilih memang akar memori [vol]. */
    fun onGranted(ctx: Context, vol: Volumes.Vol, uri: Uri): Boolean {
        val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        if (uri.authority != AUTH || id != "${uuid(vol)}:") return false
        ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        return true
    }

    fun docUri(tree: Uri, vol: Volumes.Vol, path: String): Uri {
        val rel = path.removePrefix(vol.path).trimStart('/')
        return DocumentsContract.buildDocumentUriUsingTree(tree, "${uuid(vol)}:$rel")
    }

    /** Memori lepasan tempat [path] berada, atau null bila internal / di luar memori. */
    fun removableOf(ctx: Context, path: String): Volumes.Vol? =
        Volumes.of(path, Volumes.list(ctx))?.takeIf { it.removable }

    /** Uji cepat apakah folder bisa ditulis lewat jalur file biasa. */
    fun directWritable(dir: File): Boolean = runCatching {
        val probe = File(dir, ".pydroid-${System.nanoTime()}")
        val ok = probe.createNewFile()
        probe.delete()
        ok
    }.getOrDefault(false)

    /**
     * Cara menulis ke folder [dir]: null = jalur file biasa; selain itu (tree, vol) untuk DocumentsContract.
     * Melempar [NeedGrant] bila butuh izin yang belum diberikan.
     */
    fun writerFor(ctx: Context, dir: File): Pair<Uri, Volumes.Vol>? {
        val vol = removableOf(ctx, dir.absolutePath) ?: return null
        if (directWritable(dir)) return null
        val t = tree(ctx, vol) ?: throw NeedGrant(vol)
        return t to vol
    }

    private fun mimeOf(name: String) =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

    /** Buat folder [name] di dalam [parent] (dokumen); mengembalikan URI dokumennya. */
    fun mkdir(ctx: Context, parent: Uri, name: String): Uri =
        DocumentsContract.createDocument(ctx.contentResolver, parent, DocumentsContract.Document.MIME_TYPE_DIR, name)
            ?: error("mkdir $name")

    /** Salin berkas/folder [src] ke dalam folder dokumen [parent] dengan nama [name]. */
    /**
     * [overwrite] = (izin memori, jalur tujuan) bila item yang sudah ada harus diganti: folder digabung,
     * file lama dihapus lalu diganti.
     */
    suspend fun copyInto(
        ctx: Context, src: File, parent: Uri, name: String, read: (File) -> InputStream, onFile: (String) -> Unit,
        overwrite: Pair<Pair<Uri, Volumes.Vol>, String>? = null,
    ) {
        val cr = ctx.contentResolver
        val existing = overwrite?.second?.let { File(it) }?.takeIf { it.exists() }
        val (tv, _) = overwrite ?: (null to null)
        if (src.isDirectory) {
            val d = if (existing != null && existing.isDirectory && tv != null) docUri(tv.first, tv.second, existing.absolutePath)
            else {
                if (existing != null && tv != null) delete(ctx, tv.first, tv.second, existing)
                mkdir(ctx, parent, name)
            }
            onFile(src.name)
            src.listFiles()?.forEach { ch ->
                copyInto(ctx, ch, d, ch.name, read, onFile, overwrite?.let { it.first to File(it.second, ch.name).absolutePath })
            }
        } else {
            if (existing != null && tv != null) delete(ctx, tv.first, tv.second, existing)
            val d = DocumentsContract.createDocument(cr, parent, mimeOf(name), name) ?: error("create $name")
            try {
                read(src).use { i -> (cr.openOutputStream(d) ?: error("open $name")).use { o -> FileOps.pump(i, o) } }
            } catch (e: kotlinx.coroutines.CancellationException) {
                runCatching { DocumentsContract.deleteDocument(cr, d) }
                throw e
            }
            onFile(src.name)
        }
    }

    fun delete(ctx: Context, tree: Uri, vol: Volumes.Vol, f: File): Boolean =
        runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, docUri(tree, vol, f.absolutePath)) }.getOrDefault(false)

    fun rename(ctx: Context, tree: Uri, vol: Volumes.Vol, f: File, newName: String): Boolean =
        runCatching { DocumentsContract.renameDocument(ctx.contentResolver, docUri(tree, vol, f.absolutePath), newName) != null }.getOrDefault(false)

    /** Baca berkas; bila jalur biasa ditolak, coba lewat izin memori. */
    fun open(ctx: Context, f: File): InputStream = try {
        f.inputStream()
    } catch (e: Exception) {
        val vol = removableOf(ctx, f.absolutePath) ?: throw e
        val t = tree(ctx, vol) ?: throw NeedGrant(vol)
        ctx.contentResolver.openInputStream(docUri(t, vol, f.absolutePath)) ?: throw e
    }
}
