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
import kotlinx.coroutines.withContext
import moe.susil.sonora.data.settings.AppSettings

/** Fast downgrade, slow recovery, so a phone near the limit does not flicker between profiles. */
internal class MotionPressurePolicy(private val recoverySamples: Int = 3) {
    var constrained: Boolean = false
        private set
    private var healthySamples = 0
    var trimEpoch: Long = 0
        private set

    /** Unknown probes are not healthy samples and cannot trigger a recovery. */
    fun sample(underPressure: Boolean?): Boolean {
        when (underPressure) {
            true -> {
                constrained = true
                healthySamples = 0
            }
            false -> {
                if (constrained && ++healthySamples >= recoverySamples) {
                    constrained = false
                    healthySamples = 0
                }
            }
            null -> healthySamples = 0
        }
        return constrained
    }

    /** A trim callback is fresher than any system probe already in flight. */
    fun trim(): Boolean {
        trimEpoch++
        return sample(true)
    }

    fun sampleIfCurrent(epoch: Long, underPressure: Boolean?): Boolean? =
        if (epoch == trimEpoch) sample(underPressure) else null
}

/** Recovery requires both system probes to confirm that pressure is absent. */
internal fun combineResourcePressure(memory: Boolean?, power: Boolean?): Boolean? = when {
    memory == true || power == true -> true
    memory == false && power == false -> false
    else -> null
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
                val epoch = policy.trimEpoch
                // Memory, battery saver and thermal queries may make Binder
                // calls. Keep them off the foreground UI thread; policy and
                // Compose-facing state are still exclusively updated on Main.
                val pressure = withContext(Dispatchers.IO) { readPressure() }
                policy.sampleIfCurrent(epoch, pressure)?.let(::publish)
                delay(20_000)
            }
        }
    }

    private fun readPressure(): Boolean? {
        val memory = runCatching {
            val manager = app.getSystemService(ActivityManager::class.java) ?: return@runCatching null
            val info = ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
            when {
                info.lowMemory -> true
                info.availMem > 0L && info.threshold > 0L ->
                    isMemoryPressured(info.availMem, info.threshold, false)
                else -> null
            }
        }.getOrNull()
        val power = runCatching {
            val manager = app.getSystemService(PowerManager::class.java) ?: return@runCatching null
            manager.isPowerSaveMode || (Build.VERSION.SDK_INT >= 29 &&
                manager.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE)
        }.getOrNull()
        return combineResourcePressure(memory, power)
    }

    private fun publish(constrained: Boolean) {
        if (AppSettings.runtimeResourcePressure.value != constrained) {
            AppSettings.setRuntimeResourcePressure(constrained)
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
            publish(policy.trim())
        }
    }
}
