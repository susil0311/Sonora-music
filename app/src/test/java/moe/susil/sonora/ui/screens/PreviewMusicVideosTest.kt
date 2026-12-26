package moe.susil.sonora.ui.screens

import kotlinx.coroutines.runBlocking
import moe.susil.sonora.data.model.Song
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

    @Test fun existingVideoSearchMetadataMatchesSelectedVideoByExactId() = runBlocking {
        val song = Song("audioId0001", "Track One", "Example Artist", null)
        val video = Song("videoId0001", "Track One (Official Video)", "Example Artist", null, isVideo = true)
        val selected = file("videoId0001.mp4")
        val wrong = file("videoId0002.mp4", 2)
        assertEquals(selected, resolvePreviewMusicVideo(listOf(wrong, selected), song) { video })
        assertNull(resolvePreviewMusicVideo(listOf(selected), song) { video.copy(title = "Track One (Karaoke)") })
        assertNull(resolvePreviewMusicVideo(listOf(selected), song) { video.copy(artist = "Other Artist") })
        assertNull(resolvePreviewMusicVideo(listOf(selected), song) { video.copy(isVideo = false) })
        assertNull(resolvePreviewMusicVideo(listOf(wrong), song) { video })
        assertEquals(selected, resolvePreviewMusicVideo(listOf(selected), video) { null })
        assertNull(matchPreviewMusicVideoId(listOf(selected, selected.copy(uri = "content://example.invalid/2")), video.videoId))
        assertNull(matchPreviewMusicVideoId(listOf(selected.copy(uri = "https://example.invalid/video.mp4")), video.videoId))
    }

    @Test fun skipsLookupWhenNoSelectedVideoCouldBeMatched() = runBlocking {
        val song = Song("audioId0001", "Track One", "Example Artist", null)
        var lookups = 0
        val lookup: suspend (Song) -> Song? = { lookups++; null }
        assertNull(resolvePreviewMusicVideo(emptyList(), song, lookup))
        val direct = file("Example Artist - Track One.mp4")
        assertEquals(direct, resolvePreviewMusicVideo(listOf(direct), song, lookup))
        assertNull(resolvePreviewMusicVideo(listOf(file("Unrelated.mp4")), song, lookup))
        assertEquals(0, lookups)
    }

    @Test fun onlyAcceptsAuthorizedDocumentUriAndSupportedVideoExtension() {
        val remote = PreviewMusicVideoFile("https://example.invalid/video.mp4", "Artist - Song.mp4")
        assertNull(matchPreviewMusicVideo(listOf(remote), "Song", "Artist"))
        assertNull(matchPreviewMusicVideo(listOf(file("Artist - Song.mp3")), "Song", "Artist"))
        val reversed = file("Song - Artist.webm")
        assertEquals(reversed, matchPreviewMusicVideo(listOf(reversed), "Song", "Artist"))
    }
}
