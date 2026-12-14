package id.periyadi.pydroid.tools

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.net.Uri
import android.provider.MediaStore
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
            // PY-Droid sengaja tidak punya izin memasang aplikasi → tampilkan info APK + jalan ke aplikasi Files
            apkPrompt.value = f.absolutePath; return
        }
        val cat = FileCategory.of(f.name)
        if (cat == FileCategory.VIDEO || cat == FileCategory.AUDIO || cat == FileCategory.IMAGES) {
            if (openMedia(ctx, f, cat)) return
        }
        val uri = try {
            FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        } catch (e: IllegalArgumentException) {
            toast(ctx, tr("Lokasi file ini tidak bisa dibagikan ke aplikasi lain", "This file's location can't be shared with other apps")); return
        }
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

    /** Selalu buka di aplikasi lain (pilihan "Buka dengan"), walau penampil bawaan aktif. */
    fun openExternal(ctx: Context, path: String) = open(ctx, path)

    private fun providerUri(ctx: Context, f: File): Uri? =
        runCatching { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f) }.getOrNull()

    /**
     * Cari URI MediaStore untuk file di [dir] (sekali kueri per volume). URI MediaStore membuat pemutar/galeri
     * bawaan (mis. Samsung) bisa menelusuri file lain di folder yang sama.
     */
    private fun mediaStoreUris(ctx: Context, dir: File, cat: FileCategory): Map<String, Uri> {
        val out = HashMap<String, Uri>()
        val vols = runCatching { MediaStore.getExternalVolumeNames(ctx) }.getOrDefault(emptySet())
        for (vol in vols) {
            val col = when (cat) {
                FileCategory.VIDEO -> MediaStore.Video.Media.getContentUri(vol)
                FileCategory.AUDIO -> MediaStore.Audio.Media.getContentUri(vol)
                else -> MediaStore.Images.Media.getContentUri(vol)
            }
            @Suppress("DEPRECATION")
            val data = MediaStore.MediaColumns.DATA
            runCatching {
                ctx.contentResolver.query(col, arrayOf(MediaStore.MediaColumns._ID, data), "$data LIKE ?", arrayOf(dir.absolutePath + "/%"), null)?.use { c ->
                    while (c.moveToNext()) {
                        val path = c.getString(1) ?: continue
                        if (File(path).parent == dir.absolutePath) out[path] = android.content.ContentUris.withAppendedId(col, c.getLong(0))
                    }
                }
            }
        }
        return out
    }

    /**
     * Buka video/audio/foto lewat pilihan aplikasi, sekaligus mengirim seluruh isi folder sebagai daftar putar
     * (seperti File Commander): ClipData + ekstra MX Player "video_list", dan URI MediaStore bila tersedia.
     */
    private fun openMedia(ctx: Context, f: File, cat: FileCategory): Boolean {
        val dir = f.parentFile ?: return false
        val all = (dir.listFiles { x -> x.isFile && !x.name.startsWith(".") && FileCategory.of(x.name) == cat } ?: arrayOf(f))
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        // Batasi ±200 item di sekitar file yang dipilih agar data intent tidak terlalu besar
        val idx = all.indexOfFirst { it.absolutePath == f.absolutePath }.coerceAtLeast(0)
        val from = (idx - 100).coerceAtLeast(0)
        val list = all.subList(from, minOf(all.size, from + 200))
        val ms = mediaStoreUris(ctx, dir, cat)
        val uris = list.mapNotNull { x -> (ms[x.absolutePath] ?: providerUri(ctx, x))?.let { x to it } }
        val main = uris.firstOrNull { it.first.absolutePath == f.absolutePath }?.second ?: return false
        val mime = mimeOf(f.name)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(main, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (uris.size > 1) {
            // Izin baca untuk semua file di daftar putar
            val clip = ClipData.newUri(ctx.contentResolver, f.name, main)
            uris.forEach { (_, u) -> if (u != main) clip.addItem(ClipData.Item(u)) }
            intent.clipData = clip
            // Daftar putar format MX Player (juga dibaca beberapa pemutar lain)
            intent.putExtra("video_list", uris.map { it.second }.toTypedArray<android.os.Parcelable>())
            intent.putExtra("video_list.name", uris.map { it.first.nameWithoutExtension }.toTypedArray())
            intent.putExtra("video_list.filename", uris.map { it.first.name }.toTypedArray())
            intent.putExtra("video_list_is_explicit", true)
        }
        intent.putExtra("title", f.nameWithoutExtension)
        return try {
            ctx.startActivity(
                Intent.createChooser(intent, tr("Buka dengan", "Open with"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
            true
        } catch (_: Throwable) {
            false
        }
    }

    /** APK yang sedang ditampilkan di dialog info (null = tidak ada). */
    val apkPrompt = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /**
     * Buka folder di aplikasi pengelola file sistem. Urutan: aplikasi Files (DocumentsUI) → Samsung My Files.
     * Mengembalikan false bila tidak ada yang bisa dibuka.
     */
    fun openFolder(ctx: Context, dir: File): Boolean {
        val root = android.os.Environment.getExternalStorageDirectory().absolutePath
        val rel = dir.absolutePath.removePrefix(root).trimStart('/')
        val docUri = android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:$rel")
        val attempts = listOf(
            Intent(Intent.ACTION_VIEW).setDataAndType(docUri, android.provider.DocumentsContract.Document.MIME_TYPE_DIR),
            Intent(Intent.ACTION_VIEW, docUri),
            Intent("samsung.myfiles.intent.action.LAUNCH_MY_FILES")
                .setPackage("com.sec.android.app.myfiles")
                .putExtra("samsung.myfiles.intent.extra.START_PATH", dir.absolutePath),
            ctx.packageManager.getLaunchIntentForPackage("com.sec.android.app.myfiles"),
        )
        for (i in attempts) {
            if (i == null) continue
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
                return true
            } catch (_: Throwable) {
            }
        }
        return false
    }

    private fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    /** Cache dibatasi ukuran memori (±24 MB), bukan jumlah, karena thumbnail galeri lebih besar. */
    private val thumbs = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val gate = Semaphore(2)

    /**
     * Pratinjau kecil untuk gambar & video (null untuk jenis lain).
     * Maks. 2 dekode bersamaan dan selalu diperkecil, agar foto/video besar tidak menghabiskan memori.
     */
    suspend fun thumbnail(path: String, category: FileCategory, px: Int = 144): Bitmap? {
        // Dua tingkat resolusi saja agar cache efektif: kecil (144) dan besar (≤ 480)
        val target = if (px <= 160) 144 else px.coerceAtMost(480)
        val key = "$path@$target"
        thumbs.get(key)?.let { return it }
        if (category != FileCategory.IMAGES && category != FileCategory.VIDEO) return null
        val bmp = gate.withPermit {
            try {
                if (category == FileCategory.IMAGES) decodeImage(path, target) else videoFrame(path, target)
            } catch (_: Throwable) {
                null
            }
        }
        if (bmp != null) thumbs.put(key, bmp)
        return bmp
    }

    private fun decodeImage(path: String, target: Int): Bitmap? {
        val f = File(path)
        if (f.length() > 80L * 1000 * 1000) return null // file mentah sangat besar: lewati
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var sample = 1
        while (minOf(o.outWidth, o.outHeight) / (sample * 2) >= target) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        })
    }

    private fun videoFrame(path: String, target: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(path)
            r.getScaledFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, target, target)
        } finally {
            runCatching { r.release() }
        }
    }
}
