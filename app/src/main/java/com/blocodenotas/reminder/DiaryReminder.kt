package com.blocodenotas.reminder

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalTime
import java.time.ZonedDateTime

/** Aviso diário para escrever no diário. */
class DiaryReminder(context: Context) {
    /** @property minute minuto do dia em que avisa. */
    data class State(val enabled: Boolean, val minute: Int) {
        val time: LocalTime get() = LocalTime.of(minute / 60, minute % 60)
    }

    private val prefs = context.getSharedPreferences("diary_reminder", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(State(prefs.getBoolean("enabled", false), prefs.getInt("minute", 21 * 60)))
    val state: StateFlow<State> = _state.asStateFlow()

    /** Próximo aviso; 0 quando está desligado. */
    var nextAt: Long = prefs.getLong("nextAt", 0)
        private set

    fun set(state: State) {
        prefs.edit().putBoolean("enabled", state.enabled).putInt("minute", state.minute).apply()
        _state.value = state
        plan()
    }

    /** Calcula o próximo horário a partir de agora, no fuso atual. */
    fun plan(now: ZonedDateTime = ZonedDateTime.now()) {
        val today = now.with(state.value.time)
        nextAt = when {
            !state.value.enabled -> 0
            today > now -> today.toInstant().toEpochMilli()
            else -> now.plusDays(1).with(state.value.time).toInstant().toEpochMilli()
        }
        prefs.edit().putLong("nextAt", nextAt).apply()
    }
}
