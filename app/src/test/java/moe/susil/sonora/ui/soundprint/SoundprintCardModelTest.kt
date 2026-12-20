package moe.susil.sonora.ui.soundprint

import moe.susil.sonora.data.stats.RankedEntry
import moe.susil.sonora.data.stats.ReplayPeriod
import moe.susil.sonora.data.stats.ReplaySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import moe.susil.sonora.ui.onboarding.soundprintSamples

class SoundprintCardModelTest {
    private fun summary(ms: Long = 125_000L, plays: Int = 4): ReplaySummary = ReplaySummary(
        period = ReplayPeriod.ALL_TIME,
        label = "All time",
        totalMs = ms,
        totalPlays = plays,
        songs = emptyList(),
        artists = listOf(RankedEntry("Top artist", null, null, null, ms, plays)),
        albums = emptyList(),
        genres = emptyList(),
        hourOfDay = List(24) { 0L },
        busiestDay = null,
        busiestDayMs = 0L,
        distinctSongs = 0,
        distinctArtists = 1,
        distinctAlbums = 0,
        since = null,
    )

    @Test
    fun usesTheSameTrimmedListenerIdentityAsOnboarding() {
        val profile = soundprintCardModel("  Susil  ", "Guest listener", summary(), true)
        assertEquals("Susil", profile.displayName)
        assertEquals("Susil", profile.waveformSeed)
        val stats = requireNotNull(profile.stats)
        assertEquals("Top artist", stats.topArtist)
        assertEquals(2L, stats.minutesListened)
        assertEquals(4, stats.totalPlays)
    }

    @Test
    fun hiddenStatsAreAbsentFromTheModel() {
        val profile = soundprintCardModel("Susil", "Guest listener", summary(), false)
        assertNull(profile.stats)
        assertEquals(soundprintSamples("Susil"), profile.waveform)
        assertEquals(soundprintCardModel("Susil", "Guest listener", null, false), profile)
    }

    @Test
    fun noRecordedHistoryStillProducesANameBasedIdentity() {
        val guest = soundprintCardModel("", "Guest listener", summary(0L, 0), true)
        assertEquals("Guest listener", guest.displayName)
        assertEquals("Sonora", guest.waveformSeed)
        assertNull(guest.stats)
        assertNull(soundprintCardModel("Susil", "Guest listener", null, true).stats)
    }

    @Test
    fun subMinuteListeningIsNotMisrepresentedAsZero() {
        val profile = soundprintCardModel("Susil", "Guest listener", summary(25_000L, 0), true)
        assertTrue(profile.stats?.hasPartialMinute == true)
    }

    private fun entry(title: String, ms: Long = 60_000L, plays: Int = 1) =
        RankedEntry(title, null, null, null, ms, plays)

    @Test
    fun waveformChangesWithListeningTasteButNotArtistMetadata() {
        val first = summary().copy(artists = listOf(entry("A R Rahman"), entry("Yuvan", 30_000L)))
        val second = first.copy(artists = listOf(entry("Anirudh"), entry("Yuvan", 30_000L)))
        val a = soundprintCardModel("Susil", "Guest listener", first, true)
        val b = soundprintCardModel("Susil", "Guest listener", second, true)
        assertNotEquals(a.waveform, b.waveform)
        assertNotEquals(soundprintSamples("Susil"), a.waveform)
        assertEquals(a.waveform, soundprintCardModel("Susil", "Guest listener", first, true).waveform)
        val artworkChanged = first.copy(artists = first.artists.map {
            it.copy(artworkUrl = "different", browseId = "different")
        })
        assertEquals(a.waveform, soundprintCardModel("Susil", "Guest listener", artworkChanged, true).waveform)
        assertTrue(a.waveform.all { it in 0f..1f })
    }

    @Test
    fun proportionalListeningTimeDoesNotReseedWaveform() {
        val first = summary().copy(artists = listOf(entry("Artist A"), entry("Artist B", 30_000L)))
        val second = first.copy(artists = first.artists.map { it.copy(ms = it.ms * 2, plays = it.plays * 2) })
        val a = soundprintCardModel("Susil", "Guest listener", first, true)
        val b = soundprintCardModel("Susil", "Guest listener", second, true)
        assertEquals(a.waveform.size, b.waveform.size)
        assertTrue(a.waveform.zip(b.waveform).all { (x, y) -> kotlin.math.abs(x - y) < 0.00001f })
    }

    @Test
    fun genrePreferenceAndPrivacyControlBothLabelsAndShape() {
        val first = summary().copy(genres = listOf(entry("Film music")))
        val second = first.copy(genres = listOf(entry("Indie rock")))
        val disabled = soundprintCardModel("Susil", "Guest listener", first, true, false)
        assertNull(disabled.stats?.topGenre)
        assertEquals(disabled, soundprintCardModel("Susil", "Guest listener", second, true, false))
        val enabled = soundprintCardModel("Susil", "Guest listener", first, true, true)
        assertEquals("Film music", enabled.stats?.topGenre)
        assertNotEquals(enabled.waveform, disabled.waveform)
        val privateCard = soundprintCardModel("Susil", "Guest listener", first, false, true)
        assertNull(privateCard.stats)
        assertEquals(soundprintSamples("Susil"), privateCard.waveform)
    }

    @Test
    fun selectedReplayPeriodIsPartOfExportedStats() {
        val week = summary().copy(period = ReplayPeriod.THIS_WEEK, label = "This week")
        val profile = soundprintCardModel("Susil", "Guest listener", week, true)
        assertEquals(ReplayPeriod.THIS_WEEK, profile.stats?.period)
    }

    @Test
    fun playCountsCanShapeTheWaveformWhenTimeIsNotRecorded() {
        val plays = summary(0L, 2).copy(artists = listOf(entry("Artist A", 0L, 2)))
        val profile = soundprintCardModel("Susil", "Guest listener", plays, true)
        assertNotEquals(soundprintSamples("Susil"), profile.waveform)
        assertEquals(2, profile.stats?.totalPlays)
    }
}
