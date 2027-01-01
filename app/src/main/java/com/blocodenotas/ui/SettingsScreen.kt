package com.blocodenotas.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import com.blocodenotas.backup.AutoBackup
import com.blocodenotas.backup.BackupFile
import com.blocodenotas.data.InvalidBackupException
import com.blocodenotas.data.Note
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    val export = rememberLauncherForActivityResult(CreateDocument("application/zip")) { uri ->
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
            Section(stringResource(R.string.notes_text))
            TextSettings(app)
            Section(stringResource(R.string.diary))
            DiaryReminderSettings(app)
            Section(stringResource(R.string.backup))
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column {
                    Setting(
                        stringResource(R.string.export_notes),
                        stringResource(R.string.export_info),
                        Modifier.clickable {
                            app.lock.expectReturn()
                            export.launch("bloco-de-notas-${LocalDate.now()}.zip")
                        },
                    )
                    Setting(
                        stringResource(R.string.import_notes),
                        stringResource(R.string.import_info),
                        Modifier.clickable {
                            app.lock.expectReturn()
                            // Muitos gerenciadores de arquivos não reconhecem o tipo do arquivo.
                            import.launch(arrayOf("*/*"))
                        },
                    )
                }
            }
            Section(stringResource(R.string.auto_backup))
            AutoBackupSettings(app)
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
            Section(stringResource(R.string.about))
            val context = LocalContext.current
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                Setting(
                    stringResource(R.string.privacy_policy),
                    stringResource(R.string.privacy_policy_info),
                    Modifier.clickable {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL)))
                        } catch (_: ActivityNotFoundException) {
                            // Sem navegador, ao menos o endereço aparece.
                            Toast.makeText(context, PRIVACY_URL, Toast.LENGTH_LONG).show()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun TextSettings(app: NotesApp) {
    val state by app.textDefaults.state.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf<String?>(null) }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            Box {
                Setting(stringResource(R.string.default_font), state.font.label, Modifier.clickable { choosing = "font" })
                DropdownMenu(choosing == "font", { choosing = null }) {
                    NoteFont.entries.forEach { font ->
                        DropdownMenuItem(
                            text = { Text(font.label, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = font.family)) },
                            onClick = { choosing = null; app.textDefaults.set(state.copy(font = font)) },
                        )
                    }
                }
            }
            Box {
                Setting(stringResource(R.string.default_size), "${state.size}%", Modifier.clickable { choosing = "size" })
                ChoiceMenu(choosing == "size", TextSizes.map { "$it%" }, { choosing = null }) {
                    app.textDefaults.set(state.copy(size = TextSizes[it]))
                }
            }
            Text(
                stringResource(R.string.text_sample),
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                style = noteStyle(Note(), MaterialTheme.typography.bodyLarge),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiaryReminderSettings(app: NotesApp) {
    val state by app.diaryReminder.state.collectAsStateWithLifecycle()
    var choosingTime by rememberSaveable { mutableStateOf(false) }
    var canNotify by remember { mutableStateOf(app.reminders.canNotify()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canNotify = app.reminders.canNotify() }
    val permission = rememberLauncherForActivityResult(RequestPermission()) { canNotify = it }
    val context = LocalContext.current

    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            Setting(
                stringResource(R.string.diary_reminder),
                stringResource(R.string.diary_reminder_info),
                Modifier.toggleable(state.enabled, role = Role.Switch) { enable ->
                    app.diaryReminder.set(state.copy(enabled = enable))
                    if (enable && !canNotify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            ) { Switch(checked = state.enabled, onCheckedChange = null) }
            if (state.enabled) {
                Setting(
                    stringResource(R.string.time),
                    "%02d:%02d".format(state.minute / 60, state.minute % 60),
                    Modifier.clickable { choosingTime = true },
                )
                if (!canNotify) {
                    Setting(
                        stringResource(R.string.allow_notifications),
                        stringResource(R.string.notifications_off),
                        Modifier.clickable {
                            context.startActivity(
                                Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        },
                    )
                }
            }
        }
    }
    if (choosingTime) {
        val time = rememberTimePickerState(state.minute / 60, state.minute % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { choosingTime = false },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePicker(time)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    choosingTime = false
                    app.diaryReminder.set(state.copy(minute = time.hour * 60 + time.minute))
                }) { Text(stringResource(R.string.set)) }
            },
            dismissButton = { TextButton(onClick = { choosingTime = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun AutoBackupSettings(app: NotesApp) {
    val backup = app.autoBackup
    val state by backup.state.collectAsStateWithLifecycle()
    val folder = state.folder
    var choosingDays by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun work(action: suspend () -> Unit) {
        scope.launch {
            running = true
            // No escopo do processo: a cópia termina mesmo se a pessoa sair da tela.
            app.repository.scope.launch { action() }.join()
            running = false
        }
    }
    val picker = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) work { backup.enable(uri) }
    }
    fun chooseFolder() {
        app.lock.expectReturn()
        picker.launch(null)
    }

    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            Setting(
                stringResource(R.string.auto_backup_switch),
                stringResource(R.string.auto_backup_info, AutoBackup.KEEP),
                Modifier.toggleable(folder != null, role = Role.Switch) { if (it) chooseFolder() else backup.disable() },
            ) { Switch(checked = folder != null, onCheckedChange = null) }
            if (folder != null) {
                val periods = listOf(1 to R.string.repeat_daily, 7 to R.string.repeat_weekly, 30 to R.string.repeat_monthly)
                Box {
                    Setting(
                        stringResource(R.string.auto_backup_period),
                        stringResource(periods.first { it.first == state.days }.second),
                        Modifier.clickable { choosingDays = true },
                    )
                    ChoiceMenu(choosingDays, periods.map { stringResource(it.second) }, { choosingDays = false }) {
                        backup.setDays(periods[it].first)
                    }
                }
                Setting(
                    stringResource(R.string.auto_backup_folder),
                    folderName(folder),
                    Modifier.clickable { chooseFolder() },
                )
                Setting(
                    stringResource(R.string.auto_backup_now),
                    when {
                        running -> stringResource(R.string.auto_backup_running)
                        state.failed -> stringResource(R.string.auto_backup_failed)
                        state.lastAt == 0L -> stringResource(R.string.auto_backup_none)
                        else -> stringResource(R.string.auto_backup_last, momentLabel(state.lastAt))
                    },
                    Modifier.clickable(enabled = !running) { work { backup.run(force = true) } },
                )
            }
        }
    }
}

private const val PRIVACY_URL = "https://imoshannibal.github.io/app-android-de-bloco-de-notas/privacidade.html"

/** "primary:Documents/Notas" vira "Documents/Notas". */
private fun folderName(uri: String): String {
    val id = Uri.parse(uri).lastPathSegment.orEmpty()
    return id.substringAfter(':').ifEmpty { id }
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
            contentResolver.openOutputStream(uri, "wt")?.use { BackupFile.write(notes, photos::file, it) }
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
                contentResolver.openInputStream(uri)?.use { BackupFile.read(it, photos::file) } ?: throw IOException()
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
} catch (_: RuntimeException) { // Permissão retirada, pasta apagada: cada provedor falha de um jeito.
    null
}
