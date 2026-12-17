package org.freeperiod.app.summary

import kotlin.test.Test
import kotlin.test.assertEquals

class TextSplitTest {
    /** 10 points per line; a line holds 10 characters, line breaks start new lines. */
    private fun height(text: String): Double = text.split('\n').sumOf { maxOf(1, (it.length + 9) / 10) } * 10.0

    @Test
    fun textThatFitsIsTakenWhole() {
        assertEquals(10, fittingLength("short\nnote", 20.0, splitWords = false, ::height))
    }

    @Test
    fun aHundredLineNoteIsCutAtALineBreakAndEveryLineEndsUpInSomePiece() {
        val note = (1..100).joinToString("\n") { "line $it" }
        val pieces = mutableListOf<String>()
        var rest = note
        while (rest.isNotEmpty()) {
            val length = fittingLength(rest, 300.0, splitWords = true, ::height)
            pieces += rest.substring(0, length).trimEnd()
            rest = rest.substring(length).trimStart()
        }
        assertEquals(4, pieces.size)
        pieces.forEach { assertEquals(true, height(it) <= 300.0) }
        assertEquals(note, pieces.joinToString("\n"))
    }

    @Test
    fun aWordIsSplitOnlyOnAFreshPage() {
        val word = "x".repeat(50)
        assertEquals(0, fittingLength(word, 20.0, splitWords = false, ::height))
        assertEquals(20, fittingLength(word, 20.0, splitWords = true, ::height))
        assertEquals(1, fittingLength(word, 5.0, splitWords = true, ::height))
    }
}
