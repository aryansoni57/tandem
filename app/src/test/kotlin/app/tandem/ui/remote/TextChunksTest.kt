// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextChunksTest {
    @Test
    fun shortTextIsOnePiece() {
        assertEquals(listOf("hello world"), TextChunks.split("hello world", 120))
    }

    @Test
    fun piecesJoinBackToTheOriginalAndStayInTheLimit() {
        val text = "the quick brown fox jumps over the lazy dog ".repeat(10).trim()
        val pieces = TextChunks.split(text, 50)
        assertEquals(text, pieces.joinToString(""))
        assertTrue(pieces.all { it.length <= 50 })
        assertTrue(pieces.size > 1)
    }

    @Test
    fun aWordLongerThanTheLimitIsCut() {
        val pieces = TextChunks.split("a" + "b".repeat(25) + " c", 10)
        assertEquals("a" + "b".repeat(25) + " c", pieces.joinToString(""))
        assertTrue(pieces.all { it.length <= 10 })
    }

    @Test
    fun emptyTextGivesNoPieces() {
        assertTrue(TextChunks.split("").isEmpty())
    }

    @Test
    fun nonAsciiTextIsKept() {
        assertEquals(listOf("café 日本語"), TextChunks.split("café 日本語"))
    }
}
