package com.blocodenotas.lock

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Bloqueio opcional do app com a digital, o rosto ou a senha do próprio celular. */
class AppLock(context: Context) {
    private val prefs = context.getSharedPreferences("lock", Context.MODE_PRIVATE)
    private val keyguard = context.getSystemService(KeyguardManager::class.java)

    private val _enabled = MutableStateFlow(prefs.getBoolean(ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private var unlocked = false
    private var awayUntil = 0L

    /** Sem senha no celular não há o que pedir. */
    val available: Boolean get() = keyguard.isDeviceSecure

    val isLocked: Boolean get() = enabled.value && !unlocked && available

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(ENABLED, enabled).apply()
        unlocked = true
        _enabled.value = enabled
    }

    fun unlock() {
        unlocked = true
    }

    /** Chamado ao abrir o seletor de arquivos, para não pedir a senha logo na volta. */
    fun expectReturn() {
        awayUntil = SystemClock.elapsedRealtime() + RETURN_WINDOW_MS
    }

    fun onLeave() {
        if (SystemClock.elapsedRealtime() > awayUntil) unlocked = false
    }

    fun onEnter() {
        // A pessoa foi escolher o arquivo e demorou demais para voltar.
        if (awayUntil != 0L && SystemClock.elapsedRealtime() > awayUntil) unlocked = false
        awayUntil = 0L
    }

    private companion object {
        const val ENABLED = "enabled"
        const val RETURN_WINDOW_MS = 120_000L
    }
}
