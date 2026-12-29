package moe.susil.sonora.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerDockTest {
    @Test fun artworkTravelsBeforeGrowingToFullSize() {
        assertTrue(dockGrowth(.25f) in 0.08f..0.12f)
        assertTrue(dockGrowth(.5f) in 0.32f..0.36f)
        assertTrue(dockGrowth(.95f) > .93f)
    }

    @Test fun overdragStaysAtTheNearestArtworkEndpoint() {
        assertEquals(0f, dockGrowth(-.1f), 0f)
        assertEquals(1f, dockGrowth(1.1f), 0f)
    }

    @Test fun growthKeepsBothEndpointsAndNeverOvershoots() {
        assertEquals(0f, dockGrowth(0f), 0f)
        assertEquals(1f, dockGrowth(1f), 0f)
        assertTrue(dockGrowth(.01f) < .001f)
        var previous = 0f
        for (step in 1..1000) {
            val t = step / 1000f
            val growth = dockGrowth(t)
            assertTrue(growth in previous..t)
            previous = growth
        }
    }
}
