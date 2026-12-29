package moe.susil.sonora.ui

import moe.susil.sonora.data.model.SearchResult
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.ui.components.trackSwipeDirection
import org.junit.Assert.*
import org.junit.Test

class DiscoveryRankingTest {
    @Test fun exactSongMovesAheadOfPartialMatches() {
        val exact = SearchResult.Track(Song("a", "Pachai Nirame", "Singer", null))
        val remix = SearchResult.Track(Song("b", "Pachai Nirame remix", "Singer", null))
        assertEquals(listOf(exact, remix), discoveryRows("pachai nirame", listOf(remix, exact), emptyList()))
    }

    @Test fun crossScriptTitlesAndArtistPunctuation() {
        val match = moe.susil.sonora.data.model.MusicSearch("Pachai Nirame")
        assertTrue(match.exact("பச்சை நிறமே"))
        assertTrue(match.matches("பச்சை நிறமே Singer"))
        assertFalse(match.exact("Pachai Nirame remix"))
        assertTrue(moe.susil.sonora.data.model.MusicSearch("AR Rahman").exact("A. R. Rahman"))
    }

    @Test fun discoveryHonoursIntentAndDeduplicates() {
        val song = SearchResult.Track(Song("a", "Title", "Band", null))
        val remix = SearchResult.Track(Song("b", "Title remix", "DJ", null, isVideo = true))
        assertEquals(listOf(remix, song), discoveryRows("title remixes", listOf(song), listOf(remix, remix)))
        assertEquals(listOf(song, remix), discoveryRows("title", listOf(song, remix), listOf(remix)))
        assertTrue(wantsVideos("தமிழ் lo-fi"))
        assertFalse(wantsVideos("delivery"))
    }
    @Test fun swipeRequiresIntentAndCanReverse() {
        assertEquals(0, trackSwipeDirection(8f, 900f, 64f))
        assertEquals(0, trackSwipeDirection(-80f, 400f, 64f))
        assertEquals(-1, trackSwipeDirection(-30f, -900f, 64f))
        assertEquals(1, trackSwipeDirection(72f, 0f, 64f))
    }
}
