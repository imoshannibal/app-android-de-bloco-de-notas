package com.blocodenotas

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import com.blocodenotas.data.Note

/** Mais do que cabe num compartilhamento; só protege o limite de tamanho de linha do banco. */
private const val MAX_TEXT = 500_000

/** Texto ou fotos recebidos pelo "Compartilhar" de outro app viram uma nota; devolve o id, ou null se não veio nada. */
suspend fun NotesApp.saveShared(intent: Intent): Long? {
    val streams = when (intent.action) {
        Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE ->
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> return null
    }
    // Um "file:" poderia apontar para os arquivos internos do próprio app.
    val names = streams.filter { it.scheme == ContentResolver.SCHEME_CONTENT }.mapNotNull { photos.add(it) }
    val note = Note(
        title = intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString().orEmpty()
            .replace(Regex("\\s+"), " ").trim().take(200),
        body = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty().replace("\r\n", "\n").trim().take(MAX_TEXT),
        photos = names.joinToString("\n"),
        updatedAt = System.currentTimeMillis(),
    )
    return if (note.isBlank) null else repository.save(note)
}
