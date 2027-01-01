package com.blocodenotas.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import com.blocodenotas.data.Note
import com.blocodenotas.export.DocFormat
import com.blocodenotas.export.toSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Pergunta o formato, depois o lugar, e grava o documento.
 * @param notes lido só na hora de gravar, com o conteúdo mais recente.
 */
@Composable
fun SaveAsDialog(open: Boolean, fileName: String, notes: suspend () -> List<Note>, onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as NotesApp
    // Sobrevive se o Android encerrar o app enquanto a pessoa escolhe a pasta.
    var format by rememberSaveable { mutableStateOf(DocFormat.PDF) }
    val picker = rememberLauncherForActivityResult(StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            app.repository.scope.launch {
                Toast.makeText(app, app.saveDocument(uri, format, notes()), Toast.LENGTH_LONG).show()
            }
        }
    }
    if (!open) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_as)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                DocFormat.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                format = option
                                onDismiss()
                                app.lock.expectReturn()
                                picker.launch(
                                    Intent(Intent.ACTION_CREATE_DOCUMENT)
                                        .addCategory(Intent.CATEGORY_OPENABLE)
                                        .setType(option.mime)
                                        .putExtra(Intent.EXTRA_TITLE, "${safeFileName(fileName)}.${option.extension}"),
                                )
                            }
                            .heightIn(min = 52.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(option.label),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(".${option.extension}", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Tira o que os sistemas de arquivos não aceitam. */
fun safeFileName(name: String): String =
    name.lineSequence().first().replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").trim().trim('.').take(60).trim()
        .ifEmpty { "nota" }

/** Grava o documento em [uri] e devolve a mensagem para a pessoa. */
suspend fun NotesApp.saveDocument(uri: Uri, format: DocFormat, notes: List<Note>): String {
    val sections = notes.filterNot { it.isBlank }.map { it.toSection(this) }
    val saved = withContext(Dispatchers.IO) {
        fileOperation {
            contentResolver.openOutputStream(uri, "wt")?.use { format.write(this@saveDocument, sections, it) } ?: throw IOException()
        }
    }
    return getString(if (saved != null) R.string.document_saved else R.string.export_failed)
}
