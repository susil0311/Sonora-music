package moe.susil.sonora.ui.onboarding

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupFrameTest {
    @Test fun requiresSustainedFrameDelays() {
        assertFalse(slowSetupFrames(23, 23))
        assertFalse(slowSetupFrames(24, 5))
        assertTrue(slowSetupFrames(24, 6))
        assertFalse(slowSetupFrames(90, 1))
    }
}
