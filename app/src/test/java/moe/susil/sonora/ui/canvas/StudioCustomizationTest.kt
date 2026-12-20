package moe.susil.sonora.ui.canvas

import moe.susil.sonora.ui.player.LyricsCardOverflowException
import moe.susil.sonora.ui.player.requireLyricsCardFit
import org.junit.Assert.assertEquals
import org.junit.Test

class StudioCustomizationTest {
    @Test
    fun autoUsesActualVisibleCount() {
        assertEquals(4, requestedTrackCount(PlaylistPosterConfig(), 20, 4))
    }

    @Test
    fun fixedCountNeverRequestsMoreThanPlaylistContains() {
        val cfg = PlaylistPosterConfig(trackCountMode = PosterTrackCountMode.COUNT_10)
        assertEquals(3, requestedTrackCount(cfg, 3, 2))
    }

    @Test
    fun customSelectionRetainsRequestedCountForOverflowCheck() {
        val cfg = PlaylistPosterConfig(trackCountMode = PosterTrackCountMode.CUSTOM)
        assertEquals(9, requestedTrackCount(cfg, 9, 4))
        assertEquals(0, requestedTrackCount(cfg.copy(visibility = cfg.visibility.copy(showTracklist = false)), 9, 0))
    }

    @Test
    fun lyricsFitAllowsPixelRounding() {
        requireLyricsCardFit(400.1f, 400f)
    }

    @Test(expected = LyricsCardOverflowException::class)
    fun lyricsFitRejectsClipping() {
        requireLyricsCardFit(401f, 400f)
    }
}
