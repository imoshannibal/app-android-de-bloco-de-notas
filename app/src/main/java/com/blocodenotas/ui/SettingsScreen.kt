package com.blocodenotas.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import com.blocodenotas.data.Backup
import com.blocodenotas.data.InvalidBackupException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as NotesApp
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val lockEnabled by app.lock.enabled.collectAsStateWithLifecycle()

    // O trabalho roda no escopo do processo, para terminar mesmo se a pessoa sair da tela.
    fun runAndReport(work: suspend () -> String) {
        app.repository.scope.launch {
            val message = work()
            scope.launch { snackbar.showSnackbar(message) }
        }
    }

    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) runAndReport { app.exportTo(uri) }
    }
    val import = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) runAndReport { app.importFrom(uri) }
    }

    var savingAs by rememberSaveable { mutableStateOf(false) }
    var savingDiary by rememberSaveable { mutableStateOf(false) }
    fun saveAs(diary: Boolean) {
        scope.launch {
            val empty = (if (diary) app.repository.diary else app.repository.notes).first().isEmpty()
            if (empty) {
                snackbar.showSnackbar(context.getString(R.string.nothing_to_save))
            } else {
                savingDiary = diary
                savingAs = true
            }
        }
    }
    SaveAsDialog(
        open = savingAs,
        fileName = stringResource(if (savingDiary) R.string.diary else R.string.my_notes),
        notes = {
            if (savingDiary) app.repository.diary.first().asReversed() else app.repository.notes.first()
        },
        onDismiss = { savingAs = false },
    )

    SimpleScreen(
        title = stringResource(R.string.settings),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 16.dp)) {
            Section(stringResource(R.string.backup))
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column {
                    Setting(
                        stringResource(R.string.export_notes),
                        stringResource(R.string.export_info),
                        Modifier.clickable {
                            app.lock.expectReturn()
                            export.launch("bloco-de-notas-${LocalDate.now()}.json")
                        },
                    )
                    Setting(
                        stringResource(R.string.import_notes),
                        stringResource(R.string.import_info),
                        Modifier.clickable {
                            app.lock.expectReturn()
                            // Muitos gerenciadores de arquivos não reconhecem o tipo JSON.
                            import.launch(arrayOf("*/*"))
                        },
                    )
                }
            }
            Section(stringResource(R.string.documents))
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column {
                    Setting(
                        stringResource(R.string.save_notes_as),
                        stringResource(R.string.save_notes_info),
                        Modifier.clickable { saveAs(diary = false) },
                    )
                    Setting(
                        stringResource(R.string.save_diary_as),
                        stringResource(R.string.save_diary_info),
                        Modifier.clickable { saveAs(diary = true) },
                    )
                }
            }
            Section(stringResource(R.string.security))
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                Setting(
                    stringResource(R.string.lock_app),
                    stringResource(R.string.lock_info),
                    Modifier.toggleable(lockEnabled, role = Role.Switch) { enable ->
                        if (enable && !app.lock.available) {
                            scope.launch { snackbar.showSnackbar(context.getString(R.string.lock_unavailable)) }
                        } else {
                            app.lock.setEnabled(enable)
                        }
                    },
                ) { Switch(checked = lockEnabled, onCheckedChange = null) }
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Setting(title: String, info: String, modifier: Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                info,
                modifier = Modifier.padding(top = 3.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        trailing()
    }
}

/** Grava o backup em [uri] e devolve a mensagem para a pessoa. */
suspend fun NotesApp.exportTo(uri: Uri): String {
    val notes = repository.everything().filterNot { it.isBlank }
    val saved = withContext(Dispatchers.IO) {
        fileOperation {
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(Backup.write(notes).toByteArray()) }
                ?: throw IOException()
        }
    }
    return if (saved != null) resources.getQuantityString(R.plurals.exported, notes.size, notes.size)
    else getString(R.string.export_failed)
}

/** Lê o backup de [uri] e devolve a mensagem para a pessoa. */
suspend fun NotesApp.importFrom(uri: Uri): String {
    val notes = try {
        withContext(Dispatchers.IO) {
            fileOperation {
                val json = contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                    ?: throw IOException()
                Backup.read(json)
            }
        } ?: return getString(R.string.import_failed)
    } catch (_: InvalidBackupException) {
        return getString(R.string.import_invalid)
    }
    val result = repository.import(notes)
    val added = resources.getQuantityString(R.plurals.imported, result.added, result.added)
    return if (result.skipped == 0) added
    else added + " " + resources.getQuantityString(R.plurals.import_skipped, result.skipped, result.skipped)
}

/** null quando o provedor do arquivo (Drive, cartão, etc.) falha. */
internal inline fun <T : Any> fileOperation(block: () -> T): T? = try {
    block()
} catch (_: IOException) {
    null
} catch (_: SecurityException) {
    null
}
