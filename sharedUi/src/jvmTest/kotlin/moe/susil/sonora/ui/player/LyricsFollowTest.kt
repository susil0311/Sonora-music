package moe.susil.sonora.ui.player

import moe.susil.sonora.data.lyrics.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsFollowTest {

    @Test
    fun `only initial placement snaps while following and returning stay smooth`() {
        assertTrue(shouldSnapLyricsFollow(placed = false, resuming = false))
        assertFalse(shouldSnapLyricsFollow(placed = true, resuming = false))
        assertFalse(shouldSnapLyricsFollow(placed = false, resuming = true))
        assertFalse(shouldSnapLyricsFollow(placed = true, resuming = true))
    }

    @Test
    fun `reduced motion shortens essential lyric animation but never removes it`() {
        assertEquals(400, lyricFollowDuration(reduceMotion = false, normalMs = 400))
        assertEquals(240, lyricFollowDuration(reduceMotion = true, normalMs = 400))
        assertEquals(180, lyricFollowDuration(reduceMotion = true, normalMs = 180))
    }

    @Test
    fun `manual scroll pauses follow only for synced non-picking lyrics`() {
        val initial = LyricsFollowState(trackKey = "song-1")

        // Plain-text lyrics (not synced) never pause follow or trigger the button.
        assertEquals(initial, onLyricsManualScroll(initial, isSynced = false, picking = false))

        // Picking lyrics for share card already suppresses follow without the return button.
        assertEquals(initial, onLyricsManualScroll(initial, isSynced = true, picking = true))

        val paused = onLyricsManualScroll(initial, isSynced = true, picking = false)
        assertTrue(paused.pausedByUser)
        assertTrue(
            shouldShowBackToCurrentLine(
                pausedByUser = paused.pausedByUser,
                isSynced = true,
                picking = false,
                currentLine = 3,
                lineCount = 12,
            ),
        )
    }

    @Test
    fun `resuming follow clears pause and increments resume generation`() {
        val paused = LyricsFollowState(trackKey = "song-1", pausedByUser = true, resumeGeneration = 0)
        val resumed = onLyricsResumeFollow(paused)

        assertFalse(resumed.pausedByUser)
        assertEquals(1, resumed.resumeGeneration)
        assertFalse(
            shouldShowBackToCurrentLine(
                pausedByUser = resumed.pausedByUser,
                isSynced = true,
                picking = false,
                currentLine = 3,
                lineCount = 12,
            ),
        )
    }

    @Test
    fun `changing song resets paused follow state`() {
        val paused = LyricsFollowState(trackKey = "song-1", pausedByUser = true, resumeGeneration = 2)
        val sameTrack = onLyricsTrackChanged(paused, "song-1")
        assertTrue(sameTrack.pausedByUser)

        val nextTrack = onLyricsTrackChanged(paused, "song-2")
        assertEquals("song-2", nextTrack.trackKey)
        assertFalse(nextTrack.pausedByUser)
        assertEquals(0, nextTrack.resumeGeneration)
    }

    @Test
    fun `back to current line is hidden when picking, untimed, or without active line`() {
        assertFalse(shouldShowBackToCurrentLine(pausedByUser = true, isSynced = false, picking = false, currentLine = 0, lineCount = 5))
        assertFalse(shouldShowBackToCurrentLine(pausedByUser = true, isSynced = true, picking = true, currentLine = 2, lineCount = 5))
        assertFalse(shouldShowBackToCurrentLine(pausedByUser = true, isSynced = true, picking = false, currentLine = -1, lineCount = 5))
        assertFalse(shouldShowBackToCurrentLine(pausedByUser = true, isSynced = true, picking = false, currentLine = 5, lineCount = 5))
    }

    @Test
    fun `classifies loading, empty, plain-text, and synced lyrics`() {
        assertEquals(LyricsPanelMode.LOADING, classifyLyricsPanelMode(emptyList(), looking = true))
        assertEquals(LyricsPanelMode.EMPTY, classifyLyricsPanelMode(emptyList(), looking = false))

        val plain = listOf(
            LyricLine(timeMs = 0L, text = "First line"),
            LyricLine(timeMs = 0L, text = "Second line"),
        )
        assertEquals(LyricsPanelMode.PLAIN_TEXT, classifyLyricsPanelMode(plain, looking = false))

        val synced = listOf(
            LyricLine(timeMs = 0L, text = "First line"),
            LyricLine(timeMs = 2400L, text = "Second line"),
        )
        assertEquals(LyricsPanelMode.SYNCED, classifyLyricsPanelMode(synced, looking = false))

        val singleLineAtZero = listOf(LyricLine(timeMs = 0L, text = "Only line"))
        assertEquals(LyricsPanelMode.SYNCED, classifyLyricsPanelMode(singleLineAtZero, looking = false))
    }
}
