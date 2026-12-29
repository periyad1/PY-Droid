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
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import kotlin.coroutines.coroutineContext

enum class ClipMode { COPY, MOVE }

/** Papan klip: berisi file lokal ([paths]) dan/atau item cloud ([cloud]). */
data class FileClip(val mode: ClipMode, val paths: List<String>, val cloud: List<CloudNode> = emptyList()) {
    val size: Int get() = paths.size + cloud.size
}

data class OpProgress(
    val label: String, val done: Int, val total: Int, val current: String = "",
    val bytesDone: Long = 0, val bytesTotal: Long = 0,
) {
    /** 0..1 — dari byte bila diketahui, kalau tidak dari jumlah item; null = tak tentu. */
    val fraction: Float? get() = when {
        bytesTotal > 0 -> (bytesDone.toFloat() / bytesTotal).coerceIn(0f, 1f)
        total > 0 -> (done.toFloat() / total).coerceIn(0f, 1f)
        else -> null
    }
}

/** Hasil operasi latar (salin/pindah) untuk ditampilkan File Manager. */
data class OpResult(val ok: Int, val fail: Int, val error: Throwable?, val cancelled: Boolean)

/** Operasi file untuk File Manager: daftar, salin/pindah/tempel, hapus, ganti nama, folder baru, bagikan. */
object FileOps {
    val clip = MutableStateFlow<FileClip?>(null)
    /** Minta File Manager membuka folder ini (mis. "Tampilkan di folder" dari Pembersih). */
    val openAt = MutableStateFlow<String?>(null)
    val progress = MutableStateFlow<OpProgress?>(null)
    // ---- Operasi latar: tetap jalan walau layar ditinggal; bisa dijeda/dilanjutkan/dibatalkan ----
    val running = MutableStateFlow(false)
    val paused = MutableStateFlow(false)
    val result = MutableStateFlow<OpResult?>(null)
    private val opScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    private var job: kotlinx.coroutines.Job? = null
    @Volatile private var bytesDone = 0L
    @Volatile private var bytesTotal = 0L
    @Volatile private var lastEmit = 0L

    /** Jalankan [block] di latar dengan notifikasi progres. Diabaikan bila operasi lain masih berjalan. */
    fun start(ctx: Context, block: suspend () -> Pair<Int, Int>): Boolean {
        if (job?.isActive == true) return false
        paused.value = false
        result.value = null
        bytesDone = 0; bytesTotal = 0
        running.value = true
        FileOpService.start(ctx.applicationContext)
        job = opScope.launch {
            val r = runCatching { block() }
            val e = r.exceptionOrNull()
            progress.value = null
            paused.value = false
            result.value = OpResult(
                r.getOrNull()?.first ?: 0, r.getOrNull()?.second ?: 0,
                e?.takeIf { it !is kotlinx.coroutines.CancellationException },
                e is kotlinx.coroutines.CancellationException,
            )
            running.value = false
        }
        return true
    }

    fun togglePause() { if (running.value) paused.value = !paused.value }

    fun cancel() { paused.value = false; job?.cancel() }

    private fun emit(label: String, done: Int, total: Int, name: String) {
        progress.value = OpProgress(label, done, total, name, bytesDone, bytesTotal)
    }

    private fun sizeOf(f: File): Long = if (f.isDirectory) f.listFiles()?.sumOf { sizeOf(it) } ?: 0 else f.length()

    /** Salin aliran per potongan: patuh pada Jeda & Batal, memperbarui progres byte. */
    suspend fun pump(i: java.io.InputStream, o: java.io.OutputStream) {
        val buf = ByteArray(256 * 1024)
        while (true) {
            while (paused.value) { coroutineContext.ensureActive(); kotlinx.coroutines.delay(200) }
            coroutineContext.ensureActive()
            val n = i.read(buf)
            if (n < 0) break
            o.write(buf, 0, n)
            bytesDone += n
            val now = System.currentTimeMillis()
            if (now - lastEmit > 150) {
                lastEmit = now
                progress.value?.let { progress.value = it.copy(bytesDone = bytesDone, bytesTotal = bytesTotal) }
            }
        }
    }

    /** Alasan kegagalan terakhir (ditampilkan ke pengguna). */
    @Volatile var lastError: String? = null

    private fun reason(e: Throwable): String = (e.message ?: e.javaClass.simpleName).let {
        when {
            it.contains("EACCES") || it.contains("Permission denied") -> tr("akses ditolak Android", "access denied by Android")
            it.contains("ENOSPC") || it.contains("No space") -> tr("memori tujuan penuh", "destination is full")
            it.contains("EROFS") || it.contains("Read-only") -> tr("memori hanya-baca", "read-only storage")
            it.contains("EFBIG") || it.contains("too large") -> tr("file terlalu besar untuk format memori (FAT32 maks. 4 GB)", "file too large for this drive format (FAT32 max 4 GB)")
            else -> it
        }
    }

    /** Pastikan folder sumber di memori lepasan bisa diubah (untuk Pindah/Hapus); lempar NeedGrant bila perlu izin. */
    private fun checkRemovable(ctx: Context, files: Collection<File>) {
        for (parent in files.mapNotNull { it.parentFile }.distinctBy { it.absolutePath }) {
            val vol = VolAccess.removableOf(ctx, parent.absolutePath) ?: continue
            if (!VolAccess.directWritable(parent) && VolAccess.tree(ctx, vol) == null) throw VolAccess.NeedGrant(vol)
        }
    }

    /** Hapus berkas/folder; bila jalur biasa ditolak di memori lepasan, lewat izin memori. */
    private fun remove(ctx: Context, f: File): Boolean {
        if (f.deleteRecursively() || !f.exists()) return true
        val vol = VolAccess.removableOf(ctx, f.absolutePath) ?: return false
        val t = VolAccess.tree(ctx, vol) ?: throw VolAccess.NeedGrant(vol)
        return VolAccess.delete(ctx, t, vol, f) || !f.exists()
    }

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
        lastError = null
        // Kartu SD / USB yang hanya bisa ditulis lewat izin memori → minta izin dulu (NeedGrant)
        val writer = VolAccess.writerFor(ctx, target)
        if (c.mode == ClipMode.MOVE) checkRemovable(ctx, sources)
        val total = sources.sumOf { countFiles(it) }
        bytesTotal = sources.sumOf { sizeOf(it) }
        emit(if (c.mode == ClipMode.COPY) tr("Menyalin", "Copying") else tr("Memindahkan", "Moving"), 0, total, sources.firstOrNull()?.name ?: "")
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
                // Pindah di memori lepasan yang sama (lewat izin memori) tanpa menyalin ulang
                if (c.mode == ClipMode.MOVE && writer != null && !dst.exists() && dst.name == src.name &&
                    Volumes.of(src.absolutePath, listOf(writer.second))?.path == writer.second.path
                ) {
                    val (t, v) = writer
                    val moved = runCatching {
                        android.provider.DocumentsContract.moveDocument(
                            ctx.contentResolver, VolAccess.docUri(t, v, src.absolutePath),
                            VolAccess.docUri(t, v, src.parentFile!!.absolutePath), VolAccess.docUri(t, v, target.absolutePath),
                        ) != null
                    }.getOrDefault(false)
                    if (moved) {
                        done += countFiles(dst)
                        bytesDone += sizeOf(dst)
                        emit(label, done, total, src.name)
                        scanned += src.absolutePath; scanned += dst.absolutePath
                        ok++
                        continue
                    }
                }
                if (c.mode == ClipMode.MOVE && src.renameTo(dst)) {
                    done += countFiles(dst)
                    bytesDone += sizeOf(dst)
                    emit(label, done, total, src.name)
                    scanned += src.absolutePath; scanned += dst.absolutePath
                    ok++
                    continue
                }
                val onFile: (String) -> Unit = { name ->
                    done++
                    emit(label, done, total, name)
                }
                if (writer == null) copyRecursive(ctx, src, dst, onFile)
                else VolAccess.copyInto(ctx, src, VolAccess.docUri(writer.first, writer.second, target.absolutePath), dst.name, { VolAccess.open(ctx, it) }, onFile)
                if (c.mode == ClipMode.MOVE && !remove(ctx, src)) error(tr("tersalin, tetapi file asal tidak bisa dihapus", "copied, but the original could not be deleted"))
                scanned += src.absolutePath; scanned += dst.absolutePath
                ok++
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException || e is VolAccess.NeedGrant) {
                    if (e is kotlinx.coroutines.CancellationException) MediaScannerConnection.scanFile(ctx, arrayOf(target.absolutePath), null, null)
                    throw e
                }
                if (lastError == null) lastError = "${src.name}: ${reason(e)}"
                fail++
            }
        }
        // Item dari cloud → unduh ke folder lokal ini
        for (n in c.cloud) {
            coroutineContext.ensureActive()
            try {
                CloudOps.copyToLocal(ctx, n, target) { name -> done++; emit(label, done, maxOf(total, done), name) }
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
                CloudOps.copyLocalToCloud(ctx, f, tree, parentDocId) { name -> done++; emit(label, done, 0, name) }
                if (c.mode == ClipMode.MOVE) remove(ctx, f)
                ok++
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                fail++
            }
        }
        for (n in c.cloud) {
            coroutineContext.ensureActive()
            try {
                CloudOps.copyCloudToCloud(ctx, n, tree, parentDocId) { name -> done++; emit(label, done, 0, name) }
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

    private suspend fun copyRecursive(ctx: Context, src: File, dst: File, onFile: (String) -> Unit) {
        coroutineContext.ensureActive()
        if (src.isDirectory) {
            if (!dst.exists() && !dst.mkdirs()) error("mkdir ${dst.name}")
            onFile(src.name)
            src.listFiles()?.forEach { copyRecursive(ctx, it, File(dst, it.name), onFile) }
        } else {
            try {
                VolAccess.open(ctx, src).use { i -> dst.outputStream().use { o -> pump(i, o) } }
            } catch (e: kotlinx.coroutines.CancellationException) {
                dst.delete() // jangan tinggalkan file setengah jadi
                throw e
            }
            dst.setLastModified(src.lastModified())
            onFile(src.name)
        }
    }

    fun delete(ctx: Context, paths: Collection<String>): Pair<Int, Int> {
        var ok = 0
        var fail = 0
        lastError = null
        checkRemovable(ctx, paths.map { File(it) })
        for (p in paths) {
            val r = runCatching { remove(ctx, File(p)) }
            if (r.getOrDefault(false)) ok++ else { fail++; if (lastError == null) lastError = File(p).name + ": " + (r.exceptionOrNull()?.let { reason(it) } ?: tr("akses ditolak Android", "access denied by Android")) }
        }
        MediaScannerConnection.scanFile(ctx, paths.toTypedArray(), null, null)
        return ok to fail
    }

    fun rename(ctx: Context, f: File, newName: String): Boolean {
        val n = newName.trim()
        if (n.isEmpty() || n.contains('/')) return false
        val dst = File(f.parentFile, n)
        if (dst.exists()) return false
        var ok = f.renameTo(dst)
        if (!ok) {
            val vol = VolAccess.removableOf(ctx, f.absolutePath)
            if (vol != null) {
                val t = VolAccess.tree(ctx, vol) ?: throw VolAccess.NeedGrant(vol)
                ok = VolAccess.rename(ctx, t, vol, f, n)
            }
        }
        if (ok) MediaScannerConnection.scanFile(ctx, arrayOf(f.absolutePath, dst.absolutePath), null, null)
        return ok
    }

    fun mkdir(ctx: Context, dir: File, name: String): Boolean {
        val n = name.trim()
        if (n.isEmpty() || n.contains('/')) return false
        val f = File(dir, n)
        if (f.exists()) return false
        if (f.mkdir()) return true
        val w = VolAccess.writerFor(ctx, dir) ?: return false
        return runCatching { VolAccess.mkdir(ctx, VolAccess.docUri(w.first, w.second, dir.absolutePath), n) }.isSuccess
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
