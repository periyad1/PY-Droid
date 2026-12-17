package id.periyadi.pydroid.tools

import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import androidx.core.content.FileProvider
import id.periyadi.pydroid.data.FmSort
import id.periyadi.pydroid.data.Prefs
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import kotlin.coroutines.coroutineContext

enum class ClipMode { COPY, MOVE }

/** Papan klip: berisi file lokal ([paths]) dan/atau item cloud ([cloud]). */
data class FileClip(val mode: ClipMode, val paths: List<String>, val cloud: List<CloudNode> = emptyList()) {
    val size: Int get() = paths.size + cloud.size
}

data class OpProgress(val label: String, val done: Int, val total: Int, val current: String = "")

/** Operasi file untuk File Manager: daftar, salin/pindah/tempel, hapus, ganti nama, folder baru, bagikan. */
object FileOps {
    val clip = MutableStateFlow<FileClip?>(null)
    /** Minta File Manager membuka folder ini (mis. "Tampilkan di folder" dari Pembersih). */
    val openAt = MutableStateFlow<String?>(null)
    val progress = MutableStateFlow<OpProgress?>(null)

    fun list(dir: File, p: Prefs): List<File> {
        val all = dir.listFiles()?.toList() ?: return emptyList()
        val visible = if (p.fmShowHidden) all else all.filterNot { it.name.startsWith(".") }
        val cmp: Comparator<File> = when (p.fmSort) {
            FmSort.NAME -> compareBy { it.name.lowercase() }
            FmSort.SIZE -> compareBy<File> { if (it.isFile) it.length() else 0L }.thenBy { it.name.lowercase() }
            FmSort.DATE -> compareBy<File> { it.lastModified() }.thenBy { it.name.lowercase() }
            FmSort.TYPE -> compareBy<File> { it.extension.lowercase() }.thenBy { it.name.lowercase() }
        }
        val ordered = if (p.fmAscending) cmp else cmp.reversed()
        return if (p.fmFoldersFirst) visible.sortedWith(compareBy<File> { !it.isDirectory }.then(ordered))
        else visible.sortedWith(ordered)
    }

    /** Nama unik di folder tujuan: "foto.jpg" → "foto (1).jpg". */
    fun uniqueTarget(dir: File, name: String): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val base = if (name.contains('.') && !name.startsWith('.')) name.substringBeforeLast('.') else name
        val ext = if (name.contains('.') && !name.startsWith('.')) "." + name.substringAfterLast('.') else ""
        var i = 1
        while (f.exists()) {
            f = File(dir, "$base ($i)$ext"); i++
        }
        return f
    }

    private fun countFiles(f: File): Int = if (f.isDirectory) (f.listFiles()?.sumOf { countFiles(it) } ?: 0) + 1 else 1

    /** Tempel isi papan klip ke [target]. Mengembalikan (berhasil, gagal). */
    suspend fun paste(ctx: Context, target: File): Pair<Int, Int> {
        val c = clip.value ?: return 0 to 0
        val sources = c.paths.map { File(it) }.filter { it.exists() }
        val total = sources.sumOf { countFiles(it) }
        var done = 0
        var ok = 0
        var fail = 0
        val label = if (c.mode == ClipMode.COPY) tr("Menyalin", "Copying") else tr("Memindahkan", "Moving")
        val scanned = ArrayList<String>()
        for (src in sources) {
            coroutineContext.ensureActive()
            // Cegah menyalin folder ke dalam dirinya sendiri
            if (src.isDirectory && (target.canonicalPath + "/").startsWith(src.canonicalPath + "/")) {
                fail++; continue
            }
            if (c.mode == ClipMode.MOVE && src.parentFile?.canonicalPath == target.canonicalPath) {
                ok++; continue
            }
            val dst = uniqueTarget(target, src.name)
            try {
                if (c.mode == ClipMode.MOVE && src.renameTo(dst)) {
                    done += countFiles(dst)
                    progress.value = OpProgress(label, done, total, src.name)
                    scanned += src.absolutePath; scanned += dst.absolutePath
                    ok++
                    continue
                }
                copyRecursive(src, dst) { name ->
                    done++
                    progress.value = OpProgress(label, done, total, name)
                }
                if (c.mode == ClipMode.MOVE) src.deleteRecursively()
                scanned += src.absolutePath; scanned += dst.absolutePath
                ok++
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                fail++
            }
        }
        // Item dari cloud → unduh ke folder lokal ini
        for (n in c.cloud) {
            coroutineContext.ensureActive()
            try {
                CloudOps.copyToLocal(ctx, n, target) { name -> done++; progress.value = OpProgress(label, done, maxOf(total, done), name) }
                if (c.mode == ClipMode.MOVE) CloudOps.delete(ctx, listOf(n.uri))
                ok++
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                fail++
            }
        }
        progress.value = null
        if (c.mode == ClipMode.MOVE) clip.value = null
        if (scanned.isNotEmpty() || c.cloud.isNotEmpty()) MediaScannerConnection.scanFile(ctx, arrayOf(target.absolutePath) + scanned.toTypedArray(), null, null)
        return ok to fail
    }

    /** Tempel isi papan klip ke folder cloud. */
    suspend fun pasteToCloud(ctx: Context, tree: android.net.Uri, parentDocId: String): Pair<Int, Int> {
        val c = clip.value ?: return 0 to 0
        var ok = 0
        var fail = 0
        var done = 0
        val label = if (c.mode == ClipMode.COPY) tr("Mengunggah", "Uploading") else tr("Memindahkan", "Moving")
        for (p in c.paths) {
            coroutineContext.ensureActive()
            val f = File(p)
            try {
                CloudOps.copyLocalToCloud(ctx, f, tree, parentDocId) { name -> done++; progress.value = OpProgress(label, done, 0, name) }
                if (c.mode == ClipMode.MOVE) f.deleteRecursively()
                ok++
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                fail++
            }
        }
        for (n in c.cloud) {
            coroutineContext.ensureActive()
            try {
                CloudOps.copyCloudToCloud(ctx, n, tree, parentDocId) { name -> done++; progress.value = OpProgress(label, done, 0, name) }
                if (c.mode == ClipMode.MOVE) CloudOps.delete(ctx, listOf(n.uri))
                ok++
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                fail++
            }
        }
        progress.value = null
        if (c.mode == ClipMode.MOVE) clip.value = null
        return ok to fail
    }

    private suspend fun copyRecursive(src: File, dst: File, onFile: (String) -> Unit) {
        coroutineContext.ensureActive()
        if (src.isDirectory) {
            if (!dst.exists() && !dst.mkdirs()) error("mkdir ${dst.name}")
            onFile(src.name)
            src.listFiles()?.forEach { copyRecursive(it, File(dst, it.name), onFile) }
        } else {
            src.inputStream().use { i -> dst.outputStream().use { o -> i.copyTo(o, 256 * 1024) } }
            dst.setLastModified(src.lastModified())
            onFile(src.name)
        }
    }

    fun delete(ctx: Context, paths: Collection<String>): Pair<Int, Int> {
        var ok = 0
        var fail = 0
        for (p in paths) if (File(p).deleteRecursively()) ok++ else fail++
        MediaScannerConnection.scanFile(ctx, paths.toTypedArray(), null, null)
        return ok to fail
    }

    fun rename(ctx: Context, f: File, newName: String): Boolean {
        val n = newName.trim()
        if (n.isEmpty() || n.contains('/')) return false
        val dst = File(f.parentFile, n)
        if (dst.exists()) return false
        val ok = f.renameTo(dst)
        if (ok) MediaScannerConnection.scanFile(ctx, arrayOf(f.absolutePath, dst.absolutePath), null, null)
        return ok
    }

    fun mkdir(dir: File, name: String): Boolean {
        val n = name.trim()
        if (n.isEmpty() || n.contains('/')) return false
        val f = File(dir, n)
        return !f.exists() && f.mkdir()
    }

    fun share(ctx: Context, paths: List<String>) {
        val uris = ArrayList<Uri>(paths.mapNotNull { runCatching { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", File(it)) }.getOrNull() })
        if (uris.isEmpty()) {
            android.widget.Toast.makeText(ctx, tr("File ini tidak bisa dibagikan", "These files can't be shared"), android.widget.Toast.LENGTH_SHORT).show(); return
        }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).setType(FileOpener.mimeOf(paths[0]).replace("*/*", "application/octet-stream"))
                .putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(intent, tr("Bagikan", "Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    data class Stats(val bytes: Long, val files: Int, val folders: Int)

    suspend fun stats(f: File): Stats {
        var b = 0L
        var files = 0
        var dirs = 0
        val stack = ArrayDeque<File>().apply { add(f) }
        while (stack.isNotEmpty()) {
            coroutineContext.ensureActive()
            val x = stack.removeLast()
            if (x.isDirectory) {
                if (x != f) dirs++
                x.listFiles()?.forEach { stack.add(it) }
            } else {
                files++; b += x.length()
            }
        }
        return Stats(b, files, dirs)
    }
}
