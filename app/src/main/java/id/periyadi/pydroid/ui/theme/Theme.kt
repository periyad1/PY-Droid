package id.periyadi.pydroid.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.periyadi.pydroid.R
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import id.periyadi.pydroid.data.AccentColor
import id.periyadi.pydroid.data.Prefs
import id.periyadi.pydroid.data.ThemeMode

/** Huruf tampilan & angka: Space Grotesk (OFL). Teks isi memakai font sistem One UI. */
@OptIn(ExperimentalTextApi::class)
val Grotesk = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.space_grotesk, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.space_grotesk, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

private val base = Typography()
val PYType = base.copy(
    displayLarge = base.displayLarge.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold),
    displayMedium = base.displayMedium.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold),
    displaySmall = base.displaySmall.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold),
    headlineLarge = base.headlineLarge.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 17.sp),
)

val PYShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Warna aksen aktif (dipakai grafik & gauge). Diperbarui oleh PYTheme. */
object ThemeState {
    @Volatile
    var accent: Color = Color(0xFF2EC4B6)
}

val Accent: Color get() = ThemeState.accent
val Accent2 = Color(0xFF7AA2F7)
val Warn = Color(0xFFFFB454)
val Danger = Color(0xFFFF6B6B)
val Good = Color(0xFF7BD88F)
val Violet = Color(0xFFC792EA)

private fun darkScheme(primary: Color) = darkColorScheme(
    primary = primary,
    onPrimary = Color(0xFF0A1416),
    primaryContainer = primary.copy(alpha = 0.25f).compositeOver(Color(0xFF161B22)),
    onPrimaryContainer = Color(0xFFE6F6F4),
    secondary = Accent2,
    onSecondary = Color(0xFF0B1B3D),
    secondaryContainer = Color(0xFF1E2A44),
    onSecondaryContainer = Color(0xFFD6E0FF),
    background = Color(0xFF0B0E13),
    onBackground = Color(0xFFE8EBF0),
    surface = Color(0xFF0B0E13),
    onSurface = Color(0xFFE8EBF0),
    surfaceVariant = Color(0xFF1F2833),
    onSurfaceVariant = Color(0xFF9AA3B0),
    surfaceContainerLowest = Color(0xFF080A0E),
    surfaceContainerLow = Color(0xFF0F141B),
    surfaceContainer = Color(0xFF121821),
    surfaceContainerHigh = Color(0xFF161C26),
    surfaceContainerHighest = Color(0xFF1F2833),
    outline = Color(0xFF2E3744),
    outlineVariant = Color(0xFF1E2631),
    error = Danger,
)

private fun lightScheme(primary: Color) = lightColorScheme(
    primary = primary,
    onPrimary = Color.White,
    primaryContainer = primary.copy(alpha = 0.18f).compositeOver(Color.White),
    onPrimaryContainer = Color(0xFF0B1F1D),
    secondary = Color(0xFF3D5AFE),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E8FF),
    onSecondaryContainer = Color(0xFF0B1B3D),
    background = Color(0xFFF3F5F8),
    onBackground = Color(0xFF14181F),
    surface = Color(0xFFF3F5F8),
    onSurface = Color(0xFF14181F),
    surfaceVariant = Color(0xFFE1E6EC),
    onSurfaceVariant = Color(0xFF55606D),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8F9FB),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF0F2F5),
    surfaceContainerHighest = Color(0xFFE6E9EE),
    outline = Color(0xFFB4BCC6),
    outlineVariant = Color(0xFFDDE2E8),
    error = Color(0xFFD32F2F),
)

@Composable
fun isDark(p: Prefs): Boolean = when (p.theme) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun PYTheme(p: Prefs, content: @Composable () -> Unit) {
    val dark = isDark(p)
    val ctx = LocalContext.current
    var scheme: ColorScheme = if (p.accent == AccentColor.DYNAMIC && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        val a = Color(if (p.accent == AccentColor.DYNAMIC) AccentColor.TEAL.argb else p.accent.argb)
        if (dark) darkScheme(a) else lightScheme(a)
    }
    if (p.hasBackground) {
        // Kartu & bilah tembus pandang agar gambar latar terlihat
        scheme = scheme.copy(
            background = Color.Transparent,
            surfaceContainer = scheme.surfaceContainer.copy(alpha = p.cardOpacity),
        )
    }
    ThemeState.accent = scheme.primary
    MaterialTheme(colorScheme = scheme, typography = PYType, shapes = PYShapes, content = content)
}

/**
 * Warna status pemantauan — TETAP, tidak mengikuti tema:
 * hijau = aman, oranye = waspada, merah = bahaya.
 */
fun levelColor(f: Float): Color = when {
    f >= 0.85f -> Danger
    f >= 0.65f -> Warn
    else -> Good
}

fun batteryColor(level: Int, charging: Boolean): Color = when {
    charging -> Good
    level <= 15 -> Danger
    level <= 30 -> Warn
    else -> Good
}
