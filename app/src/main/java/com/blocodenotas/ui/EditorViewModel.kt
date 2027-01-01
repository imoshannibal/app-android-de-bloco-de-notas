package com.blocodenotas.ui

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.coerceIn
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.blocodenotas.NotesApp
import com.blocodenotas.data.CheckItem
import com.blocodenotas.data.Note
import com.blocodenotas.data.NoteRepository
import com.blocodenotas.data.Repeat
import com.blocodenotas.data.RichText
import com.blocodenotas.data.TextStyles
import com.blocodenotas.data.encode
import com.blocodenotas.data.parseSpans
import com.blocodenotas.data.toBody
import com.blocodenotas.data.toggleChecklist
import com.blocodenotas.photo.PhotoStore
import java.time.Instant
import java.time.ZoneId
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
    private val photos: PhotoStore,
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

    /** Seleção do corpo e trecho que o teclado ainda está compondo. */
    private var selection by mutableStateOf(TextRange.Zero)
    private var composition by mutableStateOf<TextRange?>(null)

    /** Estilos ligados sem seleção, para o próximo caractere; null = herdar. */
    private var typing by mutableStateOf<Set<String>?>(null)

    private fun rich(note: Note): RichText {
        val range = selection.coerceIn(0, note.body.length)
        return RichText(note.body, parseSpans(note.spans, note.body.length), range.min, range.max)
    }

    /** O que o campo de texto mostra; a nota é a única fonte do texto. */
    val bodyField: TextFieldValue
        get() {
            val body = note?.body.orEmpty()
            return TextFieldValue(body, selection.coerceIn(0, body.length), composition?.takeIf { it.max <= body.length })
        }

    val activeStyles: Set<String> get() = typing ?: note?.let { rich(it).activeStyles }.orEmpty()

    fun setBodyField(field: TextFieldValue) {
        val current = note ?: return
        if (field.text == current.body) {
            if (field.selection != selection) typing = null
            selection = field.selection
            composition = field.composition
            return
        }
        val typed = rich(current).typed(field.text, field.selection.min, field.selection.max, typing)
        val enter = field.text.length == current.body.length + 1 && field.text.getOrNull(field.selection.min - 1) == '\n'
        val result = if (enter) typed.continueList() else typed
        apply(result, "body")
        composition = field.composition.takeIf { result.text == field.text }
        // Apagar não gasta o estilo escolhido para a próxima letra.
        if (field.text.length > current.body.length) typing = null
    }

    private fun apply(text: RichText, key: String?) {
        edit(key) { it.copy(body = text.text, spans = text.spans.encode()) }
        selection = TextRange(text.start, text.end)
        composition = null
    }

    fun toggleStyle(style: String) {
        val current = note ?: return
        val text = rich(current)
        val group = TextStyles.group(style)
        val line = text.selectLine()
        when {
            text.start != text.end -> apply(text.toggle(style), null)
            // Título e os outros tamanhos valem para a linha.
            group == "z" && line.start != line.end -> apply(line.toggle(style).copy(start = text.start, end = text.end), null)
            else -> {
                val active = activeStyles
                typing = if (style in active) active - style else active.filterTo(HashSet()) { TextStyles.group(it) != group } + style
            }
        }
    }

    fun clearStyles(group: String) {
        val text = rich(note ?: return)
        val line = text.selectLine()
        when {
            text.start != text.end -> apply(text.clear(group), null)
            group == "z" && line.start != line.end -> apply(line.clear(group).copy(start = text.start, end = text.end), null)
            else -> typing = activeStyles.filterTo(HashSet()) { TextStyles.group(it) != group }
        }
    }

    fun toggleList(numbered: Boolean) {
        apply(rich(note ?: return).toggleList(numbered), null)
    }

    fun setTextStyle(font: Int? = null, size: Int? = null, align: Int? = null) = edit(null) {
        it.copy(font = font ?: it.font, textSize = size ?: it.textSize, align = align ?: it.align)
    }

    /** Conteúdo que o "desfazer" devolve; o resto da nota fica como está. */
    private val undone = mutableStateListOf<Note>()
    private val redone = mutableStateListOf<Note>()
    private var lastKey: String? = null
    private var lastEditAt = 0L
    val canUndo: Boolean get() = undone.isNotEmpty()
    val canRedo: Boolean get() = redone.isNotEmpty()

    fun undo() = travel(undone, redone)
    fun redo() = travel(redone, undone)

    private fun travel(from: MutableList<Note>, to: MutableList<Note>) {
        val current = note ?: return
        val target = from.removeLastOrNull() ?: return
        to += current
        lastKey = null
        typing = null
        composition = null
        change {
            it.copy(
                title = target.title, body = target.body, spans = target.spans, checklist = target.checklist,
                font = target.font, textSize = target.textSize, align = target.align,
            )
        }
    }

    /** Uma edição que pode ser desfeita. Seguidas e com a mesma [key], contam como uma só. */
    private fun edit(key: String?, block: (Note) -> Note) {
        val before = note ?: return
        val now = System.currentTimeMillis()
        if (key == null || key != lastKey || now - lastEditAt > UNDO_GROUP_MS || undone.isEmpty()) {
            undone += before
            if (undone.size > UNDO_LIMIT) undone.removeAt(0)
        }
        redone.clear()
        lastKey = key
        lastEditAt = now
        change(block)
    }

    fun setTitle(title: String) = edit("title") { it.copy(title = title) }
    fun setColor(color: Int) = change { it.copy(color = color) }
    fun setLabels(labels: String) = change { it.copy(labels = labels) }
    fun setItems(items: List<CheckItem>, typing: Boolean) = edit(if (typing) "items" else null) { it.copy(body = items.toBody()) }
    fun toggleChecklist() = edit(null) { it.toggleChecklist() }
    fun togglePin() = change { it.copy(pinned = !it.pinned) }

    /** O humor também dá a cor da página; tocar no mesmo de novo o desmarca. */
    fun toggleMood(mood: Mood) = change {
        if (it.mood == mood.id) it.copy(mood = 0, color = 0) else it.copy(mood = mood.id, color = mood.color)
    }

    /** Espera a nota carregar, se o Android acabou de recriar a tela. */
    suspend fun awaitNote(): Note = snapshotFlow { note }.filterNotNull().first()

    /** @param at momento do aviso, ou 0 para remover. */
    fun setReminder(at: Long, alarm: Boolean, repeat: Repeat) {
        change {
            // Manter o horário em fevereiro não pode transformar o dia 31 em 28.
            val sameMonthly = at == it.reminderAt && it.repeatMode == Repeat.MONTHLY.id && it.repeatDay != 0
            val day = if (sameMonthly) it.repeatDay
            else Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).dayOfMonth
            it.copy(reminderAt = at, alarm = alarm, repeatMode = repeat.id, repeatDay = day, snoozeAt = 0)
        }
        save()
    }

    /** Fotos ainda sendo copiadas. */
    var addingPhotos by mutableIntStateOf(0)
        private set

    /** Continua mesmo se a pessoa sair da tela antes de a cópia terminar. */
    fun addPhotos(sources: List<Uri>, onFailure: () -> Unit) {
        repository.scope.launch {
            awaitNote()
            addingPhotos += sources.size
            var failed = false
            sources.forEach { source ->
                val name = photos.add(source)
                addingPhotos--
                if (name == null) failed = true
                else note = note?.let { it.copy(photos = (it.photoNames + name).joinToString("\n")) }
            }
            writes.withLock { persist() }
            if (failed) onFailure()
        }
    }

    fun removePhoto(name: String) = change { it.copy(photos = (it.photoNames - name).joinToString("\n")) }

    private fun change(block: (Note) -> Note) {
        note = block(note ?: return)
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
        fun Note.content() = listOf(title, body, spans, photos)
        val textChanged = current.content() != stored.content()
        val updatedAt = if (textChanged) System.currentTimeMillis() else current.updatedAt
        // Se o lembrete tocou com o editor aberto, ele já avançou no banco: não o recoloca.
        val inDatabase = if (current.id != 0L && current.reminderAt == stored.reminderAt) repository.get(current.id) else null
        val reminderAt = (inDatabase ?: current).reminderAt
        val snoozeAt = (inDatabase ?: current).snoozeAt
        val saving = current.copy(updatedAt = updatedAt, reminderAt = reminderAt, snoozeAt = snoozeAt)
        val id = repository.save(saving)
        stored = saving.copy(id = id)
        // O usuário pode ter continuado a digitar durante a gravação.
        note = note?.let {
            it.copy(
                id = id,
                updatedAt = updatedAt,
                reminderAt = if (it.reminderAt == current.reminderAt) reminderAt else it.reminderAt,
                snoozeAt = if (it.reminderAt == current.reminderAt) snoozeAt else it.snoozeAt,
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
        private const val UNDO_GROUP_MS = 1_000L
        private const val UNDO_LIMIT = 100

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as NotesApp
                EditorViewModel(app.repository, app.photos, createSavedStateHandle())
            }
        }
    }
}
