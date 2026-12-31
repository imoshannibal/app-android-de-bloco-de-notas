package com.blocodenotas.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.blocodenotas.R

private val LightColors = lightColorScheme(
    primary = Color(0xFF22594B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF22594B),
    onPrimaryContainer = Color.White,
    background = Color(0xFFF7F8F6),
    onBackground = Color(0xFF1A1D1B),
    surface = Color(0xFFF7F8F6),
    onSurface = Color(0xFF1A1D1B),
    onSurfaceVariant = Color(0xFF545B57),
    surfaceContainerHigh = Color(0xFFE8EBE8),
    outline = Color(0xFF757D78),
    outlineVariant = Color(0xFFD3D8D4),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF93D1BE),
    onPrimary = Color(0xFF06382C),
    primaryContainer = Color(0xFF93D1BE),
    onPrimaryContainer = Color(0xFF06382C),
    background = Color(0xFF121513),
    onBackground = Color(0xFFE2E5E2),
    surface = Color(0xFF121513),
    onSurface = Color(0xFFE2E5E2),
    onSurfaceVariant = Color(0xFFB0B8B3),
    surfaceContainerHigh = Color(0xFF252A27),
    outline = Color(0xFF89918C),
    outlineVariant = Color(0xFF3A413D),
)

@Composable
fun NotesTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}

class NoteColor(@param:StringRes val label: Int, val light: Color, val dark: Color)

/** A posição na lista é gravada no banco: só acrescente cores no final. */
val NoteColors = listOf(
    NoteColor(R.string.color_none, Color.White, Color(0xFF1C201E)),
    NoteColor(R.string.color_yellow, Color(0xFFFFF0B8), Color(0xFF453A12)),
    NoteColor(R.string.color_green, Color(0xFFD8EDCB), Color(0xFF263D1E)),
    NoteColor(R.string.color_blue, Color(0xFFD0E6F5), Color(0xFF1B394B)),
    NoteColor(R.string.color_pink, Color(0xFFF9D8DC), Color(0xFF4C2830)),
    NoteColor(R.string.color_purple, Color(0xFFE3DAF5), Color(0xFF372C4F)),
)

@Composable
fun noteColor(index: Int): Color {
    val color = NoteColors.getOrElse(index) { NoteColors[0] }
    return if (isSystemInDarkTheme()) color.dark else color.light
}
