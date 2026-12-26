package moe.susil.sonora.ui.lockscreen

/** Keyguard dismissal is scoped to an actual lock, not a screen-power cycle. */
internal class LockScreenLaunchPolicy {
    @Volatile
    var dismissed: Boolean = false

    fun onScreenOff(keyguardLocked: Boolean?) {
        if (keyguardLocked == false) onUserPresent()
    }

    fun onUserPresent() {
        dismissed = false
    }

    fun shouldLaunch(playing: Boolean, visible: Boolean, allowed: Boolean): Boolean =
        playing && !visible && allowed && !dismissed
}
