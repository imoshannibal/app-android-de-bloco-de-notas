package com.blocodenotas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.blocodenotas.R
import com.blocodenotas.data.CheckItem
import com.blocodenotas.data.doneLast
import com.blocodenotas.data.withText
import kotlin.math.abs

/**
 * @param onChange o segundo valor diz se a mudança é de digitação, para o "desfazer" agrupar.
 */
@Composable
fun ChecklistEditor(
    items: List<CheckItem>,
    textStyle: TextStyle,
    onChange: (List<CheckItem>, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    /** Item que deve receber o cursor depois da próxima composição. */
    var focusOn by remember { mutableStateOf(if (items.singleOrNull()?.text == "") 0 else null) }
    val content = MaterialTheme.colorScheme.onSurface
    val reorder = remember { ReorderState() }
    reorder.items = items
    reorder.onMove = { onChange(it, false) }

    Column(modifier.verticalScroll(rememberScrollState())) {
        items.forEachIndexed { index, item ->
            val focus = remember { FocusRequester() }
            LaunchedEffect(focusOn) {
                if (focusOn == index) {
                    focus.requestFocus()
                    focusOn = null
                }
            }
            val dragged = reorder.dragging == index
            Row(
                modifier = Modifier
                    .zIndex(if (dragged) 1f else 0f)
                    .onSizeChanged { reorder.heights[index] = it.height }
                    .graphicsLayer { translationY = if (dragged) reorder.offset else 0f }
                    .background(
                        if (dragged) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                        MaterialTheme.shapes.small,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DragHandle(index, item, items.lastIndex, reorder)
                Checkbox(
                    checked = item.done,
                    onCheckedChange = { done -> onChange(items.mapIndexed { i, it -> if (i == index) it.copy(done = done) else it }, false) },
                    modifier = Modifier.semantics { contentDescription = item.text },
                    colors = CheckboxDefaults.colors(
                        checkedColor = content,
                        uncheckedColor = content,
                        checkmarkColor = MaterialTheme.colorScheme.background,
                    ),
                )
                PlainTextField(
                    value = item.text,
                    onValueChange = { text ->
                        val updated = items.withText(index, text)
                        if (updated.size > items.size) focusOn = index + updated.size - items.size
                        onChange(updated, updated.size == items.size)
                    },
                    hint = stringResource(R.string.item_hint),
                    textStyle = textStyle.copy(
                        textAlign = TextAlign.Start,
                        textDecoration = if (item.done) TextDecoration.LineThrough else null,
                    ),
                    alpha = if (item.done) 0.6f else 1f,
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                IconButton(onClick = { onChange(items.filterIndexed { i, _ -> i != index }.ifEmpty { listOf(CheckItem("")) }, false) }) {
                    Icon(
                        Icons.Default.Clear,
                        stringResource(R.string.remove_item, item.text),
                        Modifier.size(18.dp),
                        tint = content.copy(alpha = SECONDARY_ALPHA),
                    )
                }
            }
        }
        ListAction(Icons.Default.Add, R.string.add_item) { focusOn = items.size; onChange(items + CheckItem(""), false) }
        val sorted = items.doneLast()
        if (sorted != items) ListAction(Icons.Default.KeyboardArrowDown, R.string.done_last) { onChange(sorted, false) }
    }
}

@Composable
private fun ListAction(icon: ImageVector, label: Int, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp))
        Text(stringResource(label), Modifier.weight(1f).padding(start = 14.dp))
    }
}

/** Item sendo arrastado. O dedo continua preso à linha onde começou, mesmo depois que os itens trocam de lugar. */
private class ReorderState {
    var items = emptyList<CheckItem>()
    var onMove: (List<CheckItem>) -> Unit = {}
    val heights = HashMap<Int, Int>()
    var dragging by mutableStateOf<Int?>(null)
    var offset by mutableFloatStateOf(0f)

    fun move(from: Int, to: Int) {
        if (from !in items.indices || to !in items.indices) return
        items = items.toMutableList().apply { add(to, removeAt(from)) }
        onMove(items)
    }

    fun drag(by: Float) {
        offset += by
        while (true) {
            val at = dragging ?: return
            val next = at + if (offset > 0) 1 else -1
            val height = heights[next]?.takeIf { next in items.indices } ?: return
            // Troca só quando passa da metade do vizinho; na metade exata, os dois trocariam sem parar.
            if (abs(offset) <= height / 2f) return
            heights[next] = heights[at] ?: height
            heights[at] = height
            move(at, next)
            offset += if (next > at) -height else height
            dragging = next
        }
    }

    fun stop() {
        dragging = null
        offset = 0f
    }
}

@Composable
private fun DragHandle(index: Int, item: CheckItem, last: Int, reorder: ReorderState) {
    val description = stringResource(R.string.move_item, item.text)
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)
    Box(
        modifier = Modifier
            .size(width = 32.dp, height = 48.dp)
            .pointerInput(index) {
                detectVerticalDragGestures(
                    onDragStart = { reorder.dragging = index },
                    onDragEnd = reorder::stop,
                    onDragCancel = reorder::stop,
                ) { change, by -> change.consume(); reorder.drag(by) }
            }
            .semantics {
                contentDescription = description
                // Quem usa leitor de tela não consegue arrastar.
                customActions = listOfNotNull(
                    CustomAccessibilityAction(up) { reorder.move(index, index - 1); true }.takeIf { index > 0 },
                    CustomAccessibilityAction(down) { reorder.move(index, index + 1); true }.takeIf { index < last },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_drag),
            contentDescription = null,
            Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = SECONDARY_ALPHA),
        )
    }
}
