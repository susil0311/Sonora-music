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
    @Test fun unavailableProbeDoesNotCountAsHealthyRecovery() {
        val policy = MotionPressurePolicy()
        assertTrue(policy.sample(true))
        assertTrue(policy.sample(false))
        assertTrue(policy.sample(false))
        assertTrue(policy.sample(null))
        assertTrue(policy.sample(false))
        assertTrue(policy.sample(false))
        assertFalse(policy.sample(false))
    }

    @Test fun bothSystemProbesMustConfirmHealthyState() {
        assertEquals(true, combineResourcePressure(true, null))
        assertEquals(true, combineResourcePressure(null, true))
        assertNull(combineResourcePressure(null, false))
        assertNull(combineResourcePressure(false, null))
        assertNull(combineResourcePressure(null, null))
        assertEquals(false, combineResourcePressure(false, false))
    }

    @Test fun trimInvalidatesAnOlderInFlightProbe() {
        val policy = MotionPressurePolicy(recoverySamples = 1)
        val beforeTrim = policy.trimEpoch
        assertTrue(policy.trim())
        assertNull(policy.sampleIfCurrent(beforeTrim, false))
        assertTrue(policy.constrained)
        assertEquals(false, policy.sampleIfCurrent(policy.trimEpoch, false))
    }
}
