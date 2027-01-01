package com.blocodenotas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.blocodenotas.data.Note
import com.blocodenotas.export.DocFormat
import com.blocodenotas.export.PAGE_HEIGHT
import com.blocodenotas.export.PAGE_WIDTH
import com.blocodenotas.export.Sheets
import com.blocodenotas.export.drawSections
import com.blocodenotas.export.toSection
import com.blocodenotas.ui.safeFileName
import com.blocodenotas.ui.saveDocument
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "pt-rBR")
class DocumentTest {
    private val app: NotesApp = ApplicationProvider.getApplicationContext()
    private val notes = listOf(
        Note(title = "Ação & reação <b>", body = "Primeira linha\n\nÚltima \"linha\" com \u0007controle", updatedAt = 1_767_200_000_000),
        Note(title = "Compras", body = "[x] Pão\n[ ] Café\n[ ] ", checklist = true, updatedAt = 1_767_200_000_000),
        Note(body = "Um dia bom.", diaryDay = LocalDate.of(2026, 12, 31).toEpochDay(), mood = 2),
        Note(title = "Longa", body = (1..90).joinToString("\n") { "Parágrafo $it, " + "com texto que ocupa mais de uma linha na folha ".repeat(3) }),
    )

    private fun save(format: DocFormat): File {
        val file = File("build/documentos/exemplo.${format.extension}").apply { parentFile!!.mkdirs() }
        val message = runBlocking { app.saveDocument(Uri.fromFile(file.absoluteFile), format, notes) }
        assertEquals("Documento salvo.", message)
        return file
    }

    @Test
    fun textoEMarkdown() {
        val text = save(DocFormat.TXT).readText()
        assertTrue(text, "Compras\n31 de dez. de 2025\n\n☑ Pão\n☐ Café\n" in text)
        assertTrue(text, "Quinta-feira, 31 de dezembro de 2026\nBem\n\nUm dia bom." in text)
        val markdown = save(DocFormat.MARKDOWN).readText()
        assertTrue(markdown, "# Compras\n\n*31 de dez. de 2025*\n\n- [x] Pão\n- [ ] Café\n" in markdown)
    }

    @Test
    fun htmlEscapaOConteudo() {
        val html = save(DocFormat.HTML).readText()
        assertTrue(html, "<h1>Ação &amp; reação &lt;b&gt;</h1>" in html)
    }

    @Test
    fun wordTemXmlValido() {
        ZipFile(save(DocFormat.WORD)).use { zip ->
            val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            val parsed = zip.entries().asSequence().associate { it.name to parser.parse(zip.getInputStream(it)) }
            assertTrue("☑ Pão" in parsed.getValue("word/document.xml").documentElement.textContent)
        }
    }

    /** O Robolectric não cria arquivos PDF; aqui as páginas são desenhadas em imagens. */
    @Test
    fun paginasDoPdf() {
        val pages = mutableListOf<Bitmap>()
        drawSections(
            app,
            notes.map { it.toSection(app) },
            object : Sheets {
                override fun open(number: Int): Canvas {
                    assertEquals(pages.size + 1, number)
                    pages += Bitmap.createBitmap(PAGE_WIDTH, PAGE_HEIGHT, Bitmap.Config.ARGB_8888)
                    return Canvas(pages.last()).apply { drawColor(Color.WHITE) }
                }
                override fun close() = Unit
            },
        )
        assertTrue("${pages.size} páginas", pages.size in 4..8)
        pages.forEachIndexed { i, page ->
            // Nada pode invadir a margem de baixo.
            val row = IntArray(PAGE_WIDTH).also { page.getPixels(it, 0, PAGE_WIDTH, 0, PAGE_HEIGHT - 50, PAGE_WIDTH, 1) }
            assertTrue("página ${i + 1}", row.all { it == Color.WHITE })
            File("build/documentos/pagina-${i + 1}.png").apply { parentFile!!.mkdirs() }.outputStream()
                .use { page.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun nomeDeArquivoSeguro() {
        assertEquals("a b c", safeFileName("a/b:c\nsegunda linha"))
        assertEquals("nota", safeFileName("..."))
    }
}
