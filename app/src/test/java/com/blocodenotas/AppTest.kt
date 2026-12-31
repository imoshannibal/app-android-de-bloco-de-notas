package com.blocodenotas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import com.blocodenotas.data.Note
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** Percorre o app de verdade (Activity, navegação e banco) sem precisar de emulador. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "pt-rBR-w411dp-h891dp-xhdpi")
class AppTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val repository get() = (rule.activity.application as NotesApp).repository
    private fun stored() = runBlocking { repository.notes.first() }
    private fun waitText(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 5_000)
    private fun waitStored(check: (List<Note>) -> Boolean) = rule.waitUntil(5_000) { check(stored()) }
    private fun back() = rule.onNodeWithContentDescription("Voltar").performClick()

    private fun newNote(title: String, body: String) {
        rule.onNodeWithContentDescription("Nova nota").performClick()
        waitText("Título")
        rule.onNode(hasSetTextAction() and hasText("Título")).performTextInput(title)
        rule.onNode(hasSetTextAction() and hasText("Escreva sua nota…")).performTextInput(body)
    }

    @Test
    fun criaEditaEPesquisa() {
        waitText("Nenhuma nota ainda")
        newNote("Mercado", "Pão e café")
        rule.onNodeWithContentDescription("Verde").performClick()
        back()
        waitText("Mercado")

        rule.onNodeWithText("Mercado").performClick()
        rule.waitUntilAtLeastOneExists(hasContentDescription("Voltar"), 5_000)
        rule.onNode(hasSetTextAction() and hasText("Pão e café")).performTextReplacement("Pão e leite")
        back()
        waitText("Pão e leite")
        val note = stored().single()
        assertEquals("Mercado", note.title)
        assertEquals(2, note.color)

        rule.onNode(hasSetTextAction()).performTextInput("xyz")
        waitText("Nada encontrado para “xyz”")
        rule.onNodeWithContentDescription("Limpar pesquisa").performClick()
        waitText("Mercado")
    }

    @Test
    fun excluirNoEditorPodeSerDesfeito() {
        newNote("Ideia", "Importante")
        rule.onNodeWithContentDescription("Mais opções").performClick()
        waitText("Excluir")
        rule.onNodeWithText("Excluir").performClick()
        waitText("Nota movida para a lixeira")
        waitStored { it.isEmpty() }
        rule.onNodeWithText("Desfazer").performClick()
        waitStored { notes -> notes.singleOrNull()?.body == "Importante" }
    }

    @Test
    fun fixaEExcluiPelaLista() {
        newNote("Alfa", "a"); back(); waitText("Alfa")
        newNote("Beta", "b"); back(); waitText("Beta")
        waitStored { it.map(Note::title) == listOf("Beta", "Alfa") }
        rule.onNodeWithText("Alfa").performTouchInput { longClick() }
        waitText("Fixar")
        rule.onNodeWithText("Fixar").performClick()
        waitStored { it.map(Note::title) == listOf("Alfa", "Beta") }
        rule.onNodeWithText("Beta").performTouchInput { longClick() }
        waitText("Excluir")
        rule.onNodeWithText("Excluir").performClick()
        waitStored { it.map(Note::title) == listOf("Alfa") }
    }

    @Test
    fun notaVaziaEhDescartada() {
        rule.onNodeWithContentDescription("Nova nota").performClick()
        waitText("Título")
        back()
        waitText("Nenhuma nota ainda")

        newNote("x", "y")
        // Avança o relógio simulado até o salvamento automático disparar.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        waitStored { it.size == 1 }
        rule.onNode(hasSetTextAction() and hasText("x")).performTextReplacement("")
        rule.onNode(hasSetTextAction() and hasText("y")).performTextReplacement("")
        back()
        waitStored { it.isEmpty() }
    }

    @Test
    fun salvaAoIrParaSegundoPlanoESobreviveARecriacao() {
        newNote("Rascunho", "sem sair do editor")
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        waitStored { it.size == 1 }
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.activityRule.scenario.recreate()
        waitText("sem sair do editor")
        rule.onNode(hasSetTextAction() and hasText("Rascunho")).performTextReplacement("Final")
        back()
        waitStored { notes -> notes.map(Note::title) == listOf("Final") }
    }

    @Test
    fun capturaTelas() = capture("claro")

    @Test
    @Config(qualifiers = "+night")
    fun capturaTelasNoEscuro() = capture("escuro")

    private fun capture(name: String) {
        val now = System.currentTimeMillis()
        waitText("Nenhuma nota ainda")
        screenshot("vazio-$name")
        runBlocking {
            listOf(
                Note(title = "Lista do mercado", body = "Pão\nCafé\nLeite\nQueijo minas\nTomate", color = 2, pinned = true),
                Note(title = "Ideias para o fim de semana", body = "Trilha cedo, almoço na feira e cinema à noite.", color = 1),
                Note(title = "Reunião de terça", body = "Levar o orçamento revisado e confirmar o prazo de entrega com a equipe."),
                Note(title = "Livros", body = "Dom Casmurro\nVidas Secas\nTorto Arado", color = 3),
                Note(title = "Receita de bolo", body = "3 ovos, 2 xícaras de farinha, 1 de açúcar. Forno a 180° por 40 minutos.", color = 4),
                Note(title = "", body = "Ligar para o encanador", color = 5),
            ).forEachIndexed { i, note -> repository.save(note.copy(updatedAt = now - i * 86_400_000L)) }
        }
        waitText("Livros")
        screenshot("lista-$name")
        rule.onNodeWithText("Lista do mercado").performClick()
        rule.waitUntilAtLeastOneExists(hasContentDescription("Voltar"), 5_000)
        screenshot("editor-$name")
        back()
        waitText("Livros")
        rule.onNodeWithContentDescription("Nova nota").performClick()
        rule.waitUntilAtLeastOneExists(hasContentDescription("Voltar"), 5_000)
        screenshot("nova-$name")
    }

    private fun screenshot(name: String) {
        rule.waitForIdle()
        val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
        val image = rule.runOnUiThread {
            val view = rule.activity.window.decorView
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        file.outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
