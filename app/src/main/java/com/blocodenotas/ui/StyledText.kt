package com.blocodenotas.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import com.blocodenotas.data.Note
import com.blocodenotas.data.Span
import com.blocodenotas.data.TextStyles
import com.blocodenotas.data.parseSpans
import com.blocodenotas.data.segments
import com.blocodenotas.data.slice

/**
 * Cores de texto e marca-texto, na ordem de TextStyles. Todas têm contraste de pelo
 * menos 4,5:1 com qualquer cor de nota do mesmo tema.
 */
class TextPalette(val colors: List<Long>, val highlights: List<Long>) {
    fun color(styles: Set<String>) = colors.getOrNull(TextStyles.colors.indexOfFirst { it in styles })
    fun highlight(styles: Set<String>) = highlights.getOrNull(TextStyles.highlights.indexOfFirst { it in styles })
}

val LightText = TextPalette(
    listOf(0xFF8F1022, 0xFF7A3300, 0xFF0A4F1E, 0xFF0A3F8F, 0xFF5A1A8C, 0xFF3F4946),
    listOf(0xFFFFF27A, 0xFFB4F5A8, 0xFFFFC2DC, 0xFFBDE3FF),
)
private val DarkText = TextPalette(
    listOf(0xFFFFB3AE, 0xFFFFC48A, 0xFFA4F0AE, 0xFFB5D6FF, 0xFFE3C6FF, 0xFFC9D2CF),
    listOf(0xFF7A6200, 0xFF1F6B33, 0xFF8F2E5C, 0xFF225E96),
)

@Composable
fun textPalette() = if (isSystemInDarkTheme()) DarkText else LightText

/** Multiplicador do tamanho de um trecho. */
fun sizeOf(styles: Set<String>): Float = when {
    TextStyles.SMALL in styles -> 0.82f
    TextStyles.LARGE in styles -> 1.22f
    TextStyles.TITLE in styles -> 1.5f
    else -> 1f
}

fun isBold(styles: Set<String>) = TextStyles.BOLD in styles || TextStyles.TITLE in styles

fun styledText(text: String, spans: List<Span>, palette: TextPalette): AnnotatedString = buildAnnotatedString {
    append(text)
    segments(text.length, spans).filter { it.styles.isNotEmpty() }.forEach { segment ->
        val styles = segment.styles
        val decorations = listOfNotNull(
            TextDecoration.Underline.takeIf { TextStyles.UNDERLINE in styles },
            TextDecoration.LineThrough.takeIf { TextStyles.STRIKE in styles },
        )
        val size = sizeOf(styles)
        addStyle(
            SpanStyle(
                color = palette.color(styles)?.let { Color(it) } ?: Color.Unspecified,
                background = palette.highlight(styles)?.let { Color(it) } ?: Color.Unspecified,
                fontWeight = if (isBold(styles)) FontWeight.Bold else null,
                fontStyle = if (TextStyles.ITALIC in styles) FontStyle.Italic else null,
                fontSize = if (size == 1f) TextUnit.Unspecified else size.em,
                textDecoration = if (decorations.isEmpty()) null else TextDecoration.combine(decorations),
            ),
            segment.start,
            segment.end,
        )
    }
}

/** Corpo para leitura, sem espaços nas pontas e com a formatação. */
fun Note.styledBody(palette: TextPalette): AnnotatedString {
    if (checklist || spans.isEmpty()) return AnnotatedString(plainBody)
    val text = body.trim()
    val from = body.indexOf(text)
    return styledText(text, parseSpans(spans, body.length).slice(from, from + text.length), palette)
}
