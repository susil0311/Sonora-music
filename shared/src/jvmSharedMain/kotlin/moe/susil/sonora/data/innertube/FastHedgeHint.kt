package moe.susil.sonora.data.innertube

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
