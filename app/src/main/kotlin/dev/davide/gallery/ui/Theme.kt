package dev.davide.gallery.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Deliberately restrained: in a gallery the pictures should be the only colour on screen. */
val Accent = Color(0xFF6EA8FF)

private val DarkColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF06101F),
    primaryContainer = Color(0xFF1D3357),
    onPrimaryContainer = Color(0xFFD9E6FF),
    secondary = Color(0xFF9BB6DE),
    background = Color(0xFF0B0B0D),
    onBackground = Color(0xFFE9EBEF),
    surface = Color(0xFF0B0B0D),
    onSurface = Color(0xFFE9EBEF),
    surfaceVariant = Color(0xFF191A1E),
    onSurfaceVariant = Color(0xFF9BA1AC),
    surfaceContainer = Color(0xFF141519),
    surfaceContainerHigh = Color(0xFF1D1F24),
    outline = Color(0xFF3A3D44),
    outlineVariant = Color(0xFF24262B),
    error = Color(0xFFE5484D),
    onError = Color(0xFF1A0709),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1667D8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7E6FF),
    onPrimaryContainer = Color(0xFF0A2C5C),
    secondary = Color(0xFF4A6280),
    background = Color(0xFFFAFAFB),
    onBackground = Color(0xFF15171A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF15171A),
    surfaceVariant = Color(0xFFECEEF2),
    onSurfaceVariant = Color(0xFF5D636D),
    surfaceContainer = Color(0xFFF4F5F8),
    surfaceContainerHigh = Color(0xFFEBEDF1),
    outline = Color(0xFFB6BBC4),
    outlineVariant = Color(0xFFE1E4E9),
    error = Color(0xFFD32F2F),
    onError = Color.White,
)

@Composable
fun GalleryTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content,
    )
}
