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
