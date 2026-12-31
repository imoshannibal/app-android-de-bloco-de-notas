package com.blocodenotas.ui

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.blocodenotas.R

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6B4F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0B6B4F),
    onPrimaryContainer = Color.White,
    background = Color(0xFFEFF2F1),
    onBackground = Color(0xFF101614),
    surface = Color(0xFFEFF2F1),
    onSurface = Color(0xFF101614),
    onSurfaceVariant = Color(0xFF4C5753),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE3E9E6),
    secondaryContainer = Color(0xFFCDE9DE),
    onSecondaryContainer = Color(0xFF101614),
    inverseSurface = Color(0xFF101614),
    inverseOnSurface = Color(0xFFEFF2F1),
    inversePrimary = Color(0xFF6FE3B8),
    outline = Color(0xFF6C7873),
    outlineVariant = Color(0xFFD0D7D4),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6FE3B8),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF6FE3B8),
    onPrimaryContainer = Color(0xFF00382A),
    background = Color(0xFF0C100F),
    onBackground = Color(0xFFE8EDEB),
    surface = Color(0xFF0C100F),
    onSurface = Color(0xFFE8EDEB),
    onSurfaceVariant = Color(0xFFA9B4B0),
    surfaceContainer = Color(0xFF1C2321),
    surfaceContainerHigh = Color(0xFF1C2321),
    surfaceContainerHighest = Color(0xFF2B3431),
    secondaryContainer = Color(0xFF1F4A3C),
    onSecondaryContainer = Color(0xFFE8EDEB),
    inverseSurface = Color(0xFFE8EDEB),
    inverseOnSurface = Color(0xFF101614),
    inversePrimary = Color(0xFF0B6B4F),
    outline = Color(0xFF7F8B87),
    outlineVariant = Color(0xFF333D39),
)

/** As fontes são variáveis: um único arquivo atende a todos os pesos. */
@OptIn(ExperimentalTextApi::class)
private fun variableFamily(resId: Int, vararg weights: Int) = FontFamily(
    weights.map { weight ->
        Font(
            resId = resId,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

private val Display = variableFamily(R.font.bricolage_grotesque, 600, 700)
private val Text = variableFamily(R.font.figtree, 400, 500, 600)

private fun display(size: Int, line: Int, weight: Int = 700) = TextStyle(
    fontFamily = Display,
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = (-0.002).em,
)

private fun text(size: Int, line: Int, weight: Int = 400) = TextStyle(
    fontFamily = Text,
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = line.sp,
)

private val NotesTypography = Typography(
    headlineLarge = display(34, 38),
    headlineMedium = display(30, 35),
    headlineSmall = display(24, 29),
    titleLarge = display(24, 29),
    titleMedium = display(18, 22, 600),
    bodyLarge = text(17, 27),
    bodyMedium = text(15, 21),
    bodySmall = text(13, 18),
    labelLarge = text(15, 20, 600),
    labelMedium = text(13, 17, 500),
)

private val NotesShapes = Shapes(
    extraSmall = RoundedCornerShape(18.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun NotesTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = NotesTypography,
        shapes = NotesShapes,
        content = content,
    )
}

/** Cores em recursos (values e values-night) porque os widgets também as usam. */
class NoteColor(
    @param:StringRes val label: Int,
    @param:ColorRes val color: Int,
    @param:DrawableRes val widgetBackground: Int,
) {
    companion object {
        fun of(index: Int) = NoteColors.getOrElse(index) { NoteColors[0] }
    }
}

/** A posição na lista é gravada no banco: só acrescente cores no final. */
val NoteColors = listOf(
    NoteColor(R.string.color_none, R.color.note_none, R.drawable.widget_note_none),
    NoteColor(R.string.color_yellow, R.color.note_yellow, R.drawable.widget_note_yellow),
    NoteColor(R.string.color_green, R.color.note_green, R.drawable.widget_note_green),
    NoteColor(R.string.color_blue, R.color.note_blue, R.drawable.widget_note_blue),
    NoteColor(R.string.color_pink, R.color.note_pink, R.drawable.widget_note_pink),
    NoteColor(R.string.color_purple, R.color.note_purple, R.drawable.widget_note_purple),
)

@Composable
fun noteColor(index: Int): Color = colorResource(NoteColor.of(index).color)

/** Opacidade do texto secundário, legível sobre qualquer cor de nota. */
const val SECONDARY_ALPHA = 0.74f
