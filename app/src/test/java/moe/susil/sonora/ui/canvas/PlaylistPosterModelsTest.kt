package moe.susil.sonora.ui.canvas

import moe.susil.sonora.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistPosterModelsTest {

    private fun sampleSong(index: Int, duration: String? = "3:20") = Song(
        videoId = "vid_$index",
        title = "Track $index",
        artist = "Artist $index",
        thumbnailUrl = null,
        durationText = duration,
    )

    @Test
    fun configDefaultsAndJsonRoundTrip() {
        val defaults = PlaylistPosterConfig()
        assertEquals(PlaylistPosterStyle.CINEMATIC, defaults.style)
        assertEquals(PlaylistPosterRatio.PORTRAIT, defaults.ratio)
        assertEquals(PlaylistColorMode.ARTWORK, defaults.colorMode)
        assertEquals(PosterTrackCountMode.AUTO, defaults.trackCountMode)
        assertEquals(PosterExportFormat.PNG, defaults.exportFormat)
        assertTrue(defaults.visibility.showDescription)
        assertTrue(defaults.visibility.showArtwork)
        assertTrue(!defaults.visibility.showQrCode)

        val custom = defaults.copy(
            style = PlaylistPosterStyle.RETRO_VINYL,
            ratio = PlaylistPosterRatio.LANDSCAPE,
            colorMode = PlaylistColorMode.CUSTOM,
            customColorArgb = 0x123456, // missing alpha -> normalized to opaque
            trackCountMode = PosterTrackCountMode.COUNT_8,
            exportFormat = PosterExportFormat.JPEG,
            visibility = defaults.visibility.copy(showQrCode = true, showDescription = false),
        )
        val encoded = custom.toJson()
        val decoded = PlaylistPosterConfig.fromJson(encoded)
        assertEquals(custom.validated(), decoded)
        assertEquals(0xFF123456.toInt(), decoded.customColorArgb)
    }

    @Test
    fun invalidOrCorruptConfigJsonFallsBackSafely() {
        assertEquals(PlaylistPosterConfig(), PlaylistPosterConfig.fromJson(null))
        assertEquals(PlaylistPosterConfig(), PlaylistPosterConfig.fromJson(""))
        assertEquals(PlaylistPosterConfig(), PlaylistPosterConfig.fromJson("{not-valid-json"))
    }

    @Test
    fun shareLinkResolverRespectsPrivacyAndSources() {
        assertEquals(
            ShareLinkAvailability.Available("https://music.youtube.com/playlist?list=PL123abc"),
            ShareableLinkResolver.resolve("VLPL123abc", "Playlist • Public • 12 songs"),
        )
        assertEquals(
            ShareLinkAvailability.Available("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"),
            ShareableLinkResolver.resolve("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", "Spotify"),
        )
        assertEquals(
            ShareLinkAvailability.Unavailable(QrUnavailableReason.PRIVATE),
            ShareableLinkResolver.resolve("VLPLsecret", "Playlist • Private • 8 songs"),
        )
        assertEquals(
            ShareLinkAvailability.Unavailable(QrUnavailableReason.LOCAL),
            ShareableLinkResolver.resolve("local:dir:/Music", "Folder"),
        )
        assertEquals(
            ShareLinkAvailability.Unavailable(QrUnavailableReason.PERSONAL_LIBRARY),
            ShareableLinkResolver.resolve("LM", "Your likes"),
        )
    }

    @Test
    fun shareLinksRejectMalformedOrNonPlaylistIds() {
        val unavailable = ShareLinkAvailability.Unavailable(QrUnavailableReason.NO_LINK)
        assertEquals(unavailable, ShareableLinkResolver.resolve("VLPLabc&foo=bar", null))
        assertEquals(unavailable, ShareableLinkResolver.resolve("MPREb_123", null))
        assertEquals(unavailable, ShareableLinkResolver.resolve("spotify:playlist:bad/id", null))
    }

    @Test
    fun sharedImagesAreRetainedForReceivingApps() {
        val day = 86_400_000L
        val now = day * 10
        val name = "sonora_canvas_Sonora_Mix.png"
        assertTrue(!PlaylistPosterExportManager.isExpiredShare(name, now - 1, now))
        assertTrue(!PlaylistPosterExportManager.isExpiredShare(name, now - day + 1, now))
        assertTrue(PlaylistPosterExportManager.isExpiredShare(name, now - day, now))
        assertTrue(!PlaylistPosterExportManager.isExpiredShare("other.png", now - day, now))
    }

    @Test
    fun artworkCandidatesAreBoundedAndRespectSettings() {
        val tracks = (0 until 1000).map(::sampleSongForArtwork)
        val config = PlaylistPosterConfig()
        assertEquals(tracks.take(config.ratio.maxAutoTracks), config.artworkCandidates(tracks))
        assertEquals(tracks.take(10), config.copy(trackCountMode = PosterTrackCountMode.COUNT_10).artworkCandidates(tracks))
        assertEquals(tracks.take(32), config.copy(trackCountMode = PosterTrackCountMode.CUSTOM).artworkCandidates(tracks))
        assertTrue(config.copy(visibility = config.visibility.copy(showTrackThumbnails = false)).artworkCandidates(tracks).isEmpty())
    }

    private fun sampleSongForArtwork(index: Int) = sampleSong(index)

    @Test
    fun remainingTrackCountCalculationIsAccurate() {
        assertEquals(94, calculateRemainingTrackCount(totalTracks = 100, displayedTracks = 6))
        assertEquals(0, calculateRemainingTrackCount(totalTracks = 4, displayedTracks = 4))
        assertEquals(0, calculateRemainingTrackCount(totalTracks = 4, displayedTracks = 6))
        assertEquals(0, calculateRemainingTrackCount(totalTracks = 0, displayedTracks = 0))
    }

    @Test
    fun accurateDurationOnlyComputedWhenCompleteAndAllTracksHaveDurations() {
        val complete = PlaylistPosterData(
            browseId = "VLPL1",
            title = "Complete Mix",
            author = "Susil",
            description = null,
            coverUrl = null,
            trackCount = 3,
            countIsComplete = true,
            tracks = listOf(sampleSong(1, "3:00"), sampleSong(2, "4:30"), sampleSong(3, "2:30")),
        )
        assertEquals(600_000L, complete.accurateDurationMillis())

        val incompleteCount = complete.copy(countIsComplete = false)
        assertNull(incompleteCount.accurateDurationMillis())

        val missingOneDuration = complete.copy(
            tracks = listOf(sampleSong(1, "3:00"), sampleSong(2, null), sampleSong(3, "2:30")),
        )
        assertNull(missingOneDuration.accurateDurationMillis())
    }

    @Test
    fun sanitizedFilenameHandlesUnicodeAndSpecialChars() {
        val ts = 1_765_000_000_000L
        val normal = sanitizedPosterFilename("Late Night / Chill Mix", PosterExportFormat.PNG, ts)
        assertTrue(normal.startsWith("Sonora_Late_Night_Chill_Mix_"))
        assertTrue(normal.endsWith(".png"))

        val tamilOnly = sanitizedPosterFilename("இளையராஜா ஹிட்ஸ்", PosterExportFormat.JPEG, ts)
        assertTrue(tamilOnly.startsWith("Sonora_இளையராஜா_ஹிட்ஸ்_"))
        assertTrue(tamilOnly.endsWith(".jpg"))
    }
}
