package com.blocodenotas.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.blocodenotas.NotesApp
import com.blocodenotas.data.Note
import com.blocodenotas.data.NoteRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Edita uma nota (id 0 = nova) e a salva sozinho, sem botão "Salvar". */
class EditorViewModel(
    private val repository: NoteRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    /** null enquanto a nota está sendo carregada. */
    var note by mutableStateOf<Note?>(null)
        private set

    private var stored = Note()
    private var deleted = false
    private var autosave: Job? = null

    /** Serializa as gravações, para que uma nota nova nunca seja inserida duas vezes. */
    private val writes = Mutex()

    init {
        viewModelScope.launch {
            val id = savedState.get<Long>(NOTE_ID) ?: 0L
            stored = (if (id != 0L) repository.get(id) else null) ?: Note()
            note = stored
        }
    }

    fun setTitle(title: String) = edit { it.copy(title = title) }
    fun setBody(body: String) = edit { it.copy(body = body) }
    fun setColor(color: Int) = edit { it.copy(color = color) }
    fun togglePin() = edit { it.copy(pinned = !it.pinned) }

    private fun edit(change: (Note) -> Note) {
        note = change(note ?: return)
        autosave?.cancel()
        autosave = viewModelScope.launch {
            delay(AUTOSAVE_DELAY_MS)
            save()
        }
    }

    fun save() {
        repository.scope.launch { writes.withLock { persist() } }
    }

    private suspend fun persist() {
        val current = note ?: return
        if (deleted || current == stored || (current.id == 0L && current.isBlank)) return
        val textChanged = current.title != stored.title || current.body != stored.body
        val updatedAt = if (textChanged) System.currentTimeMillis() else current.updatedAt
        val saving = current.copy(updatedAt = updatedAt)
        val id = repository.save(saving)
        stored = saving.copy(id = id)
        // O usuário pode ter continuado a digitar durante a gravação.
        note = note?.copy(id = id, updatedAt = updatedAt)
        savedState[NOTE_ID] = id
    }

    fun delete() {
        repository.scope.launch {
            writes.withLock {
                persist()
                deleted = true
                if (stored.id != 0L) repository.delete(stored)
            }
        }
    }

    /** A tela foi fechada: grava o que falta ou descarta a nota que ficou vazia. */
    override fun onCleared() {
        repository.scope.launch {
            writes.withLock {
                if (deleted) return@withLock
                if (note?.isBlank == true) {
                    if (stored.id != 0L) repository.discard(stored.id)
                } else {
                    persist()
                }
            }
        }
    }

    companion object {
        const val NOTE_ID = "noteId"
        private const val AUTOSAVE_DELAY_MS = 500L

        val Factory = viewModelFactory {
            initializer {
                EditorViewModel((this[APPLICATION_KEY] as NotesApp).repository, createSavedStateHandle())
            }
        }
    }
}
