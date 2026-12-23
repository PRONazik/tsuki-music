package app.pomnu.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Palette {
    val background = Color(0xFF101114)
    val surface = Color(0xFF1A1C21)
    val surfaceHigh = Color(0xFF24272E)
    val text = Color(0xFFECEDEF)
    val muted = Color(0xFF9BA0AA)
    val accent = Color(0xFF8FD3B6)
    val onAccent = Color(0xFF07291C)
    val forgot = Color(0xFF3A2A2C)
    val onForgot = Color(0xFFFFB3B0)
    val warning = Color(0xFFE8C06A)
}

@Composable
fun PomnuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.accent,
            onPrimary = Palette.onAccent,
            primaryContainer = Color(0xFF1F4A39),
            onPrimaryContainer = Color(0xFFC6F0DD),
            secondaryContainer = Color(0xFF2B3F37),
            onSecondaryContainer = Color(0xFFC6F0DD),
            background = Palette.background,
            onBackground = Palette.text,
            surface = Palette.background,
            onSurface = Palette.text,
            onSurfaceVariant = Palette.muted,
            surfaceContainerLow = Palette.surface,
            surfaceContainer = Palette.surface,
            surfaceContainerHigh = Palette.surfaceHigh,
            surfaceContainerHighest = Palette.surfaceHigh,
            error = Palette.onForgot,
        ),
        content = content,
    )
}
