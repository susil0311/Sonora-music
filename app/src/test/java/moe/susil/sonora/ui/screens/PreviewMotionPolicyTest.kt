package moe.susil.sonora.ui.screens

import moe.susil.sonora.data.canvas.CanvasArtwork
import moe.susil.sonora.data.canvas.CanvasSource
import moe.susil.sonora.data.model.Song
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewMotionPolicyTest {
    @Test fun scoreOnlyPlaybackAndDeliberatePageChanges() {
        assertFalse(shouldScorePreview(true, true, true, false))
        assertFalse(shouldScorePreview(true, false, false, false))
        assertFalse(shouldScorePreview(false, false, false, true))
        assertTrue(shouldScorePreview(true, false, true, false))
        assertTrue(shouldScorePreview(true, false, false, true))
    }

    @Test fun respectsMotionAndMeteredPreferences() {
        assertTrue(previewMotionAllowed(true, false, false, false))
        assertFalse(previewMotionAllowed(false, false, false, true))
        assertFalse(previewMotionAllowed(true, true, false, true))
        assertFalse(previewMotionAllowed(true, false, true, false))
        assertTrue(previewMotionAllowed(true, false, true, true))
    }

    @Test fun videoFirstIsStableAndKeepsStillFallbacks() {
        val items = listOf("still1", "video1", "still2", "video2")
        val hasMotion: (String) -> Boolean = { it.startsWith("video") }
        org.junit.Assert.assertEquals(
            listOf("video1", "video2", "still1", "still2"),
            previewVideoOrder(items, true, hasMotion),
        )
        org.junit.Assert.assertEquals(items, previewVideoOrder(items, false, hasMotion))
        org.junit.Assert.assertEquals(listOf("still1"), previewVideoOrder(listOf("still1"), true, hasMotion))
    }

    @Test fun onlyShowsMatchingAndPermittedMotionArt() {
        val song = Song("song", "Track One", "Example Artist", null, albumName = "First Album")
        val canvas = CanvasArtwork("https://example.invalid/art.mp4", title = "Track One",
            artist = "Example Artist", album = "First Album", source = CanvasSource.APPLE)
        assertTrue(canvas.matchesPreview(song, spotifyDisabled = true))
        assertFalse(canvas.copy(album = "Other Album").matchesPreview(song, spotifyDisabled = false))
        assertFalse(canvas.copy(title = "Another Song").matchesPreview(song, spotifyDisabled = false))
        assertFalse(canvas.copy(source = CanvasSource.SPOTIFY).matchesPreview(song, spotifyDisabled = true))
    }
}
