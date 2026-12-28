package moe.susil.sonora.data.innertube

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** End the head start when playback takes over, the primary finishes or the timer expires. */
internal suspend fun awaitPlaybackHedge(primary: Deferred<*>, priority: Deferred<Unit>?, delayMs: Long) {
    withTimeoutOrNull(delayMs) {
        select<Unit> {
            primary.onJoin { Unit }
            if (priority != null) priority.onAwait { Unit }
        }
    }
}

/** Short-lived evidence that the existing anonymous fallback was fast and playable. */
internal class FastHedgeHint {
    @Volatile
    private var lastFastAt: Long? = null

    fun record(nowMs: Long, elapsedMs: Long) {
        lastFastAt = nowMs.takeIf { elapsedMs in 0L..1_000L }
    }

    fun isRecent(nowMs: Long): Boolean =
        lastFastAt?.let { nowMs - it in 0L until 10 * 60 * 1_000L } == true

    fun clear() {
        lastFastAt = null
    }
}
