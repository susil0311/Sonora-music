package com.mochyy.mochymusic.playback

import androidx.media3.common.Player
import com.mochyy.mochymusic.utils.SongVersions
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPolicyTest {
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
        for (suffix in listOf("BGM", "Background Score", "Minus-One", "Minus 1", "Backing Track", "Karaoke")) {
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
