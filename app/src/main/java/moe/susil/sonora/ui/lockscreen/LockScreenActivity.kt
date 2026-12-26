package moe.susil.sonora.ui.lockscreen

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.listentogether.ListenTogether
import moe.susil.sonora.ui.theme.SonoraTheme

/**
 * The lock screen player's window: drawn over the keyguard
 * (`showWhenLocked`), never in place of it.
 *
 * Its own task, out of Recents, and never a way into the rest of the app: the
 * library stays behind the lock. It closes itself the moment the phone is
 * unlocked by any route — the swipe, a fingerprint, a face — and Back puts the
 * system lock screen back on top for the rest of this lock.
 */
class LockScreenActivity : ComponentActivity() {

    /** Bumped when an unlock that was asked for is called off, so the player settles back down. */
    private var unlockCancels by mutableIntStateOf(0)

    private var torchOn by mutableStateOf(false)
    private var torchAvailable by mutableStateOf(false)
    private var screenInteractive by mutableStateOf(false)
    private var resumed by mutableStateOf(false)
    private var unlockInProgress = false
    private var onUnlockedAction: (() -> Unit)? = null
    private var torchCamera: String? = null
    private val cameraManager by lazy { getSystemService(CAMERA_SERVICE) as? CameraManager }
    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCamera) {
                torchOn = enabled
                torchAvailable = true
            }
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == torchCamera) {
                torchOn = false
                torchAvailable = false
            }
        }
    }

    private var receiverRegistered = false
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> completeUnlock()
                Intent.ACTION_SCREEN_ON -> screenInteractive = true
                Intent.ACTION_SCREEN_OFF -> screenInteractive = false
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        window.setBackgroundDrawableResource(android.R.color.black)
        // The player draws its own home indicator, as the lock screen it is
        // modelled on does; the system's bar comes back with an edge swipe.
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.navigationBars())
        }

        // Already unlocked by the time it got here (a lock that waits a few
        // seconds, or a fast fingerprint): nothing to stand over.
        if (!keyguardLocked() || !AppSettings.lockScreenPlayer.value ||
            ListenTogether.state.value.controlsLocked || !LockScreenAccess.granted(this)) {
            finishQuietly()
            return
        }

        screenInteractive = (getSystemService(POWER_SERVICE) as? PowerManager)?.isInteractive == true
        ContextCompat.registerReceiver(
            this,
            unlockReceiver,
            IntentFilter(Intent.ACTION_USER_PRESENT).apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
        if (AppSettings.lockScreenQuickActions.value) {
            torchCamera = findTorchCamera()
            if (torchCamera != null) {
                runCatching {
                    cameraManager?.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
                    torchAvailable = true
                }.onFailure { torchCamera = null }
            }
        }

        setContent {
            val appFont by AppSettings.appFont.collectAsStateWithLifecycle()
            val enabled by AppSettings.lockScreenPlayer.collectAsStateWithLifecycle()
            val keepAwake by AppSettings.lockScreenKeepAwake.collectAsStateWithLifecycle()
            val quickActions by AppSettings.lockScreenQuickActions.collectAsStateWithLifecycle()
            val party by ListenTogether.state.collectAsStateWithLifecycle()
            LaunchedEffect(enabled, party.controlsLocked) {
                if (!enabled || party.controlsLocked) finishQuietly()
            }
            DisposableEffect(keepAwake) {
                if (keepAwake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }
            BackHandler { dismissToSystemLockScreen() }
            SonoraTheme(darkTheme = true, font = appFont) {
                LockScreenPlayer(
                    unlockCancels = unlockCancels,
                    onUnlock = ::requestUnlock,
                    quickActions = quickActions,
                    torchAvailable = torchAvailable,
                    torchOn = torchOn,
                    screenActive = screenInteractive && resumed,
                    onToggleTorch = ::toggleTorch,
                    onOpenApp = ::openApp,
                    onSessionGone = ::finishQuietly,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        LockScreenController.isVisible = !isFinishing
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (!keyguardLocked()) completeUnlock()
        else if (!AppSettings.lockScreenPlayer.value || ListenTogether.state.value.controlsLocked ||
            !LockScreenAccess.granted(this)) finishQuietly()
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    override fun onStop() {
        LockScreenController.isVisible = false
        super.onStop()
    }

    override fun onDestroy() {
        LockScreenController.isVisible = false
        if (receiverRegistered) {
            runCatching { unregisterReceiver(unlockReceiver) }
            receiverRegistered = false
        }
        if (torchCamera != null) runCatching { cameraManager?.unregisterTorchCallback(torchCallback) }
        super.onDestroy()
    }

    private fun keyguardLocked(): Boolean =
        (getSystemService(KEYGUARD_SERVICE) as? KeyguardManager)?.isKeyguardLocked == true

    /**
     * The swipe up: asks the keyguard to step aside. A secure lock brings up
     * its own PIN, pattern or biometric prompt; a swipe lock just opens. The
     * player only goes once the keyguard says it has — called off, it settles
     * back into place and stays.
     */
    private fun requestUnlock() = requestUnlock(then = null)

    /**
     * The Sonora button: unlocks as the swipe does, then opens the app.
     * The app opens only after the system confirms that the keyguard is gone.
     */
    private fun openApp() {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            ?: return
        requestUnlock(then = { runCatching { startActivity(launch) } })
    }

    private fun requestUnlock(then: (() -> Unit)?) {
        if (unlockInProgress || isFinishing || isDestroyed) return
        val keyguard = getSystemService(KEYGUARD_SERVICE) as? KeyguardManager
        onUnlockedAction = then
        if (keyguard?.isKeyguardLocked == false) {
            completeUnlock()
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || keyguard == null) {
            dismissToSystemLockScreen()
            return
        }
        unlockInProgress = true
        try {
            keyguard.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        completeUnlock()
                    }

                    override fun onDismissCancelled() {
                        unlockInProgress = false
                        onUnlockedAction = null
                        unlockCancels++
                    }

                    override fun onDismissError() {
                        // The system lock screen remains in charge on ROMs that
                        // do not allow the request.
                        dismissToSystemLockScreen()
                    }
                },
            )
        } catch (_: SecurityException) {
            dismissToSystemLockScreen()
        } catch (_: IllegalStateException) {
            dismissToSystemLockScreen()
        }
    }

    private fun completeUnlock() {
        // Never open the app if the keyguard manager cannot confirm unlock.
        if ((getSystemService(KEYGUARD_SERVICE) as? KeyguardManager)?.isKeyguardLocked != false) return
        LockScreenController.onUserPresent()
        unlockInProgress = false
        val action = onUnlockedAction
        onUnlockedAction = null
        action?.invoke()
        finishQuietly()
    }

    private fun dismissToSystemLockScreen() {
        unlockInProgress = false
        onUnlockedAction = null
        LockScreenController.dismissedWhileLocked = keyguardLocked()
        finishQuietly()
    }

    private fun findTorchCamera(): String? = runCatching {
        val manager = cameraManager ?: return null
        manager.cameraIdList.firstOrNull { id ->
            val traits = manager.getCameraCharacteristics(id)
            traits.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                traits.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    }.getOrNull()

    private fun toggleTorch() {
        val id = torchCamera?.takeIf { torchAvailable } ?: return
        runCatching { cameraManager?.setTorchMode(id, !torchOn) }
            .onFailure { torchAvailable = false }
    }

    private fun finishQuietly() {
        if (isFinishing || isDestroyed) return
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
