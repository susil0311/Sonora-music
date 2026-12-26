package moe.susil.sonora.ui.lockscreen

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.util.Log
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.listentogether.ListenTogether

/**
 * When the lock screen player comes up, driven by the playback service's
 * screen receiver.
 *
 * Android has no API for replacing the keyguard, so the player is an activity
 * that stands *over* it ([LockScreenActivity], `showWhenLocked`): the system
 * lock screen is still there underneath, still holding the PIN, the pattern and
 * the fingerprint, and swiping the player away hands over to it.
 *
 * Started on screen-off rather than screen-on so the player is already drawn
 * by the time the screen lights up, with no frame of the system lock screen
 * first. Screen-on covers the cases screen-off missed: a keyguard that locks a
 * few seconds after the screen goes dark, or a start the system deferred.
 */
internal object LockScreenController {

    /** The player is on screen. */
    @Volatile
    var isVisible: Boolean = false

    /**
     * The listener swiped the player away to the system lock screen and has
     * not unlocked since. Holds it down for the rest of this lock, so waking
     * the screen again doesn't put back what they just put away.
     */
    private val launchPolicy = LockScreenLaunchPolicy()
    var dismissedWhileLocked: Boolean
        get() = launchPolicy.dismissed
        set(value) { launchPolicy.dismissed = value }

    /** The lock screen player's lyrics were up when it last closed; they come back up with it. */
    @Volatile
    var lyricsOpen: Boolean = false

    private fun wanted(context: Context): Boolean =
        AppSettings.lockScreenPlayer.value && !ListenTogether.state.value.controlsLocked && LockScreenAccess.granted(context)

    fun onScreenOff(context: Context, playing: Boolean) {
        // Screen-off is not an unlock: the user may simply be turning the
        // display off after dismissing our player. Keep that choice until the
        // keyguard has actually opened (or we can observe it already open).
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        launchPolicy.onScreenOff(keyguard?.isKeyguardLocked)
        if (!launchPolicy.shouldLaunch(playing, isVisible, allowed = true) || !wanted(context)) return
        launch(context)
    }

    fun onScreenOn(context: Context, playing: Boolean) {
        if (!launchPolicy.shouldLaunch(playing, isVisible, allowed = true) || !wanted(context)) return
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard?.isKeyguardLocked != true) return
        launch(context)
    }

    fun onUserPresent() {
        launchPolicy.onUserPresent()
    }

    private fun launch(context: Context) {
        runCatching {
            context.startActivity(
                Intent(context, LockScreenActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ),
            )
        }.onFailure { Log.d(TAG, "Lock screen player start refused", it) }
    }

    private const val TAG = "LockScreenPlayer"
}
