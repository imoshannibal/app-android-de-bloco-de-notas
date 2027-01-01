package com.blocodenotas.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.blocodenotas.NotesApp
import com.blocodenotas.data.Note
import com.blocodenotas.data.CheckItem
import com.blocodenotas.data.NoteRepository
import com.blocodenotas.data.toBody
import com.blocodenotas.data.toggleChecklist
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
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
            stored = (if (id != 0L) repository.get(id) else null)
                ?: Note(diaryDay = savedState.get<Long>(DIARY_DAY) ?: 0L)
            note = stored
        }
    }

    fun setTitle(title: String) = edit { it.copy(title = title) }
    fun setBody(body: String) = edit { it.copy(body = body) }
    fun setColor(color: Int) = edit { it.copy(color = color) }
    fun setItems(items: List<CheckItem>) = edit { it.copy(body = items.toBody()) }
    fun toggleChecklist() = edit { it.toggleChecklist() }
    fun togglePin() = edit { it.copy(pinned = !it.pinned) }

    /** O humor também dá a cor da página; tocar no mesmo de novo o desmarca. */
    fun toggleMood(mood: Mood) = edit {
        if (it.mood == mood.id) it.copy(mood = 0, color = 0) else it.copy(mood = mood.id, color = mood.color)
    }

    /** Espera a nota carregar, se o Android acabou de recriar a tela. */
    suspend fun awaitNote(): Note = snapshotFlow { note }.filterNotNull().first()

    /** @param at momento do aviso, ou 0 para remover. */
    fun setReminder(at: Long, alarm: Boolean) {
        edit { it.copy(reminderAt = at, alarm = alarm) }
        save()
    }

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
        // Se o lembrete tocou com o editor aberto, ele já foi limpo no banco: não o recoloca.
        val reminderAt = if (current.id != 0L && current.reminderAt == stored.reminderAt) {
            repository.get(current.id)?.reminderAt ?: 0L
        } else {
            current.reminderAt
        }
        val saving = current.copy(updatedAt = updatedAt, reminderAt = reminderAt)
        val id = repository.save(saving)
        stored = saving.copy(id = id)
        // O usuário pode ter continuado a digitar durante a gravação.
        note = note?.let {
            it.copy(
                id = id,
                updatedAt = updatedAt,
                reminderAt = if (it.reminderAt == current.reminderAt) reminderAt else it.reminderAt,
            )
        }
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
                    if (stored.id != 0L) repository.deleteForever(stored.id)
                } else {
                    persist()
                }
            }
        }
    }

    companion object {
        const val NOTE_ID = "noteId"
        const val DIARY_DAY = "diaryDay"
        private const val AUTOSAVE_DELAY_MS = 500L

        val Factory = viewModelFactory {
            initializer {
                EditorViewModel((this[APPLICATION_KEY] as NotesApp).repository, createSavedStateHandle())
            }
        }
    }
}
