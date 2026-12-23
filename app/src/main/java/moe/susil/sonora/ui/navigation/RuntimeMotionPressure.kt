package moe.susil.sonora.ui.navigation

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Build
import android.os.PowerManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.susil.sonora.data.settings.AppSettings

/** Fast downgrade, slow recovery, so a phone near the limit does not flicker between profiles. */
internal class MotionPressurePolicy(private val recoverySamples: Int = 3) {
    var constrained: Boolean = false
        private set
    private var healthySamples = 0

    fun sample(underPressure: Boolean): Boolean {
        if (underPressure) {
            constrained = true
            healthySamples = 0
        } else if (constrained && ++healthySamples >= recoverySamples) {
            constrained = false
            healthySamples = 0
        }
        return constrained
    }
}

internal fun isMemoryPressured(available: Long, threshold: Long, lowMemory: Boolean): Boolean =
    lowMemory || (available > 0L && threshold > 0L && available <= threshold + threshold / 4)

/** Process-scoped, foreground-only health sampling; no extra background wakeups. */
internal class RuntimeMotionPressure(private val app: Application) : DefaultLifecycleObserver {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val policy = MotionPressurePolicy()
    private var sampler: Job? = null

    fun install() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    override fun onStart(owner: LifecycleOwner) {
        sampler?.cancel()
        sampler = scope.launch {
            while (true) {
                val memory = runCatching {
                    val manager = app.getSystemService(ActivityManager::class.java)
                    ActivityManager.MemoryInfo().also { manager?.getMemoryInfo(it) }
                }.getOrNull()
                val powerPressure = runCatching {
                    val power = app.getSystemService(PowerManager::class.java)
                    val hot = Build.VERSION.SDK_INT >= 29 &&
                        (power?.currentThermalStatus ?: 0) >= PowerManager.THERMAL_STATUS_SEVERE
                    hot || power?.isPowerSaveMode == true
                }.getOrDefault(false)
                val low = memory?.let { isMemoryPressured(it.availMem, it.threshold, it.lowMemory) } ?: false
                AppSettings.setRuntimeResourcePressure(policy.sample(low || powerPressure))
                delay(20_000)
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        sampler?.cancel()
        sampler = null
    }

    @Suppress("DEPRECATION")
    fun onTrimMemory(level: Int) {
        // UI_HIDDEN is a lifecycle event, not an indication of RAM pressure.
        if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE
        ) {
            AppSettings.setRuntimeResourcePressure(policy.sample(true))
        }
    }
}
