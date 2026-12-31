package com.blocodenotas.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.runtime.remember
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    onBack: () -> Unit,
    viewModel: EditorViewModel = viewModel(factory = EditorViewModel.Factory),
) {
    val context = LocalContext.current
    val bodyFocus = remember { FocusRequester() }
    val note = viewModel.note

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
                        IconButton(onClick = { context.share(note) }, enabled = !note.isBlank) {
                            Icon(Icons.Default.Share, stringResource(R.string.share))
                        }
                        IconButton(onClick = { viewModel.delete(); onBack() }) {
                            Icon(Icons.Default.Delete, stringResource(R.string.delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (note == null) return@Scaffold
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
                text = if (note.updatedAt == 0L) stringResource(R.string.new_note) else editedLabel(note.updatedAt),
                modifier = Modifier.padding(start = 24.dp, top = 8.dp, end = 24.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = SECONDARY_ALPHA),
            )
            PlainTextField(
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
private fun PlainTextField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Default,
    maxLines: Int = Int.MAX_VALUE,
) {
    val color = MaterialTheme.colorScheme.onSurface
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        textStyle = textStyle.copy(color = color),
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
        .putExtra(Intent.EXTRA_TEXT, listOf(note.title, note.body).filter { it.isNotBlank() }.joinToString("\n\n"))
    startActivity(Intent.createChooser(send, null))
}
