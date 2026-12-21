package id.periyadi.pydroid

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.tools.MediaViewerItems
import id.periyadi.pydroid.tools.ViewItem
import id.periyadi.pydroid.ui.theme.PYTheme
import id.periyadi.pydroid.util.tr
import java.io.File

/**
 * Menerima foto/video dari aplikasi lain ("Buka dengan PY-Droid" / "Bagikan ke PY-Droid", mis. dari PY-Save,
 * Galeri, WhatsApp) dan menampilkannya di penampil bawaan PY-Droid.
 *
 * Keamanan: hanya membaca URI yang izinnya diberikan pengirim. File di area pribadi PY-Droid
 * (data aplikasi, cache, brankas PY-Hide) dan URI FileProvider PY-Droid sendiri ditolak, agar aplikasi lain
 * tidak bisa memancing PY-Droid menampilkan atau membagikan isinya.
 */
class ViewerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        val items = runCatching { collect(intent) }.getOrDefault(emptyList())
        if (items.isEmpty()) {
            Toast.makeText(this, tr("Tidak ada foto/video yang bisa dibuka", "No photo or video to open"), Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        setContent {
            val prefs by AppSettings.prefs.collectAsStateWithLifecycle()
            PYTheme(prefs) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    MediaViewerItems(
                        items, 0,
                        extraAction = { item ->
                            if (item.file == null) IconButton(onClick = { saveCopy(item) }) {
                                Icon(Icons.Rounded.Download, tr("Simpan salinan", "Save a copy"), tint = Color.White)
                            }
                        },
                    ) { finish() }
                }
            }
        }
    }

    private fun collect(i: Intent): List<ViewItem> {
        val uris = when (i.action) {
            Intent.ACTION_VIEW -> listOfNotNull(i.data)
            Intent.ACTION_SEND -> listOfNotNull(streamExtra(i))
            Intent.ACTION_SEND_MULTIPLE -> streamList(i)
            else -> emptyList()
        }
        return uris.take(500).mapNotNull { u -> item(u, i.type) }
    }

    @Suppress("DEPRECATION")
    private fun streamExtra(i: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun streamList(i: Intent): List<Uri> =
        (if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableArrayListExtra(Intent.EXTRA_STREAM))
            .orEmpty()

    /** true bila URI menunjuk ke data pribadi PY-Droid sendiri. */
    private fun isOwnPrivate(u: Uri): Boolean {
        if (u.authority?.startsWith(packageName) == true) return true
        if (u.scheme == "file") {
            val path = runCatching { File(u.path ?: return true).canonicalPath }.getOrNull() ?: return true
            val own = listOfNotNull(applicationInfo.dataDir, filesDir.parentFile?.canonicalPath, cacheDir.canonicalPath,
                getExternalFilesDir(null)?.parentFile?.canonicalPath)
            if (own.any { path.startsWith(it) }) return true
            if (path.contains("/PY-Hide/") || path.endsWith(".pyh")) return true
        }
        return false
    }

    private fun item(u: Uri, hint: String?): ViewItem? {
        if (u.scheme != "content" && u.scheme != "file") return null
        if (isOwnPrivate(u)) return null
        var name: String? = null
        var size = -1L
        if (u.scheme == "content") runCatching {
            contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    name = c.getString(0)
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        }
        val file = if (u.scheme == "file") u.path?.let { File(it) }?.takeIf { it.canRead() } else null
        if (file != null) { name = file.name; size = file.length() }
        val mime = runCatching { contentResolver.getType(u) }.getOrNull()
            ?: hint?.takeIf { !it.endsWith("/*") }
            ?: name?.substringAfterLast('.', "")?.lowercase()?.let { android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
            ?: hint
        val video = mime?.startsWith("video/") == true
        if (!video && mime?.startsWith("image/") != true) return null
        return ViewItem(u, name ?: u.lastPathSegment ?: "media", video, size, file, mime)
    }

    /** File dari aplikasi lain hanya bisa dibaca sementara → tawarkan salinan permanen di Unduhan/PY-Droid. */
    private fun saveCopy(item: ViewItem) {
        val ok = runCatching {
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, item.name)
                item.mime?.let { put(MediaStore.MediaColumns.MIME_TYPE, it) }
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PY-Droid")
            }
            val dst = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: error("insert")
            contentResolver.openInputStream(item.uri).use { input ->
                contentResolver.openOutputStream(dst).use { out -> input!!.copyTo(out!!) }
            }
        }.isSuccess
        Toast.makeText(
            this,
            if (ok) tr("Disalin ke Unduhan/PY-Droid", "Copied to Downloads/PY-Droid") else tr("Gagal menyimpan salinan", "Couldn't save a copy"),
            Toast.LENGTH_SHORT,
        ).show()
    }
}
