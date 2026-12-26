package moe.susil.sonora.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreviewMusicVideosTest {
    private fun file(name: String, id: Int = 1) = PreviewMusicVideoFile("content://example.invalid/video/$id", name)

    @Test fun visualFallbackKeepsCanvasFirstAndStillArtLast() {
        assertEquals("canvas", previewVisualChoice("canvas", "video", true, false))
        assertNull(previewVisualChoice(null, "video", false, false))
        assertEquals("video", previewVisualChoice(null, "video", true, false))
        assertEquals("video", previewVisualChoice("canvas", "video", true, true))
        assertNull(previewVisualChoice<String>(null, null, true, false))
    }

    @Test fun exactTitleAndArtistRequiredAndOfficialLabelAllowed() {
        val video = file("Example Artist - Track One (Official Music Video).mp4")
        assertEquals(video, matchPreviewMusicVideo(listOf(video), "Track One", "Example Artist"))
        assertNull(matchPreviewMusicVideo(listOf(video), "Track Two", "Example Artist"))
        assertNull(matchPreviewMusicVideo(listOf(video), "Track One", "Other Artist"))
        assertNull(matchPreviewMusicVideo(listOf(file("Track One.mp4")), "Track One", "Example Artist"))
    }

    @Test fun doesNotReplaceOriginalWithDifferentVersion() {
        val karaoke = file("Example Artist - Track One (Karaoke).mp4")
        val instrumental = file("Example Artist - Track One (Instrumental).mp4", 2)
        assertNull(matchPreviewMusicVideo(listOf(karaoke, instrumental), "Track One", "Example Artist"))
        assertEquals(karaoke, matchPreviewMusicVideo(listOf(karaoke), "Track One (Karaoke)", "Example Artist"))
    }

    @Test fun preservesTamilAndRejectsAmbiguousMatches() {
        val video = file("கலைஞர் - பாடல்.mp4")
        assertEquals(video, matchPreviewMusicVideo(listOf(video), "பாடல்", "கலைஞர்"))
        assertNull(matchPreviewMusicVideo(listOf(video), "வேறு", "கலைஞர்"))
        assertNull(matchPreviewMusicVideo(listOf(video, video.copy(uri = "content://example.invalid/2")), "பாடல்", "கலைஞர்"))
    }

    @Test fun onlyAcceptsAuthorizedDocumentUriAndSupportedVideoExtension() {
        val remote = PreviewMusicVideoFile("https://example.invalid/video.mp4", "Artist - Song.mp4")
        assertNull(matchPreviewMusicVideo(listOf(remote), "Song", "Artist"))
        assertNull(matchPreviewMusicVideo(listOf(file("Artist - Song.mp3")), "Song", "Artist"))
        val reversed = file("Song - Artist.webm")
        assertEquals(reversed, matchPreviewMusicVideo(listOf(reversed), "Song", "Artist"))
    }
}
