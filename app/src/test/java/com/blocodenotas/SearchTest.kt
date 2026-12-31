package com.blocodenotas

import com.blocodenotas.data.Note
import com.blocodenotas.data.search
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {
    private val cafe = Note(id = 1, title = "Café", body = "Comprar pão de queijo")
    private val viagem = Note(id = 2, title = "Viagem", body = "Reservar hotel em São Paulo")
    private val notes = listOf(cafe, viagem)

    @Test
    fun ignoraAcentosEMaiusculas() {
        assertEquals(listOf(cafe), notes.search("CAFE"))
        assertEquals(listOf(viagem), notes.search("são"))
    }

    @Test
    fun exigeTodasAsPalavrasEmQualquerCampo() {
        assertEquals(listOf(viagem), notes.search("hotel viagem"))
        assertEquals(emptyList<Note>(), notes.search("hotel cafe"))
    }

    @Test
    fun pesquisaVaziaMantemTudo() = assertEquals(notes, notes.search("  "))
}
