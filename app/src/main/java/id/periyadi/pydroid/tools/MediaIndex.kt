package id.periyadi.pydroid.tools

import android.content.ContentResolver
import android.content.Context
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import id.periyadi.pydroid.util.tr
import java.io.File

/**
 * Kategori dashboard File Manager, diambil dari indeks media sistem (MediaStore) — cepat, tanpa memindai folder.
 * Dengan izin "Akses semua file", indeks ini mencakup semua file (bukan hanya media) di internal & memori eksternal.
 */
object MediaIndex {
    enum class Coll(val idL: String, val enL: String) {
        RECENT("Terbaru", "Recent"),
        IMAGES("Gambar", "Pictures"),
        SCREENSHOTS("Screenshot", "Screenshots"),
        VIDEO("Video", "Videos"),
        AUDIO("Musik & audio", "Music & audio"),
        DOCS("Dokumen", "Documents"),
        ARCHIVES("Arsip", "Archives"),
        APK("APK", "APKs");

        val label get() = tr(idL, enL)
    }

    data class Stat(val count: Int, val bytes: Long)

    @Suppress("DEPRECATION")
    private val DATA = MediaStore.MediaColumns.DATA
    private const val SIZE = MediaStore.MediaColumns.SIZE
    private const val MOD = MediaStore.MediaColumns.DATE_MODIFIED
    private const val MTYPE = MediaStore.Files.FileColumns.MEDIA_TYPE

    private val docExt = listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md", "odt", "ods", "odp", "rtf", "epub", "hwp")
    private val arcExt = listOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz")
    private val apkExt = listOf("apk", "apks", "xapk", "apkm")

    private fun extSel(exts: List<String>): Pair<String, Array<String>> =
        exts.joinToString(" OR ", "(", ")") { "$DATA LIKE ?" } to exts.map { "%.$it" }.toTypedArray()

    /** (selection, args) untuk kategori; RECENT = semua file non-folder. */
    private fun selection(c: Coll): Pair<String, Array<String>> {
        val notHidden = "$DATA NOT LIKE ? AND $DATA NOT LIKE ?"
        val nhArgs = arrayOf("%/.%", "%/Android/data/%")
        val (s, a) = when (c) {
            Coll.RECENT -> "$MTYPE != ${MediaStore.Files.FileColumns.MEDIA_TYPE_NONE} OR $SIZE > 0" to emptyArray()
            Coll.IMAGES -> "$MTYPE = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}" to emptyArray()
            Coll.SCREENSHOTS -> "$MTYPE = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE} AND $DATA LIKE ?" to arrayOf("%/Screenshots/%")
            Coll.VIDEO -> "$MTYPE = ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO}" to emptyArray()
            Coll.AUDIO -> "$MTYPE = ${MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO}" to emptyArray()
            Coll.DOCS -> extSel(docExt)
            Coll.ARCHIVES -> extSel(arcExt)
            Coll.APK -> extSel(apkExt)
        }
        return "($s) AND $notHidden AND ${MediaStore.Files.FileColumns.MIME_TYPE} IS NOT NULL" to (a + nhArgs)
    }

    private inline fun each(ctx: Context, c: Coll, projection: Array<String>, limit: Int, block: (android.database.Cursor) -> Unit) {
        val vols = runCatching { MediaStore.getExternalVolumeNames(ctx) }.getOrDefault(setOf(MediaStore.VOLUME_EXTERNAL))
        val (sel, args) = selection(c)
        for (v in vols) {
            val uri = MediaStore.Files.getContentUri(v)
            val q = Bundle().apply {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, sel)
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
                putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "$MOD DESC")
                if (limit > 0) putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
            }
            runCatching { ctx.contentResolver.query(uri, projection, q, null)?.use { cur -> while (cur.moveToNext()) block(cur) } }
        }
    }

    /** Jumlah & total ukuran per kategori. */
    fun stat(ctx: Context, c: Coll): Stat {
        var n = 0
        var b = 0L
        each(ctx, c, arrayOf(SIZE), 0) { cur -> n++; b += cur.getLong(0) }
        return Stat(n, b)
    }

    /** Daftar file kategori, terbaru dulu (RECENT dibatasi 300, lainnya 3000). */
    fun list(ctx: Context, c: Coll): List<File> {
        val out = ArrayList<Pair<File, Long>>()
        val seen = HashSet<String>()
        each(ctx, c, arrayOf(DATA, MOD), if (c == Coll.RECENT) 300 else 3000) { cur ->
            val path = cur.getString(0) ?: return@each
            if (!seen.add(path)) return@each
            val f = File(path)
            if (f.isFile) out += f to cur.getLong(1)
        }
        return out.sortedByDescending { it.second }.map { it.first }.let { if (c == Coll.RECENT) it.take(300) else it }
    }

    /** Folder screenshot yang ada (untuk tombol buka folder). */
    fun screenshotDir(): File? = listOf(
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Screenshots"),
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Screenshots"),
    ).firstOrNull { it.isDirectory }
}
