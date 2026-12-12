package id.periyadi.pydroid.ui.theme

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
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFE6E9EF),
    surface = Color(0xFF0E1116),
    onSurface = Color(0xFFE6E9EF),
    surfaceVariant = Color(0xFF232A34),
    onSurfaceVariant = Color(0xFFA9B1BD),
    surfaceContainerLowest = Color(0xFF0A0D11),
    surfaceContainerLow = Color(0xFF12161C),
    surfaceContainer = Color(0xFF161B22),
    surfaceContainerHigh = Color(0xFF1C222B),
    surfaceContainerHighest = Color(0xFF232A34),
    outline = Color(0xFF3A424E),
    outlineVariant = Color(0xFF2A313B),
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
    MaterialTheme(colorScheme = scheme, content = content)
}

fun levelColor(f: Float): Color = when {
    f >= 0.85f -> Danger
    f >= 0.65f -> Warn
    else -> Accent
}
