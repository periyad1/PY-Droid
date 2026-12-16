package id.periyadi.pydroid.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import id.periyadi.pydroid.util.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

enum class LangMode { SYSTEM, ID, EN }
enum class ThemeMode { SYSTEM, DARK, LIGHT }
enum class FmSort { NAME, SIZE, DATE, TYPE }

/** Mode tampilan File Manager. */
enum class FmView { LIST, COMPACT, GRID, GALLERY }

/** Warna aksen. DYNAMIC = Material You (warna dari wallpaper One UI). */
enum class AccentColor(val argb: Long, val idL: String, val enL: String) {
    TEAL(0xFF2EC4B6, "Toska", "Teal"),
    BLUE(0xFF7AA2F7, "Biru", "Blue"),
    VIOLET(0xFFB085F5, "Ungu", "Violet"),
    ORANGE(0xFFFF9F43, "Oranye", "Orange"),
    PINK(0xFFFF6B9D, "Merah muda", "Pink"),
    GREEN(0xFF7BD88F, "Hijau", "Green"),
    DYNAMIC(0, "Material You", "Material You"),
}

data class Prefs(
    val lang: LangMode = LangMode.SYSTEM,
    val theme: ThemeMode = ThemeMode.DARK,
    val accent: AccentColor = AccentColor.TEAL,
    /** Versi gambar latar (berubah tiap ganti gambar, agar UI memuat ulang). 0 = tanpa gambar. */
    val bgVersion: Long = 0L,
    /** Kegelapan lapisan di atas gambar latar, 0..0.9. */
    val bgDim: Float = 0.45f,
    val bgBlur: Boolean = false,
    /** Ketebalan kartu di atas gambar latar, 0.4..1. */
    val cardOpacity: Float = 0.82f,
    // --- File Manager ---
    val fmShowHidden: Boolean = false,
    val fmSort: FmSort = FmSort.NAME,
    val fmAscending: Boolean = true,
    val fmFoldersFirst: Boolean = true,
    val fmThumbs: Boolean = true,
    /** Foto & video dibuka di penampil bawaan PY-Droid (default); false = aplikasi lain. */
    val fmInternalViewer: Boolean = true,
    val widgetLive: Boolean = false,
    val widgetLiveSec: Int = 3,
    val qrSaveHistory: Boolean = true,
    val fmView: FmView = FmView.LIST,
    /** Ukuran thumbnail (dp) — arti tergantung mode: ikon daftar, ubin grid, atau kotak galeri. */
    val fmThumbSize: Int = 48,
    // --- Pemantau baterai ---
    val batteryGuard: Boolean = false,
    val chargeLimit: Int = 80,
    val tempLimit: Int = 42,
    // --- Penjaga Suhu ---
    val thermalGuard: Boolean = false,
    val thermalLimit: Int = 40,
    val thermalRise: Float = 2f,
    // --- Tools yang disematkan ---
    val pinned: List<String> = listOf("FILES", "SPEED", "WIFI"),
) {
    val hasBackground: Boolean get() = bgVersion > 0
}

object AppSettings {
    private const val FILE = "settings"
    private const val BG_FILE = "background.jpg"

    private val _prefs = MutableStateFlow(Prefs())
    val prefs: StateFlow<Prefs> = _prefs.asStateFlow()

    fun init(ctx: Context) {
        val sp = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val p = Prefs(
            lang = enumOr(sp.getString("lang", null), LangMode.SYSTEM),
            theme = enumOr(sp.getString("theme", null), ThemeMode.DARK),
            accent = enumOr(sp.getString("accent", null), AccentColor.TEAL),
            bgVersion = if (bgFile(ctx).exists()) sp.getLong("bgVersion", 1L).coerceAtLeast(1L) else 0L,
            bgDim = sp.getFloat("bgDim", 0.45f),
            bgBlur = sp.getBoolean("bgBlur", false),
            cardOpacity = sp.getFloat("cardOpacity", 0.82f),
            fmShowHidden = sp.getBoolean("fmShowHidden", false),
            fmSort = enumOr(sp.getString("fmSort", null), FmSort.NAME),
            fmAscending = sp.getBoolean("fmAscending", true),
            fmFoldersFirst = sp.getBoolean("fmFoldersFirst", true),
            fmThumbs = sp.getBoolean("fmThumbs", true),
            fmInternalViewer = sp.getBoolean("fmInternalViewer", true),
            widgetLive = sp.getBoolean("widgetLive", false),
            widgetLiveSec = sp.getInt("widgetLiveSec", 3),
            qrSaveHistory = sp.getBoolean("qrSaveHistory", true),
            fmView = enumOr(sp.getString("fmView", null), FmView.LIST),
            fmThumbSize = sp.getInt("fmThumbSize", 48),
            batteryGuard = sp.getBoolean("batteryGuard", false),
            chargeLimit = sp.getInt("chargeLimit", 80),
            tempLimit = sp.getInt("tempLimit", 42),
            thermalGuard = sp.getBoolean("thermalGuard", false),
            thermalLimit = sp.getInt("thermalLimit", 40),
            thermalRise = sp.getFloat("thermalRise", 2f),
            pinned = sp.getString("pinned", null)?.split(',')?.filter { it.isNotBlank() } ?: listOf("FILES", "SPEED", "WIFI"),
        )
        apply(ctx, p, save = false)
    }

    fun update(ctx: Context, change: (Prefs) -> Prefs) = apply(ctx, change(_prefs.value), save = true)

    private fun apply(ctx: Context, p: Prefs, save: Boolean) {
        Lang.english = when (p.lang) {
            LangMode.EN -> true
            LangMode.ID -> false
            LangMode.SYSTEM -> Locale.getDefault().language !in setOf("in", "id")
        }
        _prefs.value = p
        if (save) {
            ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
                .putString("lang", p.lang.name)
                .putString("theme", p.theme.name)
                .putString("accent", p.accent.name)
                .putLong("bgVersion", p.bgVersion)
                .putFloat("bgDim", p.bgDim)
                .putBoolean("bgBlur", p.bgBlur)
                .putFloat("cardOpacity", p.cardOpacity)
                .putBoolean("fmShowHidden", p.fmShowHidden)
                .putString("fmSort", p.fmSort.name)
                .putBoolean("fmAscending", p.fmAscending)
                .putBoolean("fmFoldersFirst", p.fmFoldersFirst)
                .putBoolean("fmThumbs", p.fmThumbs)
                .putBoolean("fmInternalViewer", p.fmInternalViewer)
                .putBoolean("widgetLive", p.widgetLive)
                .putInt("widgetLiveSec", p.widgetLiveSec)
                .putBoolean("qrSaveHistory", p.qrSaveHistory)
                .putString("fmView", p.fmView.name)
                .putInt("fmThumbSize", p.fmThumbSize)
                .putBoolean("batteryGuard", p.batteryGuard)
                .putInt("chargeLimit", p.chargeLimit)
                .putInt("tempLimit", p.tempLimit)
                .putBoolean("thermalGuard", p.thermalGuard)
                .putInt("thermalLimit", p.thermalLimit)
                .putFloat("thermalRise", p.thermalRise)
                .putString("pinned", p.pinned.joinToString(","))
                .apply()
        }
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, def: T): T =
        name?.let { n -> enumValues<T>().firstOrNull { it.name == n } } ?: def

    fun bgFile(ctx: Context): File = File(ctx.filesDir, BG_FILE)

    /** Salin & perkecil gambar pilihan pengguna ke penyimpanan aplikasi (maks. sisi panjang 2160 px). */
    fun setBackground(ctx: Context, uri: Uri): Boolean {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            var sample = 1
            while (maxOf(opts.outWidth, opts.outHeight) / (sample * 2) >= 2160) sample *= 2
            val bmp = ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return false
            bgFile(ctx).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bmp.recycle()
            update(ctx) { it.copy(bgVersion = System.currentTimeMillis()) }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun clearBackground(ctx: Context) {
        bgFile(ctx).delete()
        update(ctx) { it.copy(bgVersion = 0L) }
    }

    fun loadBackground(ctx: Context): Bitmap? = try {
        BitmapFactory.decodeFile(bgFile(ctx).absolutePath)
    } catch (_: Throwable) {
        null
    }
}
