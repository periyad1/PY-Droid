package id.periyadi.pydroid.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.util.LruCache
import android.util.Size
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import id.periyadi.pydroid.util.tr
import java.io.File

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

    /** Pratinjau kecil untuk gambar & video (null untuk jenis lain). Panggil dari thread latar. */
    fun thumbnail(path: String, category: FileCategory): Bitmap? {
        thumbs.get(path)?.let { return it }
        val f = File(path)
        val size = Size(144, 144)
        val bmp = try {
            when (category) {
                FileCategory.IMAGES -> ThumbnailUtils.createImageThumbnail(f, size, null)
                FileCategory.VIDEO -> ThumbnailUtils.createVideoThumbnail(f, size, null)
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
        if (bmp != null) thumbs.put(path, bmp)
        return bmp
    }
}
