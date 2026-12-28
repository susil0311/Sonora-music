package moe.susil.sonora.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class UpcomingPrefetchTest {
    @Test fun earlyOpeningRequiresSpareUnmeteredBandwidth() {
        assertEquals(3_000L, openingDelayMs(false, false))
        assertEquals(8_000L, openingDelayMs(false, true))
        assertEquals(8_000L, openingDelayMs(true, false))
        assertEquals(8_000L, openingDelayMs(null, false))
    }

    @Test fun fasterWarmupNeedsSpareBandwidthAndUnmeteredService() {
        assertEquals(850L, upcomingWarmDelayMs(false, false))
        assertEquals(2000L, upcomingWarmDelayMs(false, true))
        assertEquals(2000L, upcomingWarmDelayMs(null, false))
        assertEquals(2000L, upcomingWarmDelayMs(true, false))
    }

    @Test fun normalQueueStopsAtEnd() {
        assertEquals(listOf(3, 4), upcomingPrefetchIndices(2, 5, 4, false, false))
    }

    @Test fun repeatAllWrapsWithoutWarmingCurrentOrRepeatingItems() {
        assertEquals(listOf(4, 0, 1, 2), upcomingPrefetchIndices(3, 5, 10, true, false))
    }

    @Test fun repeatOneAndSingleTrackDoNotWarmOtherItems() {
        assertEquals(emptyList<Int>(), upcomingPrefetchIndices(1, 5, 4, false, true))
        assertEquals(emptyList<Int>(), upcomingPrefetchIndices(0, 1, 4, true, false))
    }

    @Test fun emptyQueueAndInvalidIndexAreSafe() {
        assertEquals(emptyList<Int>(), upcomingPrefetchIndices(-1, 0, 4, true, false))
        assertEquals(emptyList<Int>(), upcomingPrefetchIndices(5, 5, 4, false, false))
        assertEquals(emptyList<Int>(), upcomingPrefetchIndices(0, 5, 0, true, false))
    }
}
