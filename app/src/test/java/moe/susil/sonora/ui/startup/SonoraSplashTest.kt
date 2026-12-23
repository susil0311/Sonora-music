package moe.susil.sonora.ui.startup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SonoraSplashTest {
    @Test
    fun coldStartWithMotionEnabledAnimates() {
        assertTrue(shouldAnimateSplash(reduceMotion = false, systemAnimatorsEnabled = true, isRecreation = false))
    }

    @Test
    fun appReduceAnimationSkipsExitMotion() {
        assertFalse(shouldAnimateSplash(reduceMotion = true, systemAnimatorsEnabled = true, isRecreation = false))
    }

    @Test
    fun disabledSystemAnimationsSkipExitMotion() {
        assertFalse(shouldAnimateSplash(reduceMotion = false, systemAnimatorsEnabled = false, isRecreation = false))
    }

    @Test
    fun activityRecreationSkipsExitMotion() {
        assertFalse(shouldAnimateSplash(reduceMotion = false, systemAnimatorsEnabled = true, isRecreation = true))
    }
}
