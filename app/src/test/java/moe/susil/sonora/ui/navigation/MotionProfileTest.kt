package moe.susil.sonora.ui.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionProfileTest {
    private val gib = 1024L * 1024 * 1024

    @Test fun androidLowRamFlagUsesLightweightMotion() {
        assertTrue(useLightweightMotion(true, 256, 4 * gib, false))
    }

    @Test fun smallHeapUsesLightweightMotion() {
        assertTrue(useLightweightMotion(false, 128, 4 * gib, false))
    }

    @Test fun phonesWithUpToThreeGiBUseLightweightMotion() {
        assertTrue(useLightweightMotion(false, 256, 3 * gib, false))
        assertFalse(useLightweightMotion(false, 256, 4 * gib, false))
    }

    @Test fun unknownMemoryDoesNotForceLightweightMotion() {
        assertFalse(useLightweightMotion(false, 0, 0, false))
    }

    @Test fun explicitHighPerformanceModeOverridesAutomaticProfile() {
        assertFalse(useLightweightMotion(true, 128, 2 * gib, true))
    }
}
