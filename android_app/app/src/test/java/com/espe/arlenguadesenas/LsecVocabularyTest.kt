package com.espe.arlenguadesenas

import com.espe.arlenguadesenas.domain.model.LsecVocabulary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LsecVocabularyTest {

    @Test
    fun findIgnoresAccentsCaseAndPunctuation() {
        assertEquals("¿CÓMO ESTÁS?", LsecVocabulary.find("como estas")?.gloss)
        assertEquals("BUENOS DÍAS", LsecVocabulary.find("BUENOS DIAS")?.gloss)
        assertEquals("SÍ", LsecVocabulary.find("si")?.gloss)
    }

    @Test
    fun findUsesExactMatchNotSubstrings() {
        assertNull(LsecVocabulary.find("sirena"))
        assertNull(LsecVocabulary.find("conocer"))
    }

    @Test
    fun translateKeepsKnownSignsInOrderAndReportsUnknownWords() {
        val result = LsecVocabulary.translate("Hola, me llamo Denise")
        assertEquals(listOf("HOLA"), result.signs.map { it.gloss })
        assertEquals(listOf("llamo", "denise"), result.unknownWords)
    }

    @Test
    fun translatePrefersLongestExpression() {
        val result = LsecVocabulary.translate("De nada, muchas gracias")
        assertEquals(listOf("DE NADA", "GRACIAS"), result.signs.map { it.gloss })
    }

    @Test
    fun translateEmptyTextGivesNothing() {
        val result = LsecVocabulary.translate("   ")
        assertEquals(0, result.signs.size)
        assertEquals(0, result.unknownWords.size)
    }
}
