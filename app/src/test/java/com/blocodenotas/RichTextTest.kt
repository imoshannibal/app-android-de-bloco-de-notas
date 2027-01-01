package com.blocodenotas

import com.blocodenotas.data.CheckItem
import com.blocodenotas.data.Note
import com.blocodenotas.data.RichText
import com.blocodenotas.data.Span
import com.blocodenotas.data.allLabels
import com.blocodenotas.data.doneLast
import com.blocodenotas.data.encode
import com.blocodenotas.data.joinLabels
import com.blocodenotas.data.parseSpans
import com.blocodenotas.data.segments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RichTextTest {
    private fun text(text: String, spans: String = "", start: Int = text.length, end: Int = start) =
        RichText(text, parseSpans(spans, text.length), start, end)
    private fun RichText.code() = spans.encode()

    @Test
    fun gravaELe() {
        assertEquals("b:0-5,c2:3-9", parseSpans("b:0-5,c2:3-9", 20).encode())
        assertEquals("b:2-4", parseSpans("x:0-1,b:2-99,b:3-3,i:9-12,u:a-b,,lixo,s:5-2", 4).encode())
    }

    @Test
    fun digitarAjustaOsTrechos() {
        val base = text("olá mundo bom", "b:4-9")
        assertEquals("depois do negrito continua negrito", "b:4-10", base.typed("olá mundos bom", 10, 10, null).code())
        assertEquals("antes do negrito não", "b:5-10", base.typed("olá  mundo bom", 4, 4, null).code())
        assertEquals("no começo só empurra", "b:6-11", base.typed("a olá mundo bom".replace("a ", "ai"), 2, 2, null).code())
        assertEquals("b:4-7", base.typed("olá mun bom", 7, 7, null).code())
        assertEquals("", base.typed("olá  bom", 4, 4, null).code())
        // Letra repetida: o cursor diz qual delas é a nova.
        assertEquals("b:0-1", text("aa", "b:0-1").typed("aaa", 3, 3, null).code())
        assertEquals("b:0-2", text("aa", "b:0-1").typed("aaa", 2, 2, null).code())
        assertEquals("b:0-1", text("aab", "b:0-2").typed("ab", 1, 1, null).code())
        // Estilo ligado ou desligado no cursor.
        assertEquals("i:3-4", text("olá").typed("olá!", 4, 4, setOf("i")).code())
        assertEquals("b:0-3", text("olá", "b:0-3").typed("olá!", 4, 4, emptySet()).code())
        // Título não passa para a linha de baixo.
        assertEquals("z3:0-3", text("olá", "z3:0-3").typed("olá\n", 4, 4, null).code())
    }

    /** Qualquer sequência de edições deixa trechos válidos e o texto igual ao do teclado. */
    @Test
    fun edicoesAleatorias() {
        val random = Random(7)
        repeat(300) {
            var rich = text("ab ab\nab", "b:1-4,c1:3-7")
            repeat(40) {
                val from = random.nextInt(rich.text.length + 1)
                val to = random.nextInt(from, rich.text.length + 1)
                val with = List(random.nextInt(4)) { "ab \n".random(random) }.joinToString("")
                val new = rich.text.replaceRange(from, to, with)
                rich = rich.typed(new, from + with.length, from + with.length, listOf(null, setOf("i"), emptySet()).random(random))
                if (random.nextBoolean() && new.isNotEmpty()) {
                    val a = random.nextInt(new.length); val b = random.nextInt(a, new.length + 1)
                    rich = rich.copy(start = a, end = b).toggle(listOf("b", "c1", "c2", "z3").random(random))
                }
                if (random.nextInt(5) == 0) rich = rich.toggleList(random.nextBoolean()) else assertEquals(new, rich.text)
                assertTrue(rich.spans.all { it.start in 0 until it.end && it.end <= rich.text.length })
                assertEquals(rich.spans, parseSpans(rich.code(), rich.text.length))
                assertEquals(rich.text, segments(rich.text.length, rich.spans).joinToString("") { rich.text.substring(it.start, it.end) })
            }
        }
    }

    @Test
    fun ligaEDesliga() {
        val some = text("olá mundo", "", 4, 9)
        assertEquals("b:4-9", some.toggle("b").code())
        assertEquals("", some.toggle("b").toggle("b").code())
        assertEquals("b:4-5,b:7-9", some.toggle("b").copy(start = 5, end = 7).toggle("b").code())
        assertEquals("cores se substituem", "c2:4-9", some.toggle("c1").toggle("c2").code())
        assertEquals("", some.toggle("c1").clear("c").code())
        assertEquals(setOf("b"), text("olá", "b:0-3").activeStyles)
        assertEquals(emptySet<String>(), text("olá", "b:0-3", 0).activeStyles)
    }

    @Test
    fun marcadores() {
        val two = text("pão\ncafé", "b:0-3", 1, 6)
        val bullets = two.toggleList(false)
        assertEquals("• pão\n• café", bullets.text)
        assertEquals("b:2-5", bullets.code())
        assertEquals("1. pão\n2. café", bullets.toggleList(true).text)
        assertEquals("pão\ncafé", bullets.toggleList(false).text)
        assertEquals("• ", text("").toggleList(false).text)

        fun enter(before: String) = text("$before\n").continueList().text
        assertEquals("• pão\n• ", enter("• pão"))
        assertEquals("9. pão\n10. ", enter("9. pão"))
        assertEquals("a\n", enter("a\n• "))
        assertEquals("pão\n", enter("pão"))
    }

    @Test
    fun listasEEtiquetas() {
        val items = listOf(CheckItem("a", true), CheckItem("b"), CheckItem("c", true), CheckItem("d"))
        assertEquals("bdac", items.doneLast().joinToString("") { it.text })
        assertEquals("casa\nTrabalho", joinLabels(listOf(" Trabalho ", "casa", "CASA", "")))
        assertEquals(listOf("casa", "Zoo"), listOf(Note(labels = "Zoo"), Note(labels = "casa\nZoo"), Note()).allLabels())
        assertEquals(listOf(Span(0, 1, "b")), parseSpans("b:0-1", 3))
    }
}
