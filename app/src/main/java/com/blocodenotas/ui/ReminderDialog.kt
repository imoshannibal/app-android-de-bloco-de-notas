package com.blocodenotas.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private enum class Step { OPTIONS, DATE, TIME }

private fun LocalDateTime.toMillis() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** O calendário do Material trabalha com a meia-noite em UTC. */
private fun LocalDate.toPickerMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/** @param onSet recebe o momento escolhido, ou 0 para remover o lembrete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderDialog(current: Long, onSet: (Long) -> Unit, onDismiss: () -> Unit) {
    var step by rememberSaveable { mutableStateOf(Step.OPTIONS) }
    val start = remember {
        if (current > System.currentTimeMillis()) {
            Instant.ofEpochMilli(current).atZone(ZoneId.systemDefault()).toLocalDateTime()
        } else {
            LocalDateTime.now().plusHours(1).withMinute(0)
        }
    }
    val date = rememberDatePickerState(
        initialSelectedDateMillis = start.toLocalDate().toPickerMillis(),
        selectableDates = remember {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= LocalDate.now().toPickerMillis()
                override fun isSelectableYear(year: Int) = year >= LocalDate.now().year
            }
        },
    )
    val time = rememberTimePickerState(start.hour, start.minute, is24Hour = true)

    when (step) {
        Step.OPTIONS -> ReminderOptions(
            current = current,
            onSet = onSet,
            onChoose = { step = Step.DATE },
            onDismiss = onDismiss,
        )

        Step.DATE -> DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = { step = Step.TIME }, enabled = date.selectedDateMillis != null) {
                    Text(stringResource(R.string.next))
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(date, modifier = Modifier.verticalScroll(rememberScrollState())) }

        Step.TIME -> {
            val day = Instant.ofEpochMilli(date.selectedDateMillis ?: 0).atZone(ZoneOffset.UTC).toLocalDate()
            val chosen = day.atTime(time.hour, time.minute).toMillis()
            val past = chosen <= System.currentTimeMillis()
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(dayLabel(chosen)) },
                text = {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        TimePicker(time)
                        if (past) Text(stringResource(R.string.reminder_past), color = MaterialTheme.colorScheme.error)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onSet(chosen) }, enabled = !past) { Text(stringResource(R.string.set)) }
                },
                dismissButton = {
                    TextButton(onClick = { step = Step.DATE }) { Text(stringResource(R.string.back)) }
                },
            )
        }
    }
}

@Composable
private fun ReminderOptions(current: Long, onSet: (Long) -> Unit, onChoose: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val reminders = (context.applicationContext as NotesApp).reminders
    var canNotify by remember { mutableStateOf(reminders.canNotify()) }
    var exact by remember { mutableStateOf(reminders.canBeExact()) }
    fun refresh() {
        canNotify = reminders.canNotify()
        exact = reminders.canBeExact()
    }
    // Ao voltar das configurações do Android, as permissões podem ter mudado.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }
    val permission = rememberLauncherForActivityResult(RequestPermission()) { refresh() }
    LaunchedEffect(Unit) {
        if (!canNotify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val today = LocalDate.now()
    val tonight = today.atTime(LocalTime.of(20, 0)).toMillis()
    val tomorrow = today.plusDays(1).atTime(LocalTime.of(9, 0)).toMillis()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reminder)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (!canNotify) {
                    Warning(R.string.notifications_off, R.string.allow_notifications) {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    }
                }
                if (tonight > System.currentTimeMillis()) {
                    Option(stringResource(R.string.tonight), "20:00") { onSet(tonight) }
                }
                Option(stringResource(R.string.tomorrow_morning), "09:00") { onSet(tomorrow) }
                Option(stringResource(R.string.choose_date_time), "") { onChoose() }
                if (!exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Warning(R.string.reminder_inexact, R.string.allow_exact) {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.fromParts("package", context.packageName, null),
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        dismissButton = {
            if (current != 0L) TextButton(onClick = { onSet(0L) }) { Text(stringResource(R.string.remove)) }
        },
    )
}

@Composable
private fun Option(label: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(detail, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Warning(@StringRes text: Int, @StringRes action: Int, onClick: () -> Unit) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onClick) { Text(stringResource(action)) }
    }
}
