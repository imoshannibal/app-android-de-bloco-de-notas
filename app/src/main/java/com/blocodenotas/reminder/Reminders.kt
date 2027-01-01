package com.blocodenotas.reminder

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import com.blocodenotas.data.Note
import com.blocodenotas.data.NoteRepository
import com.blocodenotas.lock.AppLock
import com.blocodenotas.widget.openNote
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Mantém um único alarme, para o próximo lembrete. Quando ele toca, o celular
 * liga ou as notas mudam, [sync] entrega o que venceu e agenda o seguinte.
 */
class Reminders(
    private val context: Context,
    private val repository: NoteRepository,
    private val lock: AppLock,
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val running = Mutex()

    /** Sem a permissão de alarme exato, o Android pode atrasar o aviso. */
    fun canBeExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    fun canNotify(): Boolean = notifications.areNotificationsEnabled()

    /** Sem esta permissão o alarme toca, mas não abre a tela com o celular bloqueado. */
    fun canShowFullScreen(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || notifications.canUseFullScreenIntent()

    /** Sem notificação visível não haveria como parar o som. */
    private fun canRing(): Boolean {
        notifications.createNotificationChannel(AlarmService.alarmChannel(context))
        val channel = notifications.getNotificationChannel(AlarmService.ALARM_CHANNEL)
        return canNotify() && canBeExact() && channel?.importance != NotificationManager.IMPORTANCE_NONE
    }

    suspend fun sync() = running.withLock {
        val now = System.currentTimeMillis()
        repository.withReminder().forEach { note ->
            val at = listOf(note.reminderAt, note.snoozeAt).filter { it in 1..now }.maxOrNull() ?: return@forEach
            // Com muito atraso (celular desligado, por exemplo), só avisa.
            val late = now - at > MAX_RING_DELAY_MS
            if (!note.alarm || late || !canRing() || !ring(note)) notify(note)
            repository.advanceReminder(note, now)
        }
        schedule(repository.withReminder().minByOrNull { it.nextAlert() })
    }

    private fun Note.nextAlert() = listOf(reminderAt, snoozeAt).filter { it != 0L }.min()

    @SuppressLint("MissingPermission") // canBeExact() verifica.
    private fun schedule(next: Note?) {
        val at = next?.nextAlert()
        val alarm = PendingIntent.getBroadcast(
            context, 0, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        when {
            at == null -> alarms.cancel(alarm)
            // O despertador do sistema: toca no horário mesmo em economia de bateria.
            next.alarm && canBeExact() ->
                alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at, openNote(context, next.id)), alarm)
            canBeExact() -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
        }
    }

    private fun ring(note: Note): Boolean = try {
        val title = if (lock.enabled.value) context.getString(R.string.reminder) else note.headline
        AlarmService.ring(context, note.id, title)
        true
    } catch (_: IllegalStateException) {
        // O Android recusou iniciar o serviço com o app em segundo plano.
        false
    }

    fun notify(note: Note) {
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminders), NotificationManager.IMPORTANCE_HIGH),
        )
        val builder = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.widget_accent))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(openNote(context, note.id))
            .setAutoCancel(true)
        if (lock.enabled.value) {
            builder.setContentTitle(context.getString(R.string.reminder))
                .setContentText(context.getString(R.string.reminder_locked))
        } else {
            builder.setContentTitle(note.headline)
                .setContentText(note.excerpt)
                .setStyle(Notification.BigTextStyle().bigText(note.excerpt))
        }
        notifications.notify(note.id.toInt(), builder.build())
    }

    private companion object {
        const val CHANNEL = "reminders"
        const val MAX_RING_DELAY_MS = 10 * 60_000L
    }
}

/** Alarme, celular ligado, relógio alterado ou permissão concedida: tudo pede a mesma sincronização. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as NotesApp
        val pending: PendingResult? = goAsync()
        app.repository.scope.launch {
            try {
                app.reminders.sync()
            } finally {
                pending?.finish()
            }
        }
    }
}
