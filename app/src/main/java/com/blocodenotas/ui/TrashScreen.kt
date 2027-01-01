package com.blocodenotas.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import com.blocodenotas.data.Note
import com.blocodenotas.data.NoteRepository
import kotlinx.coroutines.launch

@Composable
fun TrashScreen(onBack: () -> Unit) {
    val repository = (LocalContext.current.applicationContext as NotesApp).repository
    val notes by repository.trash.collectAsStateWithLifecycle(null)
    /** Ação definitiva aguardando confirmação. */
    var confirm by remember { mutableStateOf<(suspend () -> Unit)?>(null) }

    SimpleScreen(
        title = stringResource(R.string.trash),
        onBack = onBack,
        actions = {
            if (!notes.isNullOrEmpty()) {
                TextButton(onClick = { confirm = { repository.emptyTrash() } }) {
                    Text(stringResource(R.string.empty_trash))
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = padding.calculateTopPadding(),
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val trashed = notes ?: return@LazyColumn
            item {
                Text(
                    if (trashed.isEmpty()) stringResource(R.string.trash_empty)
                    else stringResource(R.string.trash_info, NoteRepository.TRASH_DAYS),
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(trashed, key = { it.id }) { note ->
                TrashedNote(
                    note = note,
                    onRestore = { repository.scope.launch { repository.restore(note) } },
                    onDelete = { confirm = { repository.deleteForever(note.id) } },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }

    confirm?.let { action ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(R.string.delete_forever_title)) },
            text = { Text(stringResource(R.string.delete_forever_body)) },
            confirmButton = {
                TextButton(onClick = { confirm = null; repository.scope.launch { action() } }) {
                    Text(stringResource(R.string.delete_forever_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun TrashedNote(note: Note, onRestore: () -> Unit, onDelete: () -> Unit, modifier: Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = noteColor(note.color),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column {
            if (note.photos.isNotEmpty()) PhotoCover(note.photoNames)
            Column(Modifier.padding(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 6.dp)) {
                Text(
                    if (note.isDiary) diaryDate(note.diaryDay) else note.headline,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val excerpt = if (note.isDiary) note.plainBody else note.excerpt
                if (excerpt.isNotEmpty()) {
                    Text(
                        excerpt,
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val daysLeft = (NoteRepository.TRASH_DAYS - (System.currentTimeMillis() - note.deletedAt) / 86_400_000L)
                    .toInt().coerceAtLeast(1)
                Text(
                    pluralStringResource(R.plurals.days_left, daysLeft, daysLeft),
                    modifier = Modifier.padding(top = 10.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = SECONDARY_ALPHA),
                )
                Row(Modifier.padding(top = 2.dp)) {
                    NoteAction(R.string.restore, onRestore)
                    NoteAction(R.string.delete_forever, onDelete)
                }
            }
        }
    }
}

/** Usa a cor do texto da nota: o verde do app some sobre alguns fundos. */
@Composable
private fun NoteAction(label: Int, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(end = 20.dp),
        colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) { Text(stringResource(label)) }
}

/** Tela secundária com título e botão de voltar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleScreen(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = { actions() },
            )
        },
        snackbarHost = snackbarHost,
        content = content,
    )
}
