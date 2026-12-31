package com.blocodenotas.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * @param scope escopo do processo: gravações feitas ao sair de uma tela
 * precisam terminar mesmo depois que o ViewModel dela é destruído.
 */
class NoteRepository(private val dao: NoteDao, val scope: CoroutineScope) {
    val notes: Flow<List<Note>> = dao.observeAll()

    private val _lastDeleted = MutableStateFlow<Note?>(null)

    /** Última nota excluída, enquanto ainda dá para desfazer. */
    val lastDeleted: StateFlow<Note?> = _lastDeleted.asStateFlow()

    suspend fun get(id: Long): Note? = dao.get(id)

    /** Grava a nota e devolve seu id definitivo. */
    suspend fun save(note: Note): Long {
        val inserted = dao.upsert(note)
        return if (note.id == 0L) inserted else note.id
    }

    suspend fun delete(note: Note) {
        dao.delete(note.id)
        _lastDeleted.value = note
    }

    suspend fun discard(id: Long) = dao.delete(id)

    suspend fun restore(note: Note) {
        dao.upsert(note)
        dismissDeleted(note)
    }

    fun dismissDeleted(note: Note) {
        _lastDeleted.compareAndSet(note, null)
    }
}
