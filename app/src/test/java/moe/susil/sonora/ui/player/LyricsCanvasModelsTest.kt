package moe.susil.sonora.ui.player

import moe.susil.sonora.data.model.Song
import moe.susil.sonora.ui.canvas.PlaylistColorMode
import moe.susil.sonora.ui.canvas.PlaylistPosterStyle
import moe.susil.sonora.ui.canvas.PosterExportFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsCanvasModelsTest {

    @Test
    fun configDefaultsAndJsonRoundTrip() {
        val defaults = LyricsCardConfig()
        assertEquals(LyricsCardStyle.AMBIENT, defaults.style)
        assertEquals(LyricsCardRatio.STORY, defaults.ratio)
        assertEquals(PlaylistColorMode.ARTWORK, defaults.colorMode)
        assertEquals(LyricsTextAlignment.LEFT, defaults.alignment)
        assertEquals(PosterExportFormat.PNG, defaults.exportFormat)
        assertTrue(defaults.visibility.showArtwork)
        assertTrue(defaults.visibility.showTranslation)
        assertTrue(!defaults.visibility.showQrCode)

        val custom = defaults.copy(
            style = LyricsCardStyle.LINER_NOTES,
            ratio = LyricsCardRatio.PORTRAIT,
            colorMode = PlaylistColorMode.CUSTOM,
            customColorArgb = 0x224466,
            alignment = LyricsTextAlignment.CENTERED,
            exportFormat = PosterExportFormat.JPEG,
            visibility = defaults.visibility.copy(showAlbum = true, showQrCode = true, showTranslation = false),
        )
        val roundTrip = LyricsCardConfig.fromJson(custom.toJson())
        assertEquals(custom.validated(), roundTrip)
        assertEquals(0xFF224466.toInt(), roundTrip.customColorArgb)
    }

    @Test
    fun invalidJsonFallsBackSafely() {
        val fallbackOff = LyricsCardConfig.fromJson("{bad", fallbackLogoVisible = false)
        assertEquals(false, fallbackOff.visibility.showSonoraLogo)
        assertEquals(LyricsCardStyle.AMBIENT, fallbackOff.style)
    }

    @Test
    fun styleMapsToMatchingSonoraCanvasStyle() {
        assertEquals(PlaylistPosterStyle.CINEMATIC, LyricsCardStyle.AMBIENT.toPosterStyle())
        assertEquals(PlaylistPosterStyle.MINIMAL, LyricsCardStyle.EDITORIAL.toPosterStyle())
        assertEquals(PlaylistPosterStyle.LIQUID_GLASS, LyricsCardStyle.LIQUID_GLASS.toPosterStyle())
        assertEquals(PlaylistPosterStyle.RETRO_VINYL, LyricsCardStyle.LINER_NOTES.toPosterStyle())
    }

    @Test
    fun trackShareLinkResolverGuardsLocalAndAddonTracks() {
        val youtube = Song(videoId = "dQw4w9WgXcQ", title = "Song", artist = "Artist", thumbnailUrl = null)
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", ShareableTrackLinkResolver.resolve(youtube))

        val local = Song(videoId = "content://media/external/audio/123", title = "Local", artist = "A", thumbnailUrl = null)
        assertNull(ShareableTrackLinkResolver.resolve(local))

        val fileTrack = Song(videoId = "file:///storage/song.flac", title = "File", artist = "A", thumbnailUrl = null)
        assertNull(ShareableTrackLinkResolver.resolve(fileTrack))
        assertNull(ShareableTrackLinkResolver.resolve(youtube.copy(videoId = "fake&v=bad")))
        assertNull(ShareableTrackLinkResolver.resolve(youtube.copy(videoId = "not-a-track-id")))
    }
}
