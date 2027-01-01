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
import com.blocodenotas.MainActivity
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import com.blocodenotas.data.Note
import com.blocodenotas.data.NoteRepository
import com.blocodenotas.lock.AppLock
import com.blocodenotas.widget.openNote
import java.time.LocalDate
import kotlinx.coroutines.flow.first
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
    private val diary: DiaryReminder,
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
        if (diary.nextAt in 1..now) {
            val late = now - diary.nextAt > MAX_DIARY_DELAY_MS
            // Quem já escreveu hoje não precisa do aviso.
            val written = repository.diary.first().any { it.diaryDay == LocalDate.now().toEpochDay() && !it.isBlank }
            if (!late && !written) notifyDiary()
            diary.plan()
        }
        schedule(repository.withReminder().minByOrNull { it.nextAlert() })
    }

    private fun Note.nextAlert() = listOf(reminderAt, snoozeAt).filter { it != 0L }.min()

    @SuppressLint("MissingPermission") // canBeExact() verifica.
    private fun schedule(next: Note?) {
        val noteAt = next?.nextAlert()
        val at = listOfNotNull(noteAt, diary.nextAt.takeIf { it != 0L }).minOrNull()
        val alarm = PendingIntent.getBroadcast(
            context, 0, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        when {
            at == null -> alarms.cancel(alarm)
            // O despertador do sistema: toca no horário mesmo em economia de bateria.
            next != null && at == noteAt && next.alarm && canBeExact() ->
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

    private fun notifyDiary() {
        notifications.createNotificationChannel(
            NotificationChannel(DIARY_CHANNEL, context.getString(R.string.diary), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context, 0, MainActivity.intent(context).setData(MainActivity.todayUri), PendingIntent.FLAG_IMMUTABLE,
        )
        notifications.notify(
            DIARY_NOTIFICATION,
            Notification.Builder(context, DIARY_CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(context.getColor(R.color.widget_accent))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentTitle(context.getString(R.string.diary_reminder_title))
                .setContentText(context.getString(R.string.diary_reminder_body))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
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
        const val DIARY_CHANNEL = "diary"
        const val DIARY_NOTIFICATION = Int.MAX_VALUE - 2
        const val MAX_DIARY_DELAY_MS = 2 * 3_600_000L
        const val MAX_RING_DELAY_MS = 10 * 60_000L
    }
}

/** Alarme, celular ligado, relógio alterado ou permissão concedida: tudo pede a mesma sincronização. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as NotesApp
        val pending: PendingResult? = goAsync()
        // O horário do diário é o do relógio de parede: acompanha o fuso.
        // Um aviso que já venceu fica para o sync() entregar.
        val clockChanged = intent.action == Intent.ACTION_TIMEZONE_CHANGED || intent.action == Intent.ACTION_TIME_CHANGED
        if (clockChanged && app.diaryReminder.nextAt > System.currentTimeMillis()) {
            app.diaryReminder.plan()
        }
        app.repository.scope.launch {
            try {
                app.reminders.sync()
            } finally {
                pending?.finish()
            }
        }
    }
}
