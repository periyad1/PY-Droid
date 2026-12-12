package id.periyadi.pydroid.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import id.periyadi.pydroid.util.tr
import java.io.File
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Membuka file temuan pembersih dengan aplikasi yang sesuai jenisnya (galeri, pemutar video, PDF, dll). */
object FileOpener {

    fun mimeOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: when (ext) {
            "apk" -> "application/vnd.android.package-archive"
            "apks", "xapk", "apkm" -> "application/zip"
            "heic", "heif" -> "image/heif"
            "dng", "raw" -> "image/x-adobe-dng"
            "mkv" -> "video/x-matroska"
            "opus" -> "audio/opus"
            "md" -> "text/markdown"
            else -> "*/*"
        }
    }

    fun open(ctx: Context, path: String) {
        val f = File(path)
        if (!f.exists()) {
            toast(ctx, tr("File sudah tidak ada", "File no longer exists")); return
        }
        if (f.isDirectory) {
            openFolder(ctx, f); return
        }
        if (FileCategory.of(f.name) == FileCategory.APK) {
            // PY-Droid sengaja tidak punya izin memasang aplikasi; APK dibuka dari My Files
            toast(ctx, tr("File APK dibuka di My Files. Ketuk file di sana untuk memasang.", "APK files open in My Files. Tap the file there to install it."))
            openFolder(ctx, f.parentFile ?: f); return
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val mime = mimeOf(f.name)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // Tidak ada aplikasi khusus jenis ini → tawarkan semua aplikasi yang bisa membuka file apa pun
            try {
                val any = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "*/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                ctx.startActivity(
                    Intent.createChooser(any, tr("Buka dengan", "Open with")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: Throwable) {
                toast(ctx, tr("Tidak ada aplikasi untuk membuka file .${f.extension}", "No app can open .${f.extension} files"))
            }
        } catch (e: Throwable) {
            toast(ctx, tr("Gagal membuka: ${e.message}", "Could not open: ${e.message}"))
        }
    }

    /** Buka folder di Samsung My Files; jika tidak ada, di pengelola file bawaan. */
    private fun openFolder(ctx: Context, dir: File) {
        val samsung = Intent("samsung.myfiles.intent.action.LAUNCH_MY_FILES")
            .setPackage("com.sec.android.app.myfiles")
            .putExtra("samsung.myfiles.intent.extra.START_PATH", dir.absolutePath)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(samsung)
        } catch (_: Throwable) {
            toast(ctx, dir.absolutePath)
        }
    }

    private fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    private val thumbs = LruCache<String, Bitmap>(120)
    private val gate = Semaphore(2)

    /**
     * Pratinjau kecil untuk gambar & video (null untuk jenis lain).
     * Maks. 2 dekode bersamaan dan selalu diperkecil, agar foto/video besar tidak menghabiskan memori.
     */
    suspend fun thumbnail(path: String, category: FileCategory): Bitmap? {
        thumbs.get(path)?.let { return it }
        if (category != FileCategory.IMAGES && category != FileCategory.VIDEO) return null
        val bmp = gate.withPermit {
            try {
                if (category == FileCategory.IMAGES) decodeImage(path) else videoFrame(path)
            } catch (_: Throwable) {
                null
            }
        }
        if (bmp != null) thumbs.put(path, bmp)
        return bmp
    }

    private fun decodeImage(path: String): Bitmap? {
        val f = File(path)
        if (f.length() > 80L * 1000 * 1000) return null // file mentah sangat besar: lewati
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var sample = 1
        while (minOf(o.outWidth, o.outHeight) / (sample * 2) >= 144) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        })
    }

    private fun videoFrame(path: String): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(path)
            r.getScaledFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 144, 144)
        } finally {
            runCatching { r.release() }
        }
    }
}
