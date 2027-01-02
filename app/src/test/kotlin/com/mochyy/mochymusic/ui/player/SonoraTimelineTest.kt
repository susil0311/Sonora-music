package com.mochyy.mochymusic.ui.player

import com.mochyy.mochymusic.lyrics.LyricsEntry
import com.mochyy.mochymusic.lyrics.WordTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SonoraTimelineTest {
    private fun voice(start: Long, end: Double) =
        LyricsEntry(start, "a", listOf(WordTimestamp("a", start / 1000.0, end)))

    @Test fun shortRepliesDoNotCutOffTheLead() {
        val timeline = SonoraTimeline(listOf(voice(1000, 8.0), voice(2000, 3.0), voice(4000, 5.0)))
        assertEquals(-1, timeline.current(999))
        assertEquals(0, timeline.anchor(4500))
        assertTrue(timeline.finished(1, 4500))
        assertEquals(8000L, timeline.endThrough(2))
        assertEquals(0, timeline.anchor(7500))
        assertEquals(3, timeline.current(8000))
        assertEquals(0, timeline.anchor(2500))
    }

    @Test fun sameTimeLinesStayTogetherUntilNextTimestamp() {
        val timeline = SonoraTimeline(listOf(LyricsEntry(1000, "a"), LyricsEntry(1000, "b"), LyricsEntry(3000, "c")))
        assertEquals(1, timeline.current(1000))
        assertEquals(0, timeline.anchor(2999))
        assertEquals(2, timeline.anchor(3000))
        assertEquals(-1, SonoraTimeline(emptyList()).current(0))
    }

    @Test fun backingFollowsTheCurrentSampleAfterAJump() {
        assertEquals(0f, backingReveal(750, 1.0, 2.0), 0.001f)
        assertEquals(1f, backingReveal(1150, 1.0, 2.0), 0.001f)
        assertEquals(0.5f, backingReveal(2225, 1.0, 2.0), 0.001f)
        assertEquals(0f, backingReveal(3000, 1.0, 2.0), 0.001f)
        assertEquals(1f, backingReveal(1400, 1.0, 2.0), 0.001f)
    }
}
