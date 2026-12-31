package com.blocodenotas.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.blocodenotas.NotesApp
import com.blocodenotas.data.Note
import com.blocodenotas.data.NoteRepository
import com.blocodenotas.data.search
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NoteListViewModel(private val repository: NoteRepository) : ViewModel() {
    var query by mutableStateOf("")

    /** null enquanto o banco ainda não respondeu. */
    val notes: StateFlow<List<Note>?> =
        combine(repository.notes, snapshotFlow { query }) { notes, query -> notes.search(query) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val lastDeleted = repository.lastDeleted

    fun togglePin(note: Note) {
        repository.scope.launch { repository.save(note.copy(pinned = !note.pinned)) }
    }

    fun delete(note: Note) {
        repository.scope.launch { repository.delete(note) }
    }

    fun undoDelete(note: Note) {
        repository.scope.launch { repository.restore(note) }
    }

    fun dismissDeleted(note: Note) = repository.dismissDeleted(note)

    companion object {
        val Factory = viewModelFactory {
            initializer { NoteListViewModel((this[APPLICATION_KEY] as NotesApp).repository) }
        }
    }
}
