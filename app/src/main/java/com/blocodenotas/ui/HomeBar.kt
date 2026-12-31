package com.blocodenotas.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blocodenotas.R
import com.blocodenotas.data.NoteRepository
import kotlinx.coroutines.launch

/** Alterna entre as notas e o diário. */
@Composable
fun HomeBar(diary: Boolean, onNotes: () -> Unit, onDiary: () -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
        NavigationBarItem(
            selected = !diary,
            onClick = { if (diary) onNotes() },
            icon = { Icon(painterResource(R.drawable.ic_notification), contentDescription = null) },
            label = { Text(stringResource(R.string.notes)) },
        )
        NavigationBarItem(
            selected = diary,
            onClick = { if (!diary) onDiary() },
            icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
            label = { Text(stringResource(R.string.diary)) },
        )
    }
}

@Composable
fun HomeMenu(onTrash: () -> Unit, onSettings: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.MoreVert, stringResource(R.string.more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.trash)) },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                onClick = { open = false; onTrash() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.settings)) },
                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                onClick = { open = false; onSettings() },
            )
        }
    }
}

/** Avisa que algo foi para a lixeira e oferece desfazer. */
@Composable
fun DeletedSnackbar(repository: NoteRepository, snackbar: SnackbarHostState) {
    val lastDeleted by repository.lastDeleted.collectAsStateWithLifecycle()
    val undo = stringResource(R.string.undo)
    val noteDeleted = stringResource(R.string.note_deleted)
    val pageDeleted = stringResource(R.string.page_deleted)
    LaunchedEffect(lastDeleted) {
        val note = lastDeleted ?: return@LaunchedEffect
        val message = if (note.isDiary) pageDeleted else noteDeleted
        val result = snackbar.showSnackbar(message, undo, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) repository.scope.launch { repository.restore(note) }
        else repository.dismissDeleted(note)
    }
}
