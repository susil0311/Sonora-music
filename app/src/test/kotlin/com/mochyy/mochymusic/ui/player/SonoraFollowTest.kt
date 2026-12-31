package com.mochyy.mochymusic.ui.player

import com.mochyy.mochymusic.lyrics.LyricsEntry
import org.junit.Assert.*
import org.junit.Test

class SonoraFollowTest {
    @Test fun distinguishIntroAndOutro() {
        val lines = listOf(LyricsEntry(2000L, "First"), LyricsEntry(5000L, "Second"))
        assertEquals(-1, sonoraSungIndex(lines, 1999L))
        assertEquals(0, sonoraSungIndex(lines, 2000L))
        assertEquals(1, sonoraSungIndex(lines, 5000L))
        assertEquals(lines.size, sonoraSungIndex(lines, 60000L))
        assertTrue(returnLyricsToStart(-1, lines.size, false))
        assertFalse(returnLyricsToStart(lines.size, lines.size, false))
        assertFalse(returnLyricsToStart(-1, 0, false))
        assertFalse(returnLyricsToStart(-1, lines.size, true))
    }
}
