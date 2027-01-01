package com.blocodenotas.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import com.blocodenotas.R
import com.blocodenotas.data.Note
import com.blocodenotas.data.TextStyles

private val colorNames = listOf(
    R.string.text_red, R.string.text_orange, R.string.text_green, R.string.text_blue, R.string.text_purple, R.string.text_gray,
)
private val highlightNames = listOf(R.string.color_yellow, R.string.color_green, R.string.color_pink, R.string.color_blue)
private val sizeNames = listOf(R.string.size_small, R.string.size_large, R.string.size_title)
private val alignments = listOf(
    R.drawable.ic_align_start to R.string.align_start,
    R.drawable.ic_align_center to R.string.align_center,
    R.drawable.ic_align_end to R.string.align_end,
    R.drawable.ic_align_justify to R.string.align_justify,
)

/** Formatação do trecho selecionado (linha de cima) e da nota inteira (linha de baixo). */
@Composable
fun FormatBar(note: Note, viewModel: EditorViewModel, modifier: Modifier = Modifier) {
    val active = viewModel.activeStyles
    val palette = textPalette()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 3.dp,
    ) {
        BoxWithConstraints {
            // Nove botões e dois divisores cabem na largura das telas comuns; nas menores, a linha rola.
            val width = ((maxWidth - 8.dp - SeparatorWidth * 2) / 9).coerceIn(34.dp, 46.dp)
            CompositionLocalProvider(LocalToolWidth provides width) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    // As listas com caixinhas não têm formatação de trechos.
                    if (!note.checklist) {
                        ToolRow {
                            LetterTool("B", R.string.bold, TextStyles.BOLD, SpanStyle(fontWeight = FontWeight.Bold), active, viewModel)
                            LetterTool("I", R.string.italic, TextStyles.ITALIC, SpanStyle(fontStyle = FontStyle.Italic), active, viewModel)
                            LetterTool("U", R.string.underline, TextStyles.UNDERLINE, SpanStyle(textDecoration = TextDecoration.Underline), active, viewModel)
                            LetterTool("S", R.string.strike, TextStyles.STRIKE, SpanStyle(textDecoration = TextDecoration.LineThrough), active, viewModel)
                            Separator()
                            StyleMenu(
                                R.string.text_size, "z", TextStyles.sizes, sizeNames, R.string.size_normal, active, viewModel,
                                sample = { Text("T", fontSize = (16 * sizeOf(setOf(it))).sp, fontWeight = if (isBold(setOf(it))) FontWeight.Bold else null) },
                            ) { Text("Tt", fontSize = 18.sp, fontWeight = FontWeight.Medium) }
                            StyleMenu(
                                R.string.text_color, "c", TextStyles.colors, colorNames, R.string.color_default, active, viewModel,
                                sample = { Dot(palette.color(setOf(it))) },
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("A", fontSize = 17.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
                                    Box(Modifier.size(18.dp, 4.dp).background(palette.color(active)?.let { Color(it) } ?: LocalContentColor.current, CircleShape))
                                }
                            }
                            StyleMenu(
                                R.string.highlight, "m", TextStyles.highlights, highlightNames, R.string.highlight_none, active, viewModel,
                                sample = { Dot(palette.highlight(setOf(it))) },
                            ) {
                                Text(
                                    "A",
                                    Modifier
                                        .background(Color(palette.highlight(active) ?: palette.highlights[0]), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 6.dp),
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Separator()
                            IconTool(R.drawable.ic_bullets, R.string.bullets) { viewModel.toggleList(numbered = false) }
                            IconTool(R.drawable.ic_numbers, R.string.numbers) { viewModel.toggleList(numbered = true) }
                        }
                    }
                    ToolRow {
                        IconTool(R.drawable.ic_undo, R.string.undo, enabled = viewModel.canUndo, onClick = viewModel::undo)
                        IconTool(R.drawable.ic_redo, R.string.redo, enabled = viewModel.canRedo, onClick = viewModel::redo)
                        Separator()
                        FontMenu(note, onSelect = { viewModel.setTextStyle(font = it) })
                        Separator()
                        SizeStepper(note, onSelect = { viewModel.setTextStyle(size = it) })
                        if (!note.checklist) AlignMenu(note.align, onSelect = { viewModel.setTextStyle(align = it) })
                    }
                }
            }
        }
    }
}

private val LocalToolWidth = staticCompositionLocalOf { 44.dp }
private val SeparatorWidth = 9.dp

@Composable
private fun ToolRow(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    content = content,
)

@Composable
private fun AlignMenu(current: Int, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconTool(alignments.getOrElse(current) { alignments[0] }.first, R.string.alignment) { open = true }
        KeyboardMenu(open, onDismiss = { open = false }) {
            alignments.forEachIndexed { index, (icon, label) ->
                MenuOption(stringResource(label), index == current, leading = { Icon(painterResource(icon), contentDescription = null) }) {
                    open = false
                    onSelect(index)
                }
            }
        }
    }
}

@Composable
private fun Separator() = VerticalDivider(Modifier.height(24.dp).padding(horizontal = 4.dp))

/** @param selected null para botões que não ficam ligados. */
@Composable
private fun Tool(
    label: Int,
    selected: Boolean? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val description = stringResource(label)
    val color = LocalContentColor.current
    Box(
        modifier = Modifier
            .size(LocalToolWidth.current, 44.dp)
            .padding(vertical = 2.dp)
            .clip(CircleShape)
            .background(if (selected == true) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .then(
                if (selected == null) Modifier.clickable(enabled, role = Role.Button, onClick = onClick)
                else Modifier.toggleable(selected, enabled, Role.Switch) { onClick() },
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides color.copy(alpha = if (enabled) 1f else 0.38f)) { content() }
    }
}

@Composable
private fun IconTool(@DrawableRes icon: Int, label: Int, selected: Boolean? = null, enabled: Boolean = true, onClick: () -> Unit) =
    Tool(label, selected, enabled, onClick) { Icon(painterResource(icon), contentDescription = null) }

@Composable
private fun LetterTool(letter: String, label: Int, style: String, look: SpanStyle, active: Set<String>, viewModel: EditorViewModel) =
    Tool(label, style in active, onClick = { viewModel.toggleStyle(style) }) {
        Text(letter, Modifier.clearAndSetSemantics {}, style = TextStyle(fontSize = 19.sp, color = LocalContentColor.current).merge(look))
    }

@Composable
private fun Dot(color: Long?) = Box(
    Modifier
        .size(24.dp)
        .background(color?.let { Color(it) } ?: Color.Transparent, CircleShape)
        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f), CircleShape),
)

/** Botão com um menu de estilos do mesmo grupo, em que só um vale por vez. */
@Composable
private fun StyleMenu(
    label: Int,
    group: String,
    styles: List<String>,
    names: List<Int>,
    noneName: Int,
    active: Set<String>,
    viewModel: EditorViewModel,
    sample: @Composable (String) -> Unit,
    icon: @Composable () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val current = styles.firstOrNull { it in active }
    Box {
        Tool(label, onClick = { open = true }) { Box(Modifier.clearAndSetSemantics {}) { icon() } }
        KeyboardMenu(open, onDismiss = { open = false }) {
            MenuOption(stringResource(noneName), current == null) { open = false; viewModel.clearStyles(group) }
            styles.forEachIndexed { index, style ->
                MenuOption(stringResource(names[index]), style == current, leading = { sample(style) }) {
                    open = false
                    if (style != current) viewModel.toggleStyle(style)
                }
            }
        }
    }
}

/** Sem foco, o menu não fecha o teclado nem desfaz a seleção do texto. */
@Composable
private fun KeyboardMenu(open: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(open, onDismiss)
    DropdownMenu(open, onDismiss, properties = PopupProperties(focusable = false)) { content() }
}

@Composable
private fun MenuOption(label: String, selected: Boolean, leading: (@Composable () -> Unit)? = null, style: TextStyle? = null, onClick: () -> Unit) =
    DropdownMenuItem(
        text = { Text(label, style = style ?: MaterialTheme.typography.bodyLarge) },
        leadingIcon = leading,
        trailingIcon = if (selected) {
            { Icon(Icons.Default.Check, stringResource(R.string.option_selected)) }
        } else null,
        onClick = onClick,
    )

@Composable
private fun FontMenu(note: Note, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val description = stringResource(R.string.font)
    val font = noteFont(note)
    Box {
        Box(
            Modifier
                .height(44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button) { open = true }
                .semantics { contentDescription = description }
                .padding(horizontal = 8.dp)
                .widthIn(max = 104.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    font.label,
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = font.family),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, Modifier.size(20.dp))
            }
        }
        KeyboardMenu(open, onDismiss = { open = false }) {
            MenuOption(stringResource(R.string.app_default), note.font == 0) { open = false; onSelect(0) }
            NoteFont.entries.forEach {
                MenuOption(it.label, note.font == it.id, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = it.family)) {
                    open = false
                    onSelect(it.id)
                }
            }
        }
    }
}

@Composable
private fun SizeStepper(note: Note, onSelect: (Int) -> Unit) {
    val current = noteSize(note)
    val smaller = TextSizes.lastOrNull { it < current }
    val larger = TextSizes.firstOrNull { it > current }
    Tool(R.string.smaller_text, enabled = smaller != null, onClick = { smaller?.let(onSelect) }) {
        Text("A−", Modifier.clearAndSetSemantics {}, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
    Text("$current%", Modifier.widthIn(min = 44.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    Tool(R.string.larger_text, enabled = larger != null, onClick = { larger?.let(onSelect) }) {
        Text("A+", Modifier.clearAndSetSemantics {}, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}
