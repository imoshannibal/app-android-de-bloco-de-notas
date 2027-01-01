package com.blocodenotas.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

class ImportResult(val added: Int, val skipped: Int)

/**
 * @param scope escopo do processo: gravações feitas ao sair de uma tela
 * precisam terminar mesmo depois que o ViewModel dela é destruído.
 */
class NoteRepository(private val dao: NoteDao, val scope: CoroutineScope) {
    val notes: Flow<List<Note>> = dao.observeAll()
    val diary: Flow<List<Note>> = dao.observeDiary()
    val trash: Flow<List<Note>> = dao.observeTrash()

    private val _lastDeleted = MutableStateFlow<Note?>(null)

    /** Última nota excluída, enquanto o aviso "Desfazer" está na tela. */
    val lastDeleted: StateFlow<Note?> = _lastDeleted.asStateFlow()

    /** Notas e diário, sem a lixeira. */
    suspend fun everything(): List<Note> = notes.first() + diary.first()

    suspend fun get(id: Long): Note? = dao.get(id)

    /** Grava a nota e devolve seu id definitivo. */
    suspend fun save(note: Note): Long {
        val inserted = dao.upsert(note)
        return if (note.id == 0L) inserted else note.id
    }

    suspend fun setPinned(id: Long, pinned: Boolean) = dao.setPinned(id, pinned)

    suspend fun setLabels(id: Long, labels: String) = dao.setLabels(id, labels)

    /** Troca o nome de uma etiqueta em todas as notas; com [to] null, ela some. */
    suspend fun renameLabel(from: String, to: String?) = dao.withLabels().filter { from in it.labelNames }.forEach { note ->
        dao.setLabels(note.id, joinLabels(note.labelNames - from + listOfNotNull(to)))
    }

    /** Move para a lixeira. */
    suspend fun delete(note: Note) {
        dao.moveToTrash(note.id, System.currentTimeMillis())
        _lastDeleted.value = note
    }

    suspend fun restore(note: Note) {
        // Um lembrete que venceu enquanto a nota estava na lixeira não deve tocar atrasado.
        dao.restore(note.id, note.reminderAfter(System.currentTimeMillis()))
        if (_lastDeleted.value?.id == note.id) _lastDeleted.value = null
    }

    fun dismissDeleted(note: Note) {
        _lastDeleted.compareAndSet(note, null)
    }

    /** Apaga de vez, sem passar pela lixeira. */
    suspend fun deleteForever(id: Long) = dao.delete(id)

    suspend fun emptyTrash() = dao.purgeTrash(Long.MAX_VALUE)

    suspend fun purgeOldTrash() = dao.purgeTrash(System.currentTimeMillis() - TRASH_DAYS * DAY_MS)

    suspend fun withReminder(): List<Note> = dao.withReminder()

    /** Depois de entregue: passa para a próxima repetição ou limpa o lembrete. */
    suspend fun advanceReminder(note: Note, now: Long) = dao.advanceReminder(
        note.id, note.reminderAt, note.snoozeAt,
        newReminder = note.reminderAfter(now),
        newSnooze = if (note.snoozeAt > now) note.snoozeAt else 0,
    )

    /** Fotos em uso, inclusive na lixeira. */
    suspend fun usedPhotos(): Set<String> = dao.allPhotos().flatMapTo(HashSet()) { it.split('\n') }

    suspend fun snooze(id: Long, minutes: Int) = dao.snooze(id, System.currentTimeMillis() + minutes * 60_000L)

    /** Acrescenta as notas do backup, pulando as que já existem com o mesmo conteúdo. */
    suspend fun import(imported: List<Note>): ImportResult {
        fun Note.content() = listOf(title, body, checklist, diaryDay, mood, photos)
        val known = everything().mapTo(HashSet()) { it.content() }
        val new = imported.filter { !it.isBlank && known.add(it.content()) }
        val now = System.currentTimeMillis()
        dao.insertAll(new.map { it.copy(id = 0, deletedAt = 0, reminderAt = it.reminderAfter(now), snoozeAt = 0) })
        return ImportResult(new.size, imported.size - new.size)
    }

    companion object {
        const val TRASH_DAYS = 30
        private const val DAY_MS = 86_400_000L
    }
}
