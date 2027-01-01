package com.blocodenotas.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class Ringing(val noteId: Long, val title: String)

/** Toca o alarme de uma nota até a pessoa parar, adiar ou o tempo acabar. */
class AlarmService : Service() {
    private val app get() = application as NotesApp
    private val handler = Handler(Looper.getMainLooper())
    private val giveUp = Runnable { finish(missed = true) }
    private val vibrator by lazy { getSystemService(Vibrator::class.java) }
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "blocodenotas:alarme")
    }
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .build()
    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING -> ring(Ringing(intent.getLongExtra(EXTRA_ID, 0), intent.getStringExtra(EXTRA_TITLE).orEmpty()))
            ACTION_SNOOZE -> {
                _ringing.value?.let { current ->
                    app.repository.scope.launch { app.repository.snooze(current.noteId, SNOOZE_MINUTES) }
                }
                finish(missed = false)
            }
            else -> finish(missed = false)
        }
        return START_NOT_STICKY
    }

    private fun ring(next: Ringing) {
        // Dois alarmes juntos: o anterior vira notificação e o novo assume.
        _ringing.value?.let(::notifyMissed)
        silence()
        startForeground(NOTIFICATION_ID, notification(next))
        _ringing.value = next
        wakeLock.acquire(RING_MS + 10_000)
        audio.requestAudioFocus(focus)
        player = createPlayer()
        @Suppress("DEPRECATION") // A versão nova exige Android 13.
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0), attributes)
        handler.postDelayed(giveUp, RING_MS)
    }

    /** O som escolhido pode ter sido apagado do celular; tenta o próximo e, no pior caso, só vibra. */
    private fun createPlayer(): MediaPlayer? = sequenceOf(RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE)
        .mapNotNull { RingtoneManager.getActualDefaultRingtoneUri(this, it) ?: RingtoneManager.getDefaultUri(it) }
        .firstNotNullOfOrNull { uri ->
            val candidate = MediaPlayer()
            runCatching {
                candidate.setAudioAttributes(attributes)
                candidate.setDataSource(this, uri)
                candidate.isLooping = true
                candidate.prepare()
                candidate.start()
                candidate
            }.onFailure { candidate.release() }.getOrNull()
        }

    private fun notification(ringing: Ringing): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(alarmChannel(this))
        val screen = PendingIntent.getActivity(
            this, 0, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
        )
        fun action(label: String, action: String) = Notification.Action.Builder(
            null, label, PendingIntent.getService(this, 0, intent(this, action), PendingIntent.FLAG_IMMUTABLE),
        ).build()
        return Notification.Builder(this, ALARM_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(getColor(R.color.widget_accent))
            .setContentTitle(ringing.title)
            .setContentText(getString(R.string.alarm_ringing))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .addAction(action(getString(R.string.stop), ACTION_STOP))
            .addAction(action(getString(R.string.snooze, SNOOZE_MINUTES), ACTION_SNOOZE))
            .build()
    }

    private fun notifyMissed(ringing: Ringing) {
        app.repository.scope.launch { app.repository.get(ringing.noteId)?.let(app.reminders::notify) }
    }

    private fun finish(missed: Boolean) {
        if (missed) _ringing.value?.let(::notifyMissed)
        silence()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun silence() {
        handler.removeCallbacks(giveUp)
        player?.release()
        player = null
        vibrator.cancel()
        audio.abandonAudioFocusRequest(focus)
        if (wakeLock.isHeld) wakeLock.release()
        _ringing.value = null
    }

    override fun onDestroy() {
        silence()
        super.onDestroy()
    }

    companion object {
        const val SNOOZE_MINUTES = 10
        const val ALARM_CHANNEL = "alarms"
        private const val RING_MS = 5 * 60_000L
        private const val NOTIFICATION_ID = Int.MAX_VALUE
        private const val ACTION_RING = "ring"
        private const val ACTION_STOP = "stop"
        private const val ACTION_SNOOZE = "snooze"
        private const val EXTRA_ID = "id"
        private const val EXTRA_TITLE = "title"

        private val _ringing = MutableStateFlow<Ringing?>(null)

        /** O alarme que está tocando agora. */
        val ringing: StateFlow<Ringing?> = _ringing.asStateFlow()

        private fun intent(context: Context, action: String) =
            Intent(context, AlarmService::class.java).setAction(action)

        fun ring(context: Context, noteId: Long, title: String) {
            context.startForegroundService(
                intent(context, ACTION_RING).putExtra(EXTRA_ID, noteId).putExtra(EXTRA_TITLE, title),
            )
        }

        fun stop(context: Context) {
            context.startService(intent(context, ACTION_STOP))
        }

        fun snooze(context: Context) {
            context.startService(intent(context, ACTION_SNOOZE))
        }

        /** Sem som próprio: quem toca é o serviço. */
        fun alarmChannel(context: Context) =
            NotificationChannel(ALARM_CHANNEL, context.getString(R.string.alarms), NotificationManager.IMPORTANCE_HIGH)
                .apply { setSound(null, null) }
    }
}
