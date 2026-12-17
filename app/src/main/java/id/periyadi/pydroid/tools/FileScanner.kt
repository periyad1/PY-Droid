package id.periyadi.pydroid.tools

import id.periyadi.pydroid.util.tr
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

enum class FileCategory(private val idL: String, private val enL: String) {
    IMAGES("Gambar", "Images"), VIDEO("Video", "Video"), AUDIO("Audio", "Audio"), DOCS("Dokumen", "Documents"),
    APK("APK", "APK"), ARCHIVES("Arsip", "Archives"), OTHER("Lainnya", "Other");

    val label: String get() = tr(idL, enL)

    companion object {
        private val map = HashMap<String, FileCategory>().apply {
            listOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "dng", "raw").forEach { put(it, IMAGES) }
            listOf("mp4", "mkv", "mov", "avi", "3gp", "webm", "m4v", "ts").forEach { put(it, VIDEO) }
            listOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "amr").forEach { put(it, AUDIO) }
            listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md", "odt", "rtf", "epub", "hwp").forEach { put(it, DOCS) }
            listOf("apk", "apks", "xapk", "apkm").forEach { put(it, APK) }
            listOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz").forEach { put(it, ARCHIVES) }
        }

        fun of(name: String): FileCategory = map[name.substringAfterLast('.', "").lowercase()] ?: OTHER
    }
}

data class FEntry(val path: String, val size: Long, val modified: Long) {
    val name: String get() = path.substringAfterLast('/')
    val folder: String get() = path.substringBeforeLast('/').removePrefix(Cleaner.rootPath).ifEmpty { "/" }
}

data class ScanResult(
    val totalFiles: Int,
    val totalBytes: Long,
    val categories: Map<FileCategory, Long>,
    val categoryCounts: Map<FileCategory, Int>,
    val large: List<FEntry>,
    val duplicates: List<List<FEntry>>,
    val oldDownloads: List<FEntry>,
    val apks: List<FEntry>,
    val emptyDirs: List<String>,
    val finishedAt: Long,
) {
    val duplicateWaste: Long get() = duplicates.sumOf { g -> g.drop(1).sumOf { it.size } }
}

/** Pemindai penyimpanan internal: file besar, duplikat, unduhan lama, APK sisa, folder kosong. */
object Cleaner {
    val rootPath: String = Environment.getExternalStorageDirectory().absolutePath

    const val LARGE_MIN = 100L * 1000 * 1000      // 100 MB
    const val DUP_MIN = 1L * 1000 * 1000          // 1 MB
    const val OLD_DAYS = 90

    val scanning = MutableStateFlow(false)
    val progress = MutableStateFlow("")
    val result = MutableStateFlow<ScanResult?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    fun scan() {
        if (scanning.value) return
        job = scope.launch {
            scanning.value = true
            try {
                result.value = doScan()
            } catch (_: Throwable) {
            } finally {
                scanning.value = false
                progress.value = ""
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    private suspend fun doScan(): ScanResult {
        val root = File(rootPath)
        val skip = setOf("$rootPath/Android/data", "$rootPath/Android/obb")
        val files = ArrayList<FEntry>(20_000)
        val empty = ArrayList<String>()
        val stack = ArrayDeque<File>()
        stack.addLast(root)
        var dirs = 0
        while (stack.isNotEmpty()) {
            coroutineContext.ensureActive()
            val dir = stack.removeLast()
            if (dir.absolutePath in skip) continue
            val children = dir.listFiles() ?: continue
            dirs++
            if (children.isEmpty() && dir != root) empty.add(dir.absolutePath)
            for (f in children) {
                if (f.isDirectory) stack.addLast(f)
                else files.add(FEntry(f.absolutePath, f.length(), f.lastModified()))
            }
            if (dirs % 200 == 0) progress.value = tr("Memindai… ${files.size} file di $dirs folder", "Scanning… ${files.size} files in $dirs folders")
        }

        val cats = HashMap<FileCategory, Long>()
        val counts = HashMap<FileCategory, Int>()
        for (f in files) {
            val c = FileCategory.of(f.name)
            cats[c] = (cats[c] ?: 0L) + f.size
            counts[c] = (counts[c] ?: 0) + 1
        }

        val large = files.filter { it.size >= LARGE_MIN }.sortedByDescending { it.size }.take(200)

        val cutoff = System.currentTimeMillis() - OLD_DAYS * 24L * 3600 * 1000
        val dl = "$rootPath/${Environment.DIRECTORY_DOWNLOADS}/"
        val oldDl = files.filter { it.path.startsWith(dl) && it.modified in 1 until cutoff }.sortedByDescending { it.size }

        val apks = files.filter { FileCategory.of(it.name) == FileCategory.APK }.sortedByDescending { it.size }

        // Duplikat: kelompokkan per ukuran → hash sebagian → hash penuh
        val bySize = files.filter { it.size >= DUP_MIN }.groupBy { it.size }.values.filter { it.size > 1 }
        val candidates = bySize.sumOf { it.size }
        var done = 0
        val dupGroups = ArrayList<List<FEntry>>()
        for (group in bySize) {
            coroutineContext.ensureActive()
            val byPartial = group.groupBy { done++; partialHash(it) }.filterKeys { it != null }.values.filter { it.size > 1 }
            progress.value = tr("Mencari duplikat… $done/$candidates", "Finding duplicates… $done/$candidates")
            for (pg in byPartial) {
                val byFull = pg.groupBy { fullHash(it) }.filterKeys { it != null }.values.filter { it.size > 1 }
                byFull.forEach { g -> dupGroups.add(g.sortedByDescending { it.modified }) }
            }
        }
        dupGroups.sortByDescending { g -> g.first().size * (g.size - 1) }

        return ScanResult(
            totalFiles = files.size,
            totalBytes = files.sumOf { it.size },
            categories = cats,
            categoryCounts = counts,
            large = large.distinctBy { it.path },
            duplicates = dupGroups,
            oldDownloads = oldDl.distinctBy { it.path },
            apks = apks.distinctBy { it.path },
            emptyDirs = empty.distinct().sorted(),
            finishedAt = System.currentTimeMillis(),
        )
    }

    private fun partialHash(e: FEntry): String? = try {
        val md = MessageDigest.getInstance("MD5")
        RandomAccessFile(e.path, "r").use { raf ->
            val buf = ByteArray(64 * 1024)
            val n1 = raf.read(buf)
            if (n1 > 0) md.update(buf, 0, n1)
            if (e.size > buf.size * 2) {
                raf.seek(e.size - buf.size)
                val n2 = raf.read(buf)
                if (n2 > 0) md.update(buf, 0, n2)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Throwable) {
        null
    }

    private fun fullHash(e: FEntry): String? = try {
        val md = MessageDigest.getInstance("SHA-1")
        File(e.path).inputStream().buffered(256 * 1024).use { ins ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = ins.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Throwable) {
        null
    }

    /** Hapus file/folder terpilih. Mengembalikan (jumlah terhapus, byte dibebaskan). */
    /** Keluarkan file dari hasil pindaian (dipindah ke PY-Hide, dipindahkan, dll.). */
    fun forget(paths: Collection<String>) {
        val rm = paths.toHashSet()
        val r = result.value ?: return
        result.value = r.copy(
            large = r.large.filterNot { it.path in rm },
            duplicates = r.duplicates.map { g -> g.filterNot { it.path in rm } }.filter { it.size > 1 },
            oldDownloads = r.oldDownloads.filterNot { it.path in rm },
            apks = r.apks.filterNot { it.path in rm },
            emptyDirs = r.emptyDirs.filterNot { it in rm },
        )
    }

    /** Perbarui nama file di hasil pindaian setelah diganti nama. */
    fun renamed(old: String, new: String) {
        val r = result.value ?: return
        fun fix(e: FEntry) = if (e.path == old) e.copy(path = new) else e
        result.value = r.copy(
            large = r.large.map(::fix),
            duplicates = r.duplicates.map { g -> g.map(::fix) },
            oldDownloads = r.oldDownloads.map(::fix),
            apks = r.apks.map(::fix),
        )
    }

    fun delete(ctx: Context, paths: Collection<String>): Pair<Int, Long> {
        var n = 0
        var freed = 0L
        val removed = HashSet<String>()
        for (p in paths) {
            val f = File(p)
            val size = if (f.isFile) f.length() else 0L
            val ok = if (f.isDirectory) (f.listFiles()?.isEmpty() == true && f.delete()) else f.delete()
            if (ok) {
                n++; freed += size; removed += p
            }
        }
        if (removed.isNotEmpty()) {
            MediaScannerConnection.scanFile(ctx, removed.toTypedArray(), null, null)
            val r = result.value
            if (r != null) {
                result.value = r.copy(
                    large = r.large.filterNot { it.path in removed },
                    duplicates = r.duplicates.map { g -> g.filterNot { it.path in removed } }.filter { it.size > 1 },
                    oldDownloads = r.oldDownloads.filterNot { it.path in removed },
                    apks = r.apks.filterNot { it.path in removed },
                    emptyDirs = r.emptyDirs.filterNot { it in removed },
                    totalBytes = r.totalBytes - freed,
                )
            }
        }
        return n to freed
    }

    fun dirSize(f: File): Long = if (f.isFile) f.length() else f.listFiles()?.sumOf { dirSize(it) } ?: 0L
}
