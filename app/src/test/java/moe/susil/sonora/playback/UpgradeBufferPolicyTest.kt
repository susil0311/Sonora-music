package moe.susil.sonora.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpgradeBufferPolicyTest {
    @Test
    fun `foreground buffer has priority on both network types`() {
        assertFalse(hasUpgradeBuffer(10_000, 12_999, 1f, false))
        assertTrue(hasUpgradeBuffer(10_000, 13_000, 1f, false))
        assertFalse(hasUpgradeBuffer(10_000, 15_999, 1f, true))
        assertTrue(hasUpgradeBuffer(10_000, 16_000, 1f, true))
    }

    @Test
    fun `speed and missing timestamps are handled safely`() {
        assertFalse(hasUpgradeBuffer(10_000, 15_999, 2f, false))
        assertTrue(hasUpgradeBuffer(10_000, 16_000, 2f, false))
        assertFalse(hasUpgradeBuffer(10_000, 9_999, 1f, false))
        assertFalse(hasUpgradeBuffer(10_000, 17_000, Float.NaN, false))
    }
}
