package com.blocodenotas.ui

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.blocodenotas.R
import com.blocodenotas.data.CheckItem
import com.blocodenotas.data.withText

@Composable
fun ChecklistEditor(items: List<CheckItem>, onChange: (List<CheckItem>) -> Unit, modifier: Modifier = Modifier) {
    /** Item que deve receber o cursor depois da próxima composição. */
    var focusOn by remember { mutableStateOf(if (items.singleOrNull()?.text == "") 0 else null) }
    val content = MaterialTheme.colorScheme.onSurface

    Column(modifier.verticalScroll(rememberScrollState())) {
        items.forEachIndexed { index, item ->
            val focus = remember { FocusRequester() }
            LaunchedEffect(focusOn) {
                if (focusOn == index) {
                    focus.requestFocus()
                    focusOn = null
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = item.done,
                    onCheckedChange = { done -> onChange(items.mapIndexed { i, it -> if (i == index) it.copy(done = done) else it }) },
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
                        onChange(updated)
                    },
                    hint = stringResource(R.string.item_hint),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        textDecoration = if (item.done) TextDecoration.LineThrough else null,
                    ),
                    alpha = if (item.done) 0.6f else 1f,
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                IconButton(onClick = { onChange(items.filterIndexed { i, _ -> i != index }.ifEmpty { listOf(CheckItem("")) }) }) {
                    Icon(
                        Icons.Default.Clear,
                        stringResource(R.string.remove_item, item.text),
                        Modifier.size(18.dp),
                        tint = content.copy(alpha = SECONDARY_ALPHA),
                    )
                }
            }
        }
        TextButton(
            onClick = { focusOn = items.size; onChange(items + CheckItem("")) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.textButtonColors(contentColor = content),
        ) {
            Icon(Icons.Default.Add, contentDescription = null, Modifier.size(20.dp))
            Text(stringResource(R.string.add_item), Modifier.weight(1f).padding(start = 14.dp))
        }
    }
}
