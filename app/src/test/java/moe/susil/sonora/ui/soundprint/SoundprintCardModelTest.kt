package moe.susil.sonora.ui.soundprint

import moe.susil.sonora.data.stats.RankedEntry
import moe.susil.sonora.data.stats.ReplayPeriod
import moe.susil.sonora.data.stats.ReplaySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
