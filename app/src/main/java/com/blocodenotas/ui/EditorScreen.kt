package com.blocodenotas.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.blocodenotas.R
import com.blocodenotas.data.Note
import com.blocodenotas.data.parseChecklist

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    onBack: () -> Unit,
    viewModel: EditorViewModel = viewModel(factory = EditorViewModel.Factory),
) {
    val context = LocalContext.current
    val bodyFocus = remember { FocusRequester() }
    val note = viewModel.note
    var choosingReminder by rememberSaveable { mutableStateOf(false) }

    // Ao ir para segundo plano o processo pode ser encerrado: grava já.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.save() }

    // Nota nova: já abre com o teclado pronto.
    LaunchedEffect(note != null) {
        if (note != null && note.id == 0L && note.isBlank) bodyFocus.requestFocus()
    }

    val background by animateColorAsState(
        if (note == null || note.color == 0) MaterialTheme.colorScheme.background else noteColor(note.color),
        label = "fundo",
    )
    Scaffold(
        containerColor = background,
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            TopAppBar(
                title = {},
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    if (note != null) {
                        IconButton(onClick = viewModel::togglePin) {
                            Icon(
                                painterResource(if (note.pinned) R.drawable.ic_pin else R.drawable.ic_pin_outline),
                                stringResource(if (note.pinned) R.string.unpin else R.string.pin),
                            )
                        }
                        IconButton(onClick = viewModel::toggleChecklist) {
                            Icon(
                                painterResource(R.drawable.ic_checklist),
                                stringResource(if (note.checklist) R.string.make_text else R.string.make_checklist),
                            )
                        }
                        IconButton(onClick = { choosingReminder = true }, enabled = !note.isBlank) {
                            Icon(
                                if (note.reminderAt != 0L) Icons.Default.Notifications else Icons.Outlined.Notifications,
                                stringResource(R.string.reminder),
                            )
                        }
                        EditorMenu(
                            canShare = !note.isBlank,
                            onShare = { context.share(note) },
                            onDelete = { viewModel.delete(); onBack() },
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (note == null) return@Scaffold
        if (choosingReminder) {
            ReminderDialog(
                current = note.reminderAt,
                onSet = { choosingReminder = false; viewModel.setReminder(it) },
                onDismiss = { choosingReminder = false },
            )
        }
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            PlainTextField(
                value = note.title,
                onValueChange = viewModel::setTitle,
                hint = stringResource(R.string.title_hint),
                textStyle = MaterialTheme.typography.headlineMedium,
                imeAction = ImeAction.Next,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, top = 8.dp, end = 24.dp),
            )
            Text(
                text = if (note.updatedAt == 0L) stringResource(R.string.new_note) else momentLabel(note.updatedAt),
                modifier = Modifier.padding(start = 24.dp, top = 8.dp, end = 24.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = SECONDARY_ALPHA),
            )
            if (note.reminderAt != 0L) ReminderChip(note.reminderAt, onClick = { choosingReminder = true })
            if (note.checklist) ChecklistEditor(
                items = parseChecklist(note.body),
                onChange = viewModel::setItems,
                modifier = Modifier.fillMaxWidth().weight(1f).padding(start = 12.dp, top = 12.dp, end = 12.dp),
            ) else PlainTextField(
                value = note.body,
                onValueChange = viewModel::setBody,
                hint = stringResource(R.string.body_hint),
                textStyle = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(start = 24.dp, top = 20.dp, end = 24.dp)
                    .focusRequester(bodyFocus),
            )
            ColorPicker(
                selected = note.color,
                onSelect = viewModel::setColor,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun EditorMenu(canShare: Boolean, onShare: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.MoreVert, stringResource(R.string.more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.share)) },
                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                enabled = canShare,
                onClick = { open = false; onShare() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete)) },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                onClick = { open = false; onDelete() },
            )
        }
    }
}

@Composable
private fun ReminderChip(at: Long, onClick: () -> Unit) {
    val content = MaterialTheme.colorScheme.onSurface
    AssistChip(
        onClick = onClick,
        label = { Text(momentLabel(at)) },
        leadingIcon = { Icon(Icons.Default.Notifications, contentDescription = null, Modifier.size(18.dp)) },
        modifier = Modifier.padding(start = 24.dp, top = 6.dp, end = 24.dp),
        shape = CircleShape,
        colors = AssistChipDefaults.assistChipColors(labelColor = content, leadingIconContentColor = content),
        border = BorderStroke(1.dp, content.copy(alpha = 0.4f)),
    )
}

@Composable
internal fun PlainTextField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Default,
    maxLines: Int = Int.MAX_VALUE,
    alpha: Float = 1f,
) {
    val color = MaterialTheme.colorScheme.onSurface
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        textStyle = textStyle.copy(color = color.copy(alpha = alpha)),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = imeAction,
        ),
        maxLines = maxLines,
        cursorBrush = SolidColor(color),
        decorationBox = { field ->
            Box {
                if (value.isEmpty()) Text(hint, style = textStyle, color = color.copy(alpha = HINT_ALPHA))
                field()
            }
        },
    )
}

@Composable
private fun ColorPicker(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 3.dp,
    ) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp).selectableGroup()) {
            NoteColors.forEachIndexed { index, color ->
                val label = stringResource(color.label)
                val isSelected = index == selected
                val size by animateDpAsState(if (isSelected) 36.dp else 28.dp, label = "tamanho")
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .selectable(isSelected, role = Role.RadioButton) { onSelect(index) }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(size)
                            .background(noteColor(index), CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) Icon(Icons.Default.Check, contentDescription = null, Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

private const val HINT_ALPHA = 0.6f

private fun Context.share(note: Note) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, note.title)
        .putExtra(Intent.EXTRA_TEXT, listOf(note.title.trim(), note.plainBody).filter { it.isNotBlank() }.joinToString("\n\n"))
    startActivity(Intent.createChooser(send, null))
}
