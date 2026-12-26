package moe.susil.sonora.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistHeaderMetadataTest {
    @Test fun separatesAuthorFromEmbeddedTrackCount() {
        val meta = playlistHeaderMetadata("Curator, 520 tracks", emptyList(), null, 298, true)
        assertEquals("Curator", meta.credit)
        assertEquals(520, meta.totalCount)
        assertEquals(298, meta.loadedCount)
        assertTrue(meta.partial)
        assertTrue(meta.incomplete)
    }

    @Test fun removesStandaloneCountFromFallbackCredit() {
        val meta = playlistHeaderMetadata(null, listOf("21 Savage", "1,234 songs"), null, 100, true)
        assertEquals("21 Savage", meta.credit)
        assertEquals(1234, meta.totalCount)
        assertTrue(meta.partial)
    }

    @Test fun supportsFullyLoadedAndUnderreportedTotals() {
        val complete = playlistHeaderMetadata("Curator", emptyList(), 520, 520, false)
        assertEquals(520, complete.totalCount)
        assertFalse(complete.partial)
        assertFalse(complete.incomplete)
        val stale = playlistHeaderMetadata("Curator", emptyList(), 100, 101, false)
        assertEquals(101, stale.totalCount)
        assertFalse(stale.partial)
    }

    @Test fun unknownTotalWithContinuationDoesNotPromiseFullDuration() {
        val meta = playlistHeaderMetadata(null, listOf("Curator"), null, 100, true)
        assertEquals(100, meta.totalCount)
        assertFalse(meta.partial)
        assertTrue(meta.incomplete)
    }

    @Test fun remainingUnavailableTracksAreNotCountedAsLoaded() {
        val meta = playlistHeaderMetadata("Curator", emptyList(), 520, 298, false)
        assertTrue(meta.partial)
        assertTrue(meta.incomplete)
        assertEquals(520, meta.totalCount)
    }
}
