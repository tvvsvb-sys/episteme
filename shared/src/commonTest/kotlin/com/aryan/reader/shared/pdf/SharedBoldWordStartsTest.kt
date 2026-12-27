package com.aryan.reader.shared.pdf

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SharedBoldWordStartsTest {
    private fun bold(text: String, amount: Float = SharedBoldWordStarts.DEFAULT_AMOUNT) =
        boldWordStartRanges(text, amount).map { text.substring(it) }

    @Test
    fun `the start of each word is bold`() {
        assertEquals(listOf("L", "par", "ital"), bold("Le parole italiane"))
        assertEquals(listOf("pa", "ital"), bold("parla, italiane!"))
    }

    @Test
    fun `one letter is always bold and one always plain`() {
        for (length in 2..20) for (amount in listOf(0f, 0.2f, 0.5f, 0.8f, 1f)) {
            assertTrue(boldLetterCount(length, amount) in 1 until length)
        }
    }

    @Test
    fun `single letters numbers and signs stay as they are`() {
        assertEquals(emptyList(), bold("a 12 345 - ! e"))
    }

    @Test
    fun `accents and apostrophes belong to the word`() {
        assertEquals(1, bold("perché").size)
        assertEquals(1, bold("l\u2019amico").size)
        assertEquals(1, bold("citta\u0300").size)
    }

    @Test
    fun `scripts without spaces are left alone`() {
        assertEquals(emptyList(), bold("\u4F60\u597D\u4E16\u754C"))
        assertEquals(emptyList(), bold("\u0E2A\u0E27\u0E31\u0E2A"))
    }

    @Test
    fun `unknown strengths fall back to medium`() {
        assertEquals(SharedBoldStrength.MEDIUM, SharedBoldStrength.fromId(null))
        SharedBoldStrength.entries.forEach { assertEquals(it, SharedBoldStrength.fromId(it.id)) }
    }
}
