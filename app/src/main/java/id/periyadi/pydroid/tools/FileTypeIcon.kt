package id.periyadi.pydroid.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContactPage
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Ikon, warna, dan label per jenis file (berdasarkan ekstensi). */
data class FileType(val icon: ImageVector, val color: Color)

private val PDF = FileType(Icons.Rounded.PictureAsPdf, Color(0xFFE5252A))
private val WORD = FileType(Icons.Rounded.Description, Color(0xFF2B6CD9))
private val SHEET = FileType(Icons.Rounded.TableChart, Color(0xFF1E8E4F))
private val SLIDE = FileType(Icons.Rounded.Slideshow, Color(0xFFE2622B))
private val TEXT = FileType(Icons.AutoMirrored.Rounded.Article, Color(0xFF78909C))
private val BOOK = FileType(Icons.AutoMirrored.Rounded.MenuBook, Color(0xFF9C6B3E))
private val CODE = FileType(Icons.Rounded.Code, Color(0xFF7C6CF2))
private val DATA = FileType(Icons.Rounded.DataObject, Color(0xFF8E7CC3))
private val WEB = FileType(Icons.Rounded.Web, Color(0xFFEF6C00))
private val SHELL = FileType(Icons.Rounded.Terminal, Color(0xFF546E7A))
private val APK = FileType(Icons.Rounded.Android, Color(0xFF3DBE6E))
private val ZIP = FileType(Icons.Rounded.FolderZip, Color(0xFFE0A100))
private val AUDIO = FileType(Icons.Rounded.MusicNote, Color(0xFFE0457B))
private val VIDEO = FileType(Icons.Rounded.Movie, Color(0xFF8A63D2))
private val IMAGE = FileType(Icons.Rounded.Image, Color(0xFF14A89C))
private val SUB = FileType(Icons.Rounded.Subtitles, Color(0xFF607D8B))
private val FONT = FileType(Icons.Rounded.FontDownload, Color(0xFF5C6BC0))
private val DISK = FileType(Icons.Rounded.Album, Color(0xFF6D7B8A))
private val DB = FileType(Icons.Rounded.Storage, Color(0xFF00897B))
private val CONTACT = FileType(Icons.Rounded.ContactPage, Color(0xFF26A69A))
private val CAL = FileType(Icons.Rounded.Event, Color(0xFFD84343))
private val MODEL = FileType(Icons.Rounded.ViewInAr, Color(0xFF0097A7))
private val LOCKED = FileType(Icons.Rounded.Lock, Color(0xFF2EC4B6))
private val OTHER = FileType(Icons.AutoMirrored.Rounded.InsertDriveFile, Color(0xFF7A8594))

private val byExt: Map<String, FileType> = HashMap<String, FileType>().apply {
    put("pdf", PDF)
    listOf("doc", "docx", "docm", "dot", "dotx", "odt", "rtf", "pages", "hwp", "wps").forEach { put(it, WORD) }
    listOf("xls", "xlsx", "xlsm", "xlt", "xltx", "ods", "csv", "tsv", "numbers").forEach { put(it, SHEET) }
    listOf("ppt", "pptx", "pptm", "pps", "ppsx", "odp", "key").forEach { put(it, SLIDE) }
    listOf("txt", "md", "log", "ini", "cfg", "conf", "nfo").forEach { put(it, TEXT) }
    listOf("epub", "mobi", "azw", "azw3", "fb2", "djvu", "cbz", "cbr").forEach { put(it, BOOK) }
    listOf("kt", "kts", "java", "py", "c", "h", "cpp", "hpp", "cs", "js", "ts", "jsx", "tsx", "go", "rs", "swift", "php", "rb", "dart", "lua", "m", "r", "tex", "css", "scss", "gradle").forEach { put(it, CODE) }
    listOf("json", "xml", "yaml", "yml", "toml", "plist").forEach { put(it, DATA) }
    listOf("html", "htm", "xhtml", "mht", "mhtml", "url").forEach { put(it, WEB) }
    listOf("sh", "bat", "cmd", "ps1").forEach { put(it, SHELL) }
    listOf("apk", "apks", "xapk", "apkm", "aab").forEach { put(it, APK) }
    listOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst", "lz", "cab", "jar").forEach { put(it, ZIP) }
    listOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "amr", "wma", "mid", "midi", "m4b").forEach { put(it, AUDIO) }
    listOf("mp4", "mkv", "mov", "avi", "3gp", "webm", "m4v", "ts", "wmv", "flv", "mpg", "mpeg").forEach { put(it, VIDEO) }
    listOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "dng", "raw", "svg", "tif", "tiff", "ico", "avif", "psd").forEach { put(it, IMAGE) }
    listOf("srt", "vtt", "ass", "ssa", "sub").forEach { put(it, SUB) }
    listOf("ttf", "otf", "woff", "woff2").forEach { put(it, FONT) }
    listOf("iso", "img", "dmg", "vhd", "bin").forEach { put(it, DISK) }
    listOf("db", "sqlite", "sqlite3", "sql", "mdb", "accdb").forEach { put(it, DB) }
    listOf("vcf", "vcard").forEach { put(it, CONTACT) }
    listOf("ics", "ical").forEach { put(it, CAL) }
    listOf("obj", "stl", "fbx", "glb", "gltf", "3mf", "step", "stp", "dwg", "dxf").forEach { put(it, MODEL) }
    put("pyh", LOCKED)
}

fun fileType(name: String): FileType = byExt[name.substringAfterLast('.', "").lowercase()] ?: OTHER

/** Label ekstensi singkat (maks. 4 huruf), mis. PDF, DOCX, XLSX. */
fun extLabel(name: String): String? =
    name.substringAfterLast('.', "").takeIf { it.isNotEmpty() && it.length <= 5 && it != name }?.uppercase()?.take(4)

/**
 * Ikon jenis file: latar berwarna lembut, ikon berwarna, dan label ekstensi di bawah
 * (label disembunyikan pada ukuran kecil agar tetap rapi).
 */
@Composable
fun FileTypeGlyph(name: String, size: Dp, modifier: Modifier = Modifier.size(size), radius: Dp = 8.dp, background: Boolean = true) {
    val t = fileType(name)
    val label = if (size >= 34.dp) extLabel(name) else null
    Box(
        modifier.clip(RoundedCornerShape(radius)).let { if (background) it.background(t.color.copy(alpha = 0.16f)) else it },
        contentAlignment = Alignment.Center,
    ) {
        val iconSize = (size * if (label != null) 0.46f else 0.58f).coerceIn(14.dp, 64.dp)
        Icon(
            t.icon, null, tint = t.color,
            modifier = Modifier.size(iconSize).let { if (label != null) it.align(Alignment.Center).padding(bottom = size * 0.16f) else it },
        )
        if (label != null) {
            val fs = (size.value * 0.2f).coerceIn(7f, 14f)
            Text(
                label,
                color = Color.White,
                fontSize = fs.sp,
                lineHeight = fs.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = size * 0.08f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(t.color)
                    .padding(horizontal = (fs * 0.35f).dp, vertical = 1.dp),
            )
        }
    }
}
