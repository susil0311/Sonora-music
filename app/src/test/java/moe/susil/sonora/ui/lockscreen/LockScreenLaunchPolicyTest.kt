package moe.susil.sonora.ui.lockscreen

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenLaunchPolicyTest {
    @Test fun dismissalSurvivesPowerCyclesUntilUnlock() {
        val policy = LockScreenLaunchPolicy()
        policy.dismissed = true
        repeat(3) { policy.onScreenOff(keyguardLocked = true) }
        assertFalse(policy.shouldLaunch(true, false, true))
        policy.onUserPresent()
        assertTrue(policy.shouldLaunch(true, false, true))
    }

    @Test fun observedUnlockedStateResetsStaleDismissal() {
        val policy = LockScreenLaunchPolicy()
        policy.dismissed = true
        policy.onScreenOff(keyguardLocked = null)
        assertFalse(policy.shouldLaunch(true, false, true))
        policy.onScreenOff(keyguardLocked = false)
        assertTrue(policy.shouldLaunch(true, false, true))
    }

    @Test fun requiresTrackPermissionAndHiddenPlayer() {
        val policy = LockScreenLaunchPolicy()
        assertFalse(policy.shouldLaunch(false, false, true))
        assertFalse(policy.shouldLaunch(true, true, true))
        assertFalse(policy.shouldLaunch(true, false, false))
        assertTrue(policy.shouldLaunch(true, false, true))
    }
}
