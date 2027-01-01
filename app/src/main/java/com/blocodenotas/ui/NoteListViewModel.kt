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
import com.blocodenotas.data.allLabels
import com.blocodenotas.data.search
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NoteListViewModel(val repository: NoteRepository) : ViewModel() {
    var query by mutableStateOf("")

    /** Etiqueta que filtra a lista; null = todas as notas. */
    var label by mutableStateOf<String?>(null)

    val labels: StateFlow<List<String>> = repository.notes.map { it.allLabels() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** null enquanto o banco ainda não respondeu. */
    val notes: StateFlow<List<Note>?> =
        combine(repository.notes, snapshotFlow { query }, snapshotFlow { label }) { notes, query, label ->
            // A etiqueta escolhida pode ter sumido com a última nota que a usava.
            notes.filter { label == null || label !in notes.allLabels() || label in it.labelNames }.search(query)
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun togglePin(note: Note) {
        repository.scope.launch { repository.setPinned(note.id, !note.pinned) }
    }

    fun setLabels(note: Note, labels: String) {
        repository.scope.launch { repository.setLabels(note.id, labels) }
    }

    fun renameLabel(from: String, to: String?) {
        if (label == from) label = to
        repository.scope.launch { repository.renameLabel(from, to) }
    }

    fun delete(note: Note) {
        repository.scope.launch { repository.delete(note) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { NoteListViewModel((this[APPLICATION_KEY] as NotesApp).repository) }
        }
    }
}
