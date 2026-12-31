package com.mochyy.mochymusic.ui.player.sonora

import com.mochyy.mochymusic.lyrics.WordTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SonoraTimingTest {
    @Test fun repeatedWordsUseSeparateSpans() {
        val line = requireNotNull(timedLine("go go", listOf(
            WordTimestamp("go", 1.0, 1.5), WordTimestamp("go", 2.0, 2.5),
        )))
        assertEquals(listOf(0..1, 3..4), line.wordSpans)
        assertEquals(4f, line.revealedChars(2250L), 0.001f)
        assertEquals(1f, line.revealedChars(1250L), 0.001f)
    }

    @Test fun heldSyllableKeepsItsOwnTiming() {
        val line = requireNotNull(timedLine("sunrise", listOf(
            WordTimestamp("sun", 0.0, 0.25), WordTimestamp("rise", 0.5, 2.5),
        ), syllables = true))
        assertEquals(1, line.words.size)
        assertEquals(3f, line.revealedChars(350L), 0.001f)
        assertEquals(5f, line.revealedChars(1500L), 0.001f)
    }

    @Test fun mismatchedAndInvalidTimestampsFallBack() {
        assertNull(timedLine("one", listOf(WordTimestamp("two", 0.0, 1.0))))
        assertNull(timedLine("one", listOf(WordTimestamp("one", 1.0, 0.5))))
        assertNull(timedLine("one", listOf(WordTimestamp("one", Double.NaN, 1.0))))
    }
}
