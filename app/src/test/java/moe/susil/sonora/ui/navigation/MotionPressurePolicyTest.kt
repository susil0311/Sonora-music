package moe.susil.sonora.ui.navigation

import org.junit.Assert.*
import org.junit.Test

class MotionPressurePolicyTest {
    @Test fun sixGiBPhoneWithTwoGiBAvailableIsNotUnderMemoryPressure() {
        assertFalse(isMemoryPressured(2L * 1024 * 1024 * 1024, 256L * 1024 * 1024, false))
    }
    @Test fun androidLowMemoryFlagAndThresholdAreRespected() {
        assertTrue(isMemoryPressured(200, 180, false))
        assertTrue(isMemoryPressured(2000, 180, true))
    }
    @Test fun fallbackIsImmediateAndRecoveryRequiresSeveralHealthySamples() {
        val policy = MotionPressurePolicy()
        assertTrue(policy.sample(true))
        assertTrue(policy.sample(false))
        assertTrue(policy.sample(false))
        assertTrue(policy.sample(true))
        assertTrue(policy.sample(false))
        assertTrue(policy.sample(false))
        assertFalse(policy.sample(false))
    }
}
