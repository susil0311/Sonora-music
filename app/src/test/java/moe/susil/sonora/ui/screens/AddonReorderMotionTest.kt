package moe.susil.sonora.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class AddonReorderMotionTest {
    @Test fun recentFlickWinsOnReversalButNoiseDoesNot() {
        assertEquals(900f, moe.susil.sonora.ui.player.sheetReleaseSpeed(-1800f, 900f, 800f), 0f)
        assertEquals(-1800f, moe.susil.sonora.ui.player.sheetReleaseSpeed(-1800f, 30f, 800f), 0f)
        assertEquals(-900f, moe.susil.sonora.ui.player.sheetReleaseSpeed(1800f, -900f, 800f), 0f)
    }

    @Test fun absoluteSlotsAccountForUnequalRowsBeforeAndAfterSwap() {
        val heights = mapOf("a" to 80f, "b" to 140f, "c" to 60f)
        val before = addonRowSlotTops(listOf("a", "b", "c"), heights)
        val after = addonRowSlotTops(listOf("b", "c", "a"), heights)
        assertEquals(mapOf("a" to 0f, "b" to 80f, "c" to 220f), before)
        assertEquals(mapOf("b" to 0f, "c" to 140f, "a" to 200f), after)
        // Starting a neighbour's translation at old minus new keeps the first
        // frame at its original drawn Y, despite the immediate layout swap.
        assertEquals(80f, before.getValue("b") - after.getValue("b"), 0f)
        assertEquals(80f, before.getValue("c") - after.getValue("c"), 0f)
    }
}
