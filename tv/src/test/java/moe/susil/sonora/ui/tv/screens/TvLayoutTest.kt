package moe.susil.sonora.ui.tv.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class TvLayoutTest {
    @Test fun remoteReturnsToVisibleCard() {
        assertEquals(4, tvEntryIndex(4, 2, 8, true))
        assertEquals(2, tvEntryIndex(6, 2, 8, false))
        assertEquals(1, tvEntryIndex(5, 3, 2, true))
        assertEquals(0, tvEntryIndex(-1, 0, 0, false))
    }

    @Test fun scaledWidthsAndTimeouts() {
        assertEquals(listOf(3, 5, 7), listOf(640, 960, 1920).map(::tvColumns))
        assertEquals(listOf(3000L, 5000L, 10000L, 5000L), listOf(0, 1, 2, -1).map(::tvTimeout))
    }
}
