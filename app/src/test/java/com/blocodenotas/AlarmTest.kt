package com.blocodenotas

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.blocodenotas.data.Note
import com.blocodenotas.reminder.AlarmActivity
import com.blocodenotas.reminder.AlarmService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.io.File
import java.time.Duration

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "pt-rBR-w411dp-h891dp-xhdpi")
class AlarmTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app: NotesApp = ApplicationProvider.getApplicationContext()
    private val now = System.currentTimeMillis()
    private val notifications = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
    private var service: ServiceController<AlarmService>? = null

    private fun save(note: Note) = runBlocking { app.repository.save(note) }
    private fun sync() = runBlocking { app.reminders.sync() }
    private fun reminderOf(id: Long) = runBlocking { app.repository.get(id) }!!.reminderAt
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun waitText(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 5_000)

    /** O Robolectric só registra o pedido de iniciar o serviço; aqui ele é executado. */
    private fun runService(intent: Intent) {
        val running = service
        if (running == null) {
            service = Robolectric.buildService(AlarmService::class.java, intent).create().startCommand(0, 1)
        } else {
            running.withIntent(intent).startCommand(0, 2)
        }
        idle()
    }

    private fun ring(title: String): Long {
        val id = save(Note(title = title, body = "corpo", reminderAt = now - 1, alarm = true))
        sync()
        runService(shadowOf(app).nextStartedService)
        return id
    }

    @Before
    fun allow() = ShadowAlarmManager.setCanScheduleExactAlarms(true)

    @After
    fun stop() {
        service?.destroy()
    }

    @Test
    fun usaODespertadorDoSistema() {
        save(Note(title = "Remédio", reminderAt = now + 60_000, alarm = true))
        sync()
        assertEquals(now + 60_000, app.getSystemService(AlarmManager::class.java).nextAlarmClock.triggerTime)
        assertEquals(1, alarms.scheduledAlarms.size)
    }

    @Test
    fun tocaEAdia() {
        val id = ring("Remédio")
        assertEquals("Remédio", AlarmService.ringing.value?.title)
        assertEquals(0L, reminderOf(id))
        val shown = shadowOf(service!!.get()).lastForegroundNotification
        assertNotNull(shown.fullScreenIntent)
        assertEquals(listOf("Parar", "Adiar 10 minutos"), shown.actions.map { it.title })

        shown.actions[1].actionIntent.send()
        runService(shadowOf(app).nextStartedService)
        assertNull(AlarmService.ringing.value)
        rule.waitUntil(5_000) { idle(); reminderOf(id) >= now + 10 * 60_000 }
    }

    @Test
    fun semRespostaParaEDeixaNotificacao() {
        val id = ring("Remédio")
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(5))
        assertNull(AlarmService.ringing.value)
        rule.waitUntil(5_000) { idle(); notifications.getNotification(id.toInt()) != null }
    }

    @Test
    fun atrasadoOuSemPermissaoSoNotifica() {
        val late = save(Note(title = "Ontem", reminderAt = now - 3_600_000, alarm = true))
        sync()
        assertNull(shadowOf(app).nextStartedService)
        assertEquals("Ontem", notifications.getNotification(late.toInt()).extras.getString(Notification.EXTRA_TITLE))

        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val denied = save(Note(title = "Agora", reminderAt = now - 1, alarm = true))
        sync()
        assertNull(shadowOf(app).nextStartedService)
        assertNotNull(notifications.getNotification(denied.toInt()))
    }

    @Test
    fun comAppBloqueadoNaoMostraOTitulo() {
        app.lock.setEnabled(true)
        ring("Segredo")
        assertEquals("Lembrete", AlarmService.ringing.value?.title)
    }

    @Test
    fun telaDoAlarmeParaOSom() {
        ring("Tomar o remédio da pressão")
        ActivityScenario.launch(AlarmActivity::class.java).use { scenario ->
            lateinit var activity: AlarmActivity
            scenario.onActivity { activity = it }
            waitText("Tomar o remédio da pressão")
            screenshot("alarme", activity)
            rule.onNodeWithText("Parar").performClick()
            runService(shadowOf(activity).nextStartedService)
            rule.waitUntil(5_000) { idle(); activity.isFinishing }
            assertNull(AlarmService.ringing.value)
        }
    }

    @Test
    fun escolheAlarmeNaNota() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        save(Note(title = "Dentista", body = "x", updatedAt = now))
        ActivityScenario.launch(MainActivity::class.java).use {
            waitText("Dentista")
            rule.onNodeWithText("Dentista").performClick()
            rule.waitUntilAtLeastOneExists(hasContentDescription("Lembrete"), 5_000)
            rule.onNodeWithContentDescription("Lembrete").performClick()
            waitText("Alarme")
            rule.onNodeWithText("Alarme").performClick()
            waitText("Para tocar na hora certa, o alarme precisa da sua permissão.")
            rule.onNodeWithText("Amanhã de manhã").assertDoesNotExist()
            rule.onNodeWithText("Cancelar").performClick()

            ShadowAlarmManager.setCanScheduleExactAlarms(true)
            rule.onNodeWithContentDescription("Lembrete").performClick()
            waitText("Alarme")
            rule.onNodeWithText("Alarme").performClick()
            rule.waitForIdle()
            screenshot("escolha-alarme", null)
            waitText("Amanhã de manhã")
            rule.onNodeWithText("Amanhã de manhã").performClick()
            rule.waitUntil(5_000) {
                idle()
                runBlocking { app.repository.notes.first() }.single().let { it.alarm && it.reminderAt > now }
            }
        }
    }

    private fun screenshot(name: String, activity: AlarmActivity?) {
        rule.waitForIdle()
        rule.runOnUiThread {
            val view = activity?.window?.decorView ?: android.view.inspector.WindowInspector.getGlobalWindowViews().last()
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        }
    }
}
