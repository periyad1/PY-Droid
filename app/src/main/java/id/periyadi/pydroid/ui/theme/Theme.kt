package id.periyadi.pydroid.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFF2EC4B6)
val Accent2 = Color(0xFF7AA2F7)
val Warn = Color(0xFFFFB454)
val Danger = Color(0xFFFF6B6B)
val Good = Color(0xFF7BD88F)
val Violet = Color(0xFFC792EA)

private val PYColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF00201D),
    primaryContainer = Color(0xFF0F3B37),
    onPrimaryContainer = Color(0xFFB8F2EA),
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

@Composable
fun PYTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PYColors, content = content)
}

fun levelColor(f: Float): Color = when {
    f >= 0.85f -> Danger
    f >= 0.65f -> Warn
    else -> Accent
}
