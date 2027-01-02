package com.mochyy.mochymusic.playback

import androidx.media3.common.Player
import com.mochyy.mochymusic.utils.SongVersions
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPolicyTest {
    @Test fun stalledBufferRequiresContinuousLackOfProgress() {
        val monitor = BufferProgress(100, 200, 0)
        assertFalse(monitor.stalled(100, 200, 23_999, 24_000))
        assertFalse(monitor.stalled(100, 300, 24_000, 24_000))
        assertFalse(monitor.stalled(120, 300, 45_000, 24_000))
        assertTrue(monitor.stalled(120, 300, 69_000, 24_000))
    }

    @Test fun urlRequiresMatchingSessionAndExpiryMargin() {
        assertTrue(usableStreamUrl(31_001, 1_000, 4, 4))
        assertFalse(usableStreamUrl(31_000, 1_000, 4, 4))
        assertFalse(usableStreamUrl(99_000, 1_000, 4, 5))
    }

    @Test fun dismissalRespectsPlaybackIntent() {
        assertTrue(keepPlaybackAfterDismissal(true, true, Player.STATE_READY, false, false))
        assertTrue(keepPlaybackAfterDismissal(false, true, Player.STATE_BUFFERING, false, false))
        assertTrue(keepPlaybackAfterDismissal(false, false, Player.STATE_READY, true, false))
        assertTrue(keepPlaybackAfterDismissal(false, true, Player.STATE_IDLE, false, true))
        assertFalse(keepPlaybackAfterDismissal(false, false, Player.STATE_BUFFERING, false, false))
        assertFalse(keepPlaybackAfterDismissal(false, false, Player.STATE_READY, false, false))
        assertFalse(keepPlaybackAfterDismissal(false, true, Player.STATE_ENDED, false, false))
    }

    @Test fun changedTierRechecksOnlineAndKeepsOfflineAudio() {
        assertFalse(StreamCacheQuality.canReuseTier("MEDIUM", "HIGH", false))
        assertTrue(StreamCacheQuality.canReuseTier("MEDIUM", "HIGH", true))
        assertTrue(StreamCacheQuality.canReuseTier("HIGH", "HIGH", false))
        assertTrue(StreamCacheQuality.canReuseTier(null, "HIGH", false))
    }

    @Test fun rejectUnrequestedVersionsInTitlesAndAlbums() {
        for (suffix in listOf("BGM", "Background Score", "Minus-One", "Minus 1", "Backing Track", "Karaoke", "Music Only", "No Vocals")) {
            assertFalse(SongVersions.sameRecording("Title", "Title ($suffix)", null))
            assertFalse(SongVersions.sameRecording("Title", "Title", suffix))
            assertTrue(SongVersions.sameRecording("Title $suffix", "Title $suffix", null))
        }
    }

    @Test fun knownLengthRequiresACloseStudioMatch() {
        assertTrue(SongVersions.durationMatches(200, 210))
        assertFalse(SongVersions.durationMatches(200, 211))
        assertFalse(SongVersions.durationMatches(200, null))
        assertTrue(SongVersions.durationMatches(null, 200))
    }
}
