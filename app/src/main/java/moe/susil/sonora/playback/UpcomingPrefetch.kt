package moe.susil.sonora.playback

/** Sonora shuffles the physical queue, so its next entries are in list order. */
internal fun upcomingPrefetchIndices(
    current: Int,
    itemCount: Int,
    depth: Int,
    repeatAll: Boolean,
    repeatOne: Boolean,
): List<Int> {
    if (repeatOne || current !in 0 until itemCount || depth <= 0) return emptyList()
    val available = if (repeatAll) itemCount - 1 else itemCount - current - 1
    return List(minOf(depth, available)) { offset ->
        ((current.toLong() + offset + 1) % itemCount).toInt()
    }
}

/** Unknown connectivity gets the same budget as mobile data. */
internal fun upcomingWarmDelayMs(metered: Boolean?, buffering: Boolean): Long =
    if (metered == false && !buffering) 850L else 2_000L

/** Warm only the next opening early, never an entire file on the fast timer. */
internal fun openingDelayMs(metered: Boolean?, buffering: Boolean): Long =
    if (metered == false && !buffering) 3_000L else 8_000L
