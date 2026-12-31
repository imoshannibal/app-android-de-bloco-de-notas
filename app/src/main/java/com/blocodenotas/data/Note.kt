package com.blocodenotas.data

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
) {
    val isBlank: Boolean get() = title.isBlank() && body.isBlank()
}

private val diacritics = Regex("\\p{Mn}+")

/** Minúsculas e sem acentos, para que "cafe" encontre "Café". */
private fun String.normalized(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(diacritics, "").lowercase()

/** Mantém as notas que contêm todas as palavras da pesquisa. */
fun List<Note>.search(query: String): List<Note> {
    val words = query.normalized().split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return this
    return filter { note ->
        val text = "${note.title}\n${note.body}".normalized()
        words.all { it in text }
    }
}
