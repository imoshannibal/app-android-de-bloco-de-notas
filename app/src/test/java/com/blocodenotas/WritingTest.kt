package com.blocodenotas

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.blocodenotas.data.Backup
import com.blocodenotas.data.CheckItem
import com.blocodenotas.data.Note
import com.blocodenotas.data.Span
import com.blocodenotas.data.encode
import com.blocodenotas.data.parseChecklist
import com.blocodenotas.data.toBody
import com.blocodenotas.export.DocFormat
import com.blocodenotas.export.PAGE_HEIGHT
import com.blocodenotas.export.PAGE_WIDTH
import com.blocodenotas.export.Sheets
import com.blocodenotas.export.drawSections
import com.blocodenotas.export.toSection
import com.blocodenotas.reminder.DiaryReminder
import com.blocodenotas.ui.Mood
import com.blocodenotas.ui.NoteFont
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

/** Formatação, etiquetas, compartilhar, aviso do diário, humor e ordem das listas. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "pt-rBR-w411dp-h891dp-xhdpi")
class WritingTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app: NotesApp = ApplicationProvider.getApplicationContext()
    private val now = System.currentTimeMillis()

    private fun save(note: Note) = runBlocking { app.repository.save(note.copy(updatedAt = now)) }
    private fun stored() = runBlocking { app.repository.notes.first() }
    private fun waitText(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 5_000)
    private fun text(text: String): SemanticsNodeInteraction { waitText(text); return rule.onNodeWithText(text) }
    private fun icon(name: String): SemanticsNodeInteraction {
        rule.waitUntilAtLeastOneExists(hasContentDescription(name), 5_000)
        return rule.onNodeWithContentDescription(name)
    }
    private fun tool(name: String) = icon(name).performScrollTo().performClick()
    private fun waitStored(check: (List<Note>) -> Boolean) = rule.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(600)); check(stored()) }
    private fun open(note: Note? = null, block: (ActivityScenario<MainActivity>) -> Unit) {
        val intent = MainActivity.intent(app)
        if (note != null) intent.data = MainActivity.noteUri(save(note))
        ActivityScenario.launch<MainActivity>(intent).use(block)
    }

    private fun screenshot(name: String) {
        rule.waitForIdle()
        capture(name)
    }

    private fun capture(name: String) {
        rule.runOnUiThread {
            val views = WindowInspector.getGlobalWindowViews().filter { it.isShown && it.width > 0 }
            val bitmap = Bitmap.createBitmap(views.maxOf { it.width }, views.maxOf { it.height }, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            views.forEachIndexed { i, view ->
                if (i > 0) canvas.drawColor(Color.argb(40, 0, 0, 0))
                val at = IntArray(2).also(view::getLocationOnScreen)
                canvas.save()
                canvas.translate(at[0].toFloat(), at[1].toFloat())
                view.draw(canvas)
                canvas.restore()
            }
            File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }.outputStream()
                .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    // ---- formatação

    @Test
    fun formataDesfazERefaz() = open(Note(title = "Receita", body = "Bolo de milho")) {
        waitText("Bolo de milho")
        val body = rule.onNode(hasSetTextAction() and hasText("Bolo de milho", substring = true))
        icon("Formatação").performClick()
        body.performTextInputSelection(TextRange(0, 4))
        tool("Negrito")
        tool("Cor do texto"); text("Azul").performClick()
        waitStored { it.single().spans == "b:0-4,c4:0-4" }
        tool("Desfazer")
        waitStored { it.single().spans == "b:0-4" }
        tool("Refazer")
        waitStored { it.single().spans == "b:0-4,c4:0-4" }

        // Sem seleção, o estilo vale para o que for digitado a seguir.
        body.performTextInputSelection(TextRange(13))
        tool("Itálico")
        body.performTextInput(" bom")
        tool("Itálico")
        body.performTextInput("!")
        waitStored { it.single().let { it.body == "Bolo de milho bom!" && it.spans == "b:0-4,c4:0-4,i:13-17" } }

        tool("Tamanho do trecho"); text("Título").performClick()
        waitStored { "z3:0-18" in it.single().spans }
        tool("Marcadores")
        body.performTextInput("\n")
        waitStored { it.single().body == "• Bolo de milho bom!\n• " }

        tool("Fonte"); text("Lora").performClick()
        tool("Aumentar texto")
        tool("Alinhamento"); text("Centralizar").performClick()
        waitStored { it.single().run { font == NoteFont.LORA.id && textSize == 115 && align == 1 } }
    }

    @Test
    fun desfazTrocaPorListaSemPerderAFormatacao() = open(Note(body = "pão\ncafé", spans = "b:0-3")) {
        icon("Transformar em lista").performClick()
        waitStored { it.single().run { checklist && spans.isEmpty() } }
        icon("Formatação").performClick()
        tool("Desfazer")
        waitStored { it.single().run { !checklist && body == "pão\ncafé" && spans == "b:0-3" } }
    }

    private val sampleBody = "Roteiro de Minas\nSair cedo, antes das 6h, e levar casaco.\n• Ouro Preto\n• Tiradentes\n" +
        "Reservar a pousada até sexta. Custa R\$ 320, não R\$ 400. Ligar antes!"
    private fun on(words: String, vararg styles: String) =
        styles.map { Span(sampleBody.indexOf(words), sampleBody.indexOf(words) + words.length, it) }
    private val sample = Note(
        title = "Viagem",
        body = sampleBody,
        spans = (on("Roteiro de Minas", "c4", "z3") + on("Sair cedo", "b") + on("antes das 6h", "m1") + on("casaco", "i") +
            on("Ouro Preto", "b") + on("pousada", "u") + on("R\$ 320", "c3") + on("R\$ 400", "s") + on("Ligar antes!", "b", "c1")).encode(),
        labels = "Família\nViagens",
    )

    @Test
    fun capturaFormatacao() = formatting("claro")

    @Test
    @Config(qualifiers = "+night")
    fun capturaFormatacaoNoEscuro() = formatting("escuro")

    @Test
    @Config(qualifiers = "+w360dp-h740dp")
    fun barraCabeNaTelaDe360() = open(sample) {
        icon("Formatação").performClick()
        // Sem rolar: o último botão de cada linha está visível.
        icon("Numeração").assertIsDisplayed()
        icon("Alinhamento").assertIsDisplayed()
        screenshot("formato-360")
    }

    private fun formatting(name: String) {
        NoteFont.entries.drop(1).forEach { save(Note(title = it.label, body = "Como fica o texto com esta fonte.", font = it.id, labels = "Fontes")) }
        open(sample.copy(color = 1)) {
            icon("Formatação").performClick()
            screenshot("formato-$name")
            tool("Marca-texto")
            screenshot("formato-menu-$name")
            text("Sem marca").performClick()
            tool("Fonte")
            screenshot("formato-fontes-$name")
            text("Caveat").performClick()
            tool("Aumentar texto")
            screenshot("formato-caveat-$name")
            icon("Voltar").performClick()
            waitText("Viagem")
            screenshot("etiquetas-lista-$name")
        }
    }

    @Test
    @Config(qualifiers = "+w320dp-h560dp", fontScale = 1.5f)
    fun telaPequenaComLetraGrande() = open(sample) {
        icon("Formatação").performClick()
        screenshot("formato-pequeno")
    }

    @Test
    fun documentosLevamAFormatacao() {
        val note = sample.copy(font = NoteFont.LORA.id, textSize = 130, align = 3)
        val sections = listOf(note.toSection(app))
        fun write(format: DocFormat) = File("build/documentos/formatado.${format.extension}").apply {
            parentFile!!.mkdirs(); outputStream().use { format.write(app, sections, it) }
        }
        assertTrue(note.body in write(DocFormat.TXT).readText())
        val markdown = write(DocFormat.MARKDOWN).readText()
        assertTrue(markdown, "## Roteiro de Minas" in markdown && "**Sair cedo**" in markdown && "- **Ouro Preto**" in markdown && "- Tiradentes\n\nReservar" in markdown && "~~R\$ 400~~" in markdown)
        val html = write(DocFormat.HTML).readText()
        assertTrue(html, "font-size:1.3em" in html && "text-align:justify" in html && "background:#FFF27A" in html)
        ZipFile(write(DocFormat.WORD)).use { zip ->
            val xml = zip.getInputStream(zip.getEntry("word/document.xml")).readBytes()
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.inputStream())
            assertTrue("<w:b/>" in String(xml) && "Georgia" in String(xml) && "<w:jc w:val=\"both\"/>" in String(xml))
        }
        val page = Bitmap.createBitmap(PAGE_WIDTH, PAGE_HEIGHT, Bitmap.Config.ARGB_8888)
        drawSections(app, sections, object : Sheets {
            override fun open(number: Int) = Canvas(page).apply { drawColor(Color.WHITE) }
            override fun close() = Unit
        })
        File("build/documentos/formatado.png").outputStream().use { page.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun backupGuardaEtiquetasEFormatacao() {
        val note = sample.copy(font = 4, textSize = 130, align = 2)
        val read = Backup.read(Backup.write(listOf(note))).single()
        assertEquals(note, read)
    }

    // ---- etiquetas

    /**
     * O Robolectric nunca considera "parada" uma janela com campo de texto, e a regra de testes
     * esperaria para sempre. Aqui a janela é usada direto pelas ações de acessibilidade dela.
     */
    private fun settle() = repeat(10) {
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(40))
        rule.mainClock.advanceTimeBy(40)
    }

    private fun dialogNodes(): List<SemanticsNode> {
        fun roots(view: View): List<ViewRootForTest> = listOfNotNull(view as? ViewRootForTest) +
            (view as? ViewGroup)?.let { group -> (0 until group.childCount).flatMap { roots(group.getChildAt(it)) } }.orEmpty()
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        return all(roots(WindowInspector.getGlobalWindowViews().last { it.isShown }).last().semanticsOwner.rootSemanticsNode)
    }

    private fun SemanticsNode.says(text: String) =
        config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } ||
            config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == text }

    /** Espera o nó aparecer: a janela e o banco respondem fora do relógio dos testes. */
    private fun dialogNode(matches: (SemanticsNode) -> Boolean): SemanticsNode {
        repeat(50) {
            dialogNodes().firstOrNull(matches)?.let { return it }
            Thread.sleep(20)
            settle()
        }
        return dialogNodes().first(matches)
    }

    private fun dialogClick(text: String) {
        val node = dialogNode { it.says(text) && SemanticsActions.OnClick in it.config }
        node.config[SemanticsActions.OnClick].action!!()
        settle()
    }

    private fun dialogType(into: String?, text: String) {
        val node = dialogNode {
            SemanticsActions.SetText in it.config && (into == null || it.config[SemanticsProperties.EditableText].text == into)
        }
        node.config[SemanticsActions.SetText].action!!(AnnotatedString(text))
        settle()
    }

    @Test
    fun escolheECriaEtiquetas() {
        open(Note(title = "Relatório", body = "a")) {
            icon("Mais opções").performClick()
            text("Etiquetas").performClick()
            settle()
            capture("etiquetas-escolher")
            dialogClick("Trabalho")
            dialogType(null, "casa")
            dialogClick("Adicionar etiqueta")
            // O que ficou digitado vale mesmo sem tocar no "+".
            dialogType(null, "urgente")
            dialogClick("Salvar")
            waitStored { it.single().labels == "Casa\nTrabalho\nurgente" }
            waitText("urgente")
        }
    }

    @Test
    fun etiquetaFiltraRenomeiaEApaga() {
        save(Note(title = "Relatório", labels = "Trabalho\nurgente")); save(Note(title = "Mercado"))
        fun labels() = stored().single { it.title == "Relatório" }.labels
        open {
            val chip = hasText("urgente") and isSelectable()
            rule.waitUntilAtLeastOneExists(chip, 5_000)
            rule.onNode(chip).performClick()
            rule.waitUntilDoesNotExist(hasText("Mercado"), 5_000)
            waitText("Relatório")
            icon("Editar etiquetas").performClick()
            settle()
            dialogType("urgente", "Hoje")
            dialogClick("Renomear urgente")
            dialogNode { it.says("Apagar etiqueta Hoje") }
            assertEquals("Hoje\nTrabalho", labels())
            capture("etiquetas-editar")
            dialogClick("Apagar etiqueta Hoje")
            dialogClick("Excluir")
            repeat(50) { if (labels() != "Trabalho") { Thread.sleep(20); settle() } }
            assertEquals("Trabalho", labels())
            dialogClick("Fechar")
            // O filtro era pela etiqueta apagada: volta a mostrar tudo.
            waitText("Mercado")
        }
    }

    // ---- compartilhar

    private fun share(intent: Intent, block: () -> Unit) =
        ActivityScenario.launch<MainActivity>(intent.setClass(app, MainActivity::class.java)).use { block() }

    @Test
    fun textoCompartilhadoViraNota() = share(
        Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Uma notícia").putExtra(Intent.EXTRA_TEXT, "https://exemplo.com/a"),
    ) {
        waitText("https://exemplo.com/a")
        icon("Voltar").performClick()
        waitText("Uma notícia")
        assertEquals(1, stored().size)
    }

    @Test
    fun fotosCompartilhadasViramNotaMasArquivosInternosNao() {
        val bytes = ByteArrayOutputStream().also {
            Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it)
        }.toByteArray()
        val photo = Uri.parse("content://outro.app/1")
        shadowOf(app.contentResolver).registerInputStreamSupplier(photo) { bytes.inputStream() }
        val inner = File(app.filesDir, "x.jpg").apply { writeBytes(bytes) }
        share(
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(photo, Uri.fromFile(inner))),
        ) {
            waitStored { it.size == 1 }
            assertEquals(1, stored().single().photoNames.size)
        }
    }

    @Test
    fun configuracoesAbremAPoliticaDePrivacidade() = open {
        icon("Mais opções").performClick()
        text("Configurações").performClick()
        text("Política de privacidade").performScrollTo().performClick()
        rule.waitForIdle()
        val opened = generateSequence { shadowOf(app).nextStartedActivity }.last()
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertEquals("imoshannibal.github.io", opened.data?.host)
    }

    // ---- diário

    @Test
    fun avisoDoDiarioSoQuandoAPaginaEstaEmBranco() = runBlocking {
        val notifications = shadowOf(app.getSystemService(NotificationManager::class.java))
        val diary = app.diaryReminder
        val time = ZonedDateTime.now()
        val minute = time.hour * 60 + time.minute
        fun due(ago: Long = 0) = diary.plan(ZonedDateTime.now().minusMinutes(2).minusDays(ago))
        suspend fun sent(): Boolean {
            notifications.setNotificationsEnabled(true)
            app.reminders.sync()
            return (notifications.size() > 0).also { app.getSystemService(NotificationManager::class.java).cancelAll() }
        }

        due()
        assertTrue("desligado", !sent())
        diary.set(DiaryReminder.State(true, minute))
        assertTrue(diary.nextAt > System.currentTimeMillis())
        assertTrue("ainda não é hora", !sent())
        assertEquals(diary.nextAt, shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.single().triggerAtMs)
        due()
        assertTrue(sent())
        assertTrue("planeja o de amanhã", diary.nextAt > System.currentTimeMillis())
        assertTrue("avisa uma vez", !sent())
        due(ago = 1)
        assertTrue("celular desligado por um dia", !sent())
        save(Note(diaryDay = LocalDate.now().toEpochDay(), body = "Já escrevi"))
        due()
        assertTrue("já escreveu", !sent())
    }

    @Test
    fun avisoDoDiarioAbreAPaginaDeHoje() {
        val today = LocalDate.now().toEpochDay()
        save(Note(diaryDay = today, body = "Começo do dia"))
        ActivityScenario.launch<MainActivity>(MainActivity.intent(app).setData(MainActivity.todayUri)).use { waitText("Começo do dia") }
    }

    @Test
    fun ligaOAvisoNasConfiguracoes() = open {
        icon("Mais opções").performClick()
        text("Configurações").performClick()
        waitText("Lembrar de escrever")
        rule.onNode(isToggleable() and hasText("Lembrar de escrever")).performScrollTo().performClick()
        rule.waitUntil(5_000) { app.diaryReminder.state.value.enabled }
        waitText("21:00")
        text("Fonte padrão").performScrollTo().performClick()
        text("Nunito").performClick()
        rule.waitUntil(5_000) { app.textDefaults.state.value.font == NoteFont.NUNITO }
        screenshot("configuracoes-texto")
        rule.onNodeWithText("21:00").performScrollTo().performClick()
        screenshot("aviso-horario")
    }

    @Test
    fun capturaHumor() = mood("claro")

    @Test
    @Config(qualifiers = "+night")
    fun capturaHumorNoEscuro() = mood("escuro")

    private fun mood(name: String) {
        // No mês passado, que já tem todos os dias.
        val first = LocalDate.now().withDayOfMonth(1).minusMonths(1)
        listOf(0, 1, 1, 0, 2, 1, 3, 1, 0, 1, 4, 2, 1).forEachIndexed { i, mood ->
            save(Note(diaryDay = first.plusDays(i.toLong()).toEpochDay(), body = "Dia ${i + 1}", mood = Mood.entries[mood].id))
        }
        open {
            text("Diário").performClick()
            icon("Mês anterior").performClick()
            waitText("Humor do mês")
            screenshot("humor-$name")
        }
    }

    // ---- listas

    @Test
    fun arrastaItensEMandaMarcadosParaOFim() {
        val items = listOf(CheckItem("pão", true), CheckItem("café"), CheckItem("leite"), CheckItem("ovos", true), CheckItem("sal"))
        open(Note(title = "Compras", checklist = true, body = items.toBody())) {
            fun order() = parseChecklist(stored().single().body).map { it.text }
            icon("Mover item café").performTouchInput {
                down(center)
                repeat(13) { moveBy(androidx.compose.ui.geometry.Offset(0f, 8.dp.toPx())) }
            }
            screenshot("lista-arrastando")
            icon("Mover item café").performTouchInput { up() }
            waitStored { order() == listOf("pão", "leite", "ovos", "café", "sal") }
            text("Mover marcados para o fim").performClick()
            waitStored { order() == listOf("leite", "café", "sal", "pão", "ovos") }
            rule.waitUntilDoesNotExist(hasText("Mover marcados para o fim"), 5_000)
            screenshot("lista-ordenada")
        }
    }
}
