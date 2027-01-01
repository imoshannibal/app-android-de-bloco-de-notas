package com.blocodenotas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.blocodenotas.R
import com.blocodenotas.data.cleanLabel
import com.blocodenotas.data.joinLabels

/** Etiquetas de uma nota, só para leitura. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabelTags(labels: List<String>, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEach { label ->
            Text(
                label,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
    }
}

/** Filtro da lista; tocar na etiqueta escolhida volta a mostrar tudo. */
@Composable
fun LabelFilter(labels: List<String>, selected: String?, onSelect: (String?) -> Unit, onEdit: () -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(labels, key = { it }) { label ->
            FilterChip(
                selected = label == selected,
                onClick = { onSelect(if (label == selected) null else label) },
                label = { Text(label) },
                modifier = Modifier.animateItem(),
                shape = CircleShape,
            )
        }
        item {
            IconButton(onClick = onEdit) { Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.edit_labels)) }
        }
    }
}

@Composable
private fun LabelField(value: String, onValueChange: (String) -> Unit, hint: String, onDone: () -> Unit, modifier: Modifier = Modifier) =
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.replace("\n", "").take(30)) },
        modifier = modifier,
        placeholder = { Text(hint) },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )

/** Escolhe as etiquetas de uma nota. @param existing as já usadas em outras notas. */
@Composable
fun ChooseLabelsDialog(current: List<String>, existing: List<String>, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(current) }
    var added by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var new by rememberSaveable { mutableStateOf("") }
    // Sugestões só para quem ainda não criou nenhuma.
    val suggestions = listOf(stringResource(R.string.label_work), stringResource(R.string.label_home), stringResource(R.string.label_study))
    val options = joinLabels(existing + current + added + if (existing.isEmpty()) suggestions else emptyList()).split('\n')
    fun add() {
        val label = cleanLabel(new)
        if (label.isEmpty()) return
        // "trabalho" marca a "Trabalho" que já existe.
        val match = options.firstOrNull { it.equals(label, ignoreCase = true) } ?: label.also { added = added + it }
        if (match !in chosen) chosen = chosen + match
        new = ""
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.labels)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { label ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(label in chosen, role = Role.Checkbox) { chosen = if (it) chosen + label else chosen - label }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(label in chosen, onCheckedChange = null)
                        Text(
                            label,
                            Modifier.padding(start = 14.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LabelField(new, { new = it }, stringResource(R.string.new_label), ::add, Modifier.weight(1f))
                    IconButton(onClick = ::add, enabled = new.isNotBlank()) {
                        Icon(Icons.Default.Add, stringResource(R.string.add_label))
                    }
                }
            }
        },
        // O que ficou digitado também vale, mesmo sem tocar no "+".
        confirmButton = { TextButton(onClick = { add(); onSave(joinLabels(chosen)) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Muda o nome ou apaga etiquetas em todas as notas. @param onRename recebe o nome novo, ou null para apagar. */
@Composable
fun EditLabelsDialog(labels: List<String>, onRename: (String, String?) -> Unit, onDismiss: () -> Unit) {
    var deleting by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_labels)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                labels.forEach { label ->
                    var name by remember(label) { mutableStateOf(label) }
                    val changed = cleanLabel(name).let { it.isNotEmpty() && it != label }
                    fun rename() { if (changed) onRename(label, cleanLabel(name)) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LabelField(name, { name = it }, label, ::rename, Modifier.weight(1f))
                        if (changed) IconButton(onClick = ::rename) { Icon(Icons.Default.Check, stringResource(R.string.rename_label, label)) }
                        else IconButton(onClick = { deleting = label }) { Icon(Icons.Default.Delete, stringResource(R.string.delete_label, label)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
    deleting?.let { label ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_label_title, label)) },
            text = { Text(stringResource(R.string.delete_label_body)) },
            confirmButton = { TextButton(onClick = { deleting = null; onRename(label, null) }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
