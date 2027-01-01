package com.blocodenotas.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.text.Normalizer

@Entity(tableName = "notes")
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val body: String = "",
    /** Índice em NoteColors; 0 = sem cor. */
    val color: Int = 0,
    val pinned: Boolean = false,
    val updatedAt: Long = 0,
    /** Quando true, [body] segue o formato de [parseChecklist]. */
    @ColumnInfo(defaultValue = "0") val checklist: Boolean = false,
    /** Momento do lembrete; 0 = sem lembrete. */
    @ColumnInfo(defaultValue = "0") val reminderAt: Long = 0,
    /** Momento em que foi para a lixeira; 0 = não está nela. */
    @ColumnInfo(defaultValue = "0") val deletedAt: Long = 0,
    /** Dia da página do diário, em dias desde 1970; 0 = nota comum. */
    @ColumnInfo(defaultValue = "0") val diaryDay: Long = 0,
    /** Humor do dia (Mood.id); 0 = não informado. */
    @ColumnInfo(defaultValue = "0") val mood: Int = 0,
    /** O lembrete toca como alarme, em vez de só notificar. */
    @ColumnInfo(defaultValue = "0") val alarm: Boolean = false,
    /** Repetição do lembrete (Repeat.id). */
    @ColumnInfo(defaultValue = "0") val repeatMode: Int = 0,
    /** Dia do mês escolhido para a repetição mensal; os meses curtos usam o último dia. */
    @ColumnInfo(defaultValue = "0") val repeatDay: Int = 0,
    /** Toque adiado de um lembrete que já tem a próxima vez em [reminderAt]; 0 = nenhum. */
    @ColumnInfo(defaultValue = "0") val snoozeAt: Long = 0,
    /** Nomes dos arquivos em PhotoStore, um por linha. */
    @ColumnInfo(defaultValue = "") val photos: String = "",
    /** Etiquetas, uma por linha; ver [joinLabels]. */
    @ColumnInfo(defaultValue = "") val labels: String = "",
    /** Formatação do corpo; ver [parseSpans]. Vazia nas listas. */
    @ColumnInfo(defaultValue = "") val spans: String = "",
    /** NoteFont.id; 0 = a padrão do app. */
    @ColumnInfo(defaultValue = "0") val font: Int = 0,
    /** Tamanho do texto em porcentagem; 0 = o padrão do app. */
    @ColumnInfo(defaultValue = "0") val textSize: Int = 0,
    /** Índice em TextAlignments. */
    @ColumnInfo(defaultValue = "0") val align: Int = 0,
) {
    /** Corpo como texto para leitura, com as caixinhas desenhadas. */
    val plainBody: String
        get() = if (!checklist) body.trim() else parseChecklist(body)
            .filter { it.text.isNotBlank() }
            .joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.text.trim() }

    val photoNames: List<String> get() = photos.split('\n').filter { it.isNotEmpty() }

    val labelNames: List<String> get() = labels.split('\n').filter { it.isNotEmpty() }

    val isBlank: Boolean get() = title.isBlank() && plainBody.isEmpty() && mood == 0 && photos.isEmpty()

    val isDiary: Boolean get() = diaryDay != 0L

    /** Texto de destaque: sem título, a própria nota ocupa o lugar dele. */
    val headline: String get() = title.ifBlank { plainBody }.trim().ifEmpty {
        when (photoNames.size) {
            0 -> ""
            1 -> "Foto"
            else -> "Fotos"
        }
    }

    /** Texto abaixo do destaque; vazio quando não há mais nada a mostrar. */
    val excerpt: String get() = if (title.isBlank()) "" else plainBody
}

private val diacritics = Regex("\\p{Mn}+")

/** Minúsculas e sem acentos, para que "cafe" encontre "Café". */
private fun String.normalized(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(diacritics, "").lowercase()

/**
 * Mantém as notas que contêm todas as palavras da pesquisa.
 * @param extra texto que também conta, além do título, do corpo e das etiquetas.
 */
fun List<Note>.search(query: String, extra: (Note) -> String = { "" }): List<Note> {
    val words = query.normalized().split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return this
    return filter { note ->
        val text = "${note.title}\n${note.plainBody}\n${note.labels}\n${extra(note)}".normalized()
        words.all { it in text }
    }
}
