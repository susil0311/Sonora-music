package moe.susil.sonora.playback

import android.content.Context
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.sources.SourceRegistry
import moe.susil.sonora.data.sources.SourceResolver
import moe.susil.sonora.data.sources.SourceStream
import moe.susil.sonora.data.sources.StreamRequest
import moe.susil.sonora.data.sources.TrackMatcher

/** One next-track candidate; not a pin on the current stream or its cache. */
internal object LosslessPreloading {
    data class Status(
        val title: String = "",
        val stage: String = "Idle",
        val source: String? = null,
        val bufferedBytes: Long = 0,
        val requestedBytes: Long = 0,
    )
    private data class Ready(val mediaId: String, val target: TrackMatcher.Target,
        val stream: SourceStream, val at: Long, val order: List<String>)

    val status = MutableStateFlow(Status())
    @Volatile private var ready: Ready? = null

    fun remember(mediaId: String, target: TrackMatcher.Target, stream: SourceStream, order: List<String>) {
        ready = Ready(mediaId, target, stream, SystemClock.elapsedRealtime(), order.toList())
    }

    fun find(mediaId: String, target: TrackMatcher.Target): SourceStream? =
        ready?.takeIf {
            seconds() > 0 && it.mediaId == mediaId && it.target == target &&
                SystemClock.elapsedRealtime() - it.at < 60_000L &&
                it.stream.freshAt(System.currentTimeMillis()) &&
                SourceResolver.requestForNow() is StreamRequest.Lossless &&
                it.order == SourceResolver.substitutionIds() && it.stream.sourceConfigId in it.order &&
                SourceRegistry.permitsForPlayback(it.stream.sourceConfigId)
        }?.stream

    fun clear() { ready = null; status.value = Status() }

    fun seconds(): Int = when (AppSettings.meteredConnection.value) {
        false -> AppSettings.losslessPreloadWifiSeconds.value
        true -> AppSettings.losslessPreloadMobileSeconds.value
        null -> 0
    }

    fun allowed(context: Context): Boolean {
        if (AppSettings.runtimeResourcePressure.value || seconds() <= 0 || SourceResolver.requestForNow() !is StreamRequest.Lossless) return false
        val power = context.getSystemService(PowerManager::class.java)
        if (power?.isPowerSaveMode == true) return false
        val battery = context.getSystemService(BatteryManager::class.java)
        val level = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        if (level in 0..15 && battery?.isCharging != true) return false
        val network = context.getSystemService(ConnectivityManager::class.java)
        return network?.restrictBackgroundStatus != ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }

    /** Estimate from encoded bitrate, with room for container headers. */
    fun bytesFor(seconds: Int, kbps: Int?): Long =
        ((kbps?.takeIf { it > 0 } ?: 1400).toLong() * 125 * seconds.coerceIn(0, 30) + 256 * 1024)
            .coerceAtMost(16L * 1024 * 1024)
}
