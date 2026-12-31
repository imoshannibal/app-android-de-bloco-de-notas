package com.blocodenotas

import android.app.KeyguardManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.inspector.WindowInspector
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.blocodenotas.data.Note
import com.blocodenotas.lock.LockActivity
import com.blocodenotas.widget.ListWidgetFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "pt-rBR-w411dp-h891dp-xhdpi")
class FeaturesTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app: NotesApp = ApplicationProvider.getApplicationContext()
    private val now = System.currentTimeMillis()
    private fun save(note: Note) = runBlocking { app.repository.save(note.copy(updatedAt = now)) }
    private fun stored() = runBlocking { app.repository.notes.first() }
    private fun waitText(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 5_000)
    private fun waitStored(check: (List<Note>) -> Boolean) = rule.waitUntil(5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        check(stored())
    }
    private fun clickText(text: String) { waitText(text); rule.onNodeWithText(text).performClick() }
    private fun clickIcon(text: String) {
        rule.waitUntilAtLeastOneExists(hasContentDescription(text), 5_000)
        rule.onNodeWithContentDescription(text).performClick()
    }
    private fun openApp() = ActivityScenario.launch(MainActivity::class.java)

    @Test
    fun criaListaComCaixinhas() {
        openApp().use {
            clickIcon("Nova nota")
            clickIcon("Transformar em lista")
            waitText("Adicionar item")
            // Enter no meio do texto cria um item novo.
            rule.onNode(hasSetTextAction() and hasText("Item")).performTextInput("Pão\nCafé")
            waitText("Café")
            rule.onNode(isToggleable() and hasContentDescription("Café")).assertIsOff().performClick().assertIsOn()
            clickIcon("Voltar")
            waitStored { it.singleOrNull()?.body == "[ ] Pão\n[x] Café" }
        }
    }

    @Test
    fun defineERemoveLembrete() {
        save(Note(title = "Dentista", body = "Levar exame"))
        openApp().use {
            clickText("Dentista")
            clickIcon("Lembrete")
            clickText("Amanhã de manhã")
            waitStored { it.single().reminderAt > now }
            waitText("Amanhã, 09:00")
            clickText("Amanhã, 09:00")
            clickText("Escolher data e hora")
            clickText("Avançar")
            waitText("Definir")
            screenshot("lembrete-hora")
            clickText("Definir")
            waitText("Amanhã, 09:00")
            clickText("Amanhã, 09:00")
            screenshot("lembrete")
            clickText("Remover")
            waitStored { it.single().reminderAt == 0L }
        }
    }

    @Test
    fun lembreteEntregueComEditorAbertoNaoVolta() {
        val id = save(Note(title = "Aberta", body = "corpo", reminderAt = now + 60_000))
        openApp().use {
            clickText("Aberta")
            rule.waitUntilAtLeastOneExists(hasSetTextAction() and hasText("corpo"), 5_000)
            runBlocking { app.repository.clearReminder(app.repository.get(id)!!) }
            rule.onNode(hasSetTextAction() and hasText("corpo")).performTextInput("mais ")
            clickIcon("Voltar")
            waitStored { it.single().body.contains("mais") }
            assertEquals(0L, stored().single().reminderAt)
        }
    }

    @Test
    fun recuperaNotaDaLixeira() {
        val id = save(Note(title = "Receita", body = "Bolo de fubá", color = 1))
        runBlocking { app.repository.delete(app.repository.get(id)!!) }
        openApp().use {
            clickIcon("Mais opções")
            clickText("Lixeira")
            waitText("Receita")
            screenshot("lixeira")
            clickText("Apagar de vez")
            clickText("Cancelar")
            clickText("Restaurar")
            waitStored { it.size == 1 }
            waitText("A lixeira está vazia.")
        }
    }

    @Test
    fun bloqueioExigeSenhaEEscondeNotas() {
        save(Note(title = "Segredo", body = "abc"))
        val keyguard = shadowOf(app.getSystemService(KeyguardManager::class.java))
        openApp().use { scenario ->
            clickIcon("Mais opções")
            clickText("Configurações")
            waitText("Bloquear o app")
            rule.onNode(isToggleable()).performClick()
            waitText("Primeiro defina uma senha de tela no seu celular.")
            rule.onNode(isToggleable()).assertIsOff()

            keyguard.setIsDeviceSecure(true)
            rule.onNode(isToggleable()).performClick().assertIsOn()
            screenshot("configuracoes")
            assertNull("não bloqueia quem acabou de ativar", shadowOf(app).nextStartedActivity?.takeIf { it.isLock() })
            assertEquals(0, ListWidgetFactory(app).apply { onDataSetChanged() }.count)

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            scenario.onActivity {
                assertEquals(View.INVISIBLE, it.findViewById<View>(android.R.id.content).visibility)
                assertTrue(shadowOf(it).nextStartedActivity.isLock())
            }
            app.lock.unlock()
            scenario.moveToState(Lifecycle.State.STARTED)
            app.lock.expectReturn()
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            scenario.onActivity {
                assertEquals("voltar do seletor de arquivos", View.VISIBLE, it.findViewById<View>(android.R.id.content).visibility)
            }
        }
    }

    private fun android.content.Intent.isLock() = component?.className == LockActivity::class.java.name

    @Test
    fun telaDeBloqueioLiberaSoComConfirmacao() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        app.lock.setEnabled(true)
        app.lock.onLeave()
        assertTrue(app.lock.isLocked)
        ActivityScenario.launch(LockActivity::class.java).use { scenario ->
            lateinit var activity: LockActivity
            scenario.onActivity { activity = it }
            val shadow = shadowOf(activity)
            val first = shadow.nextStartedActivityForResult
            shadow.receiveResult(first.intent, android.app.Activity.RESULT_CANCELED, null)
            assertTrue(app.lock.isLocked && !activity.isFinishing)
            waitText("Desbloquear")
            screenshot("bloqueio", activity.window.decorView)
            clickText("Desbloquear")
            shadow.receiveResult(shadow.nextStartedActivityForResult.intent, android.app.Activity.RESULT_OK, null)
            assertTrue(!app.lock.isLocked && activity.isFinishing)
        }
    }

    @Test
    fun capturaListas() {
        save(Note(title = "Compras", body = "[x] Pão\n[ ] Café\n[ ] Queijo minas\n[x] Leite", checklist = true, color = 2, pinned = true))
        save(Note(title = "Dentista", body = "Levar o último exame", color = 3, reminderAt = now + 86_400_000L))
        save(Note(title = "Livros", body = "Dom Casmurro\nVidas Secas"))
        openApp().use {
            waitText("Livros")
            rule.waitForIdle()
            screenshot("lista-nova")
            clickText("Compras")
            waitText("Adicionar item")
            screenshot("checklist")
            clickIcon("Voltar")
            clickIcon("Nova nota")
            waitText("Escreva sua nota…")
            rule.onNodeWithContentDescription("Lembrete").assertIsNotEnabled()
        }
    }

    /** Desenha as janelas empilhadas, para incluir diálogos. */
    private fun screenshot(name: String, only: View? = null) {
        rule.waitForIdle()
        rule.runOnUiThread {
            val views = only?.let(::listOf) ?: WindowInspector.getGlobalWindowViews()
            val base = views.first()
            val bitmap = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            views.forEachIndexed { i, view ->
                if (i > 0) canvas.drawColor(0x52000000)
                canvas.save()
                canvas.translate((base.width - view.width) / 2f, (base.height - view.height) / 2f)
                view.draw(canvas)
                canvas.restore()
            }
            val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
