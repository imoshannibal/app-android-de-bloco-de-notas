package com.blocodenotas

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.blocodenotas.data.Note
import com.blocodenotas.widget.ListWidget
import com.blocodenotas.widget.ListWidgetFactory
import com.blocodenotas.widget.NoteWidget
import com.blocodenotas.widget.NoteWidgetConfigActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class WidgetTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app: NotesApp = ApplicationProvider.getApplicationContext()
    private val manager = AppWidgetManager.getInstance(app)
    private fun save(note: Note) = runBlocking { app.repository.save(note.copy(updatedAt = 1)) }
    private fun waitText(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 5_000)
    private fun View.textOf(id: Int) = findViewById<TextView>(id).text.toString()

    @Test
    fun escolherUmaNotaDesenhaOWidgetEAcompanhaMudancas() {
        val id = save(Note(title = "Senha do portão", body = "Perguntar ao zelador", color = 1))
        val widgetId = shadowOf(manager).createWidget(NoteWidget::class.java, R.layout.widget_note)
        val intent = Intent(app, NoteWidgetConfigActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        ActivityScenario.launchActivityForResult<NoteWidgetConfigActivity>(intent).use { scenario ->
            waitText("Senha do portão")
            lateinit var activity: Activity
            scenario.onActivity { activity = it }
            rule.onNodeWithText("Senha do portão").performClick()
            rule.waitUntil(5_000) {
                shadowOf(Looper.getMainLooper()).idle()
                activity.isFinishing
            }
            assertEquals(id, NoteWidget.noteId(app, widgetId))
            assertEquals(Activity.RESULT_OK, scenario.result.resultCode)
        }
        fun view() = shadowOf(manager).getViewFor(widgetId)
        assertEquals("Perguntar ao zelador", view().textOf(R.id.widget_note_body))

        save(Note(id = id, title = "Senha do portão", body = "Mudou"))
        runBlocking { NoteWidget.update(app, manager, widgetId, app.repository) }
        assertEquals("Mudou", view().textOf(R.id.widget_note_body))

        runBlocking {
            app.repository.discard(id)
            NoteWidget.update(app, manager, widgetId, app.repository)
        }
        assertEquals("Nota excluída", view().textOf(R.id.widget_note_title))
    }

    @Test
    fun removerOWidgetEsqueceANota() {
        NoteWidget.setNoteId(app, 7, 42)
        NoteWidget().onRestored(app, intArrayOf(7), intArrayOf(9))
        assertNull(NoteWidget.noteId(app, 7))
        assertEquals(42L, NoteWidget.noteId(app, 9))
        NoteWidget().onDeleted(app, intArrayOf(9))
        assertNull(NoteWidget.noteId(app, 9))
    }

    @Test
    fun tocarNoWidgetAbreANota() {
        val id = save(Note(title = "Viagem", body = "Passaporte"))
        val other = save(Note(title = "Outra", body = "Segunda nota"))
        fun intent(note: Long) = MainActivity.intent(app).setData(MainActivity.noteUri(note))
        ActivityScenario.launch<MainActivity>(intent(id)).use { scenario ->
            waitText("Passaporte")
            // App já aberto em outra nota: troca para a nota pedida.
            scenario.onActivity { it.startActivityAsNewIntent(intent(other)) }
            waitText("Segunda nota")
            scenario.onActivity { it.startActivityAsNewIntent(intent(0)) }
            rule.waitUntilAtLeastOneExists(hasSetTextAction() and hasText("Escreva sua nota…"), 5_000)
            rule.onNodeWithContentDescription("Voltar").performClick()
            waitText("Minhas notas")
        }
    }

    private fun MainActivity.startActivityAsNewIntent(intent: Intent) =
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(this, intent)

    @Test
    fun capturaWidgets() = capture("claro")

    @Test
    @Config(qualifiers = "+night")
    fun capturaWidgetsNoEscuro() = capture("escuro")

    private fun capture(name: String) {
        val market = Note(title = "Lista do mercado", body = "Pão\nCafé\nLeite\nQueijo minas\nTomate\nAlface\nArroz\nFeijão", color = 2, pinned = true)
        save(market)
        save(Note(title = "Ideias para o fim de semana", body = "Trilha cedo, almoço na feira e cinema à noite.", color = 1))
        save(Note(title = "Livros", body = "Dom Casmurro, Vidas Secas, Torto Arado", color = 3))
        save(Note(body = "Ligar para o encanador"))
        val context: Context = app
        val factory = ListWidgetFactory(context).apply { onDataSetChanged() }
        assertEquals(4, factory.count)

        val frame = FrameLayout(context)
        val list = ListWidget.views(context).apply(context, frame)
        // Aqui não há launcher para carregar o ListView: monta os itens no lugar dele.
        val root = list as LinearLayout
        root.findViewById<View>(R.id.widget_list).visibility = View.GONE
        root.findViewById<View>(R.id.widget_empty).visibility = View.GONE
        repeat(factory.count) { root.addView(factory.getViewAt(it)!!.apply(context, root)) }
        screenshot("widget-lista-$name", list, 340, 330)
        screenshot("widget-nota-$name", NoteWidget.views(context, 1, market, 170).apply(context, frame), 170, 170)
        screenshot("widget-excluida-$name", NoteWidget.views(context, 1, null, 170).apply(context, frame), 170, 170)
    }

    private fun screenshot(name: String, view: View, widthDp: Int, heightDp: Int) {
        val density = view.resources.displayMetrics.density
        val width = (widthDp * density).toInt()
        val height = (heightDp * density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
