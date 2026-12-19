package moe.susil.sonora.playback

/** True only when present byte ranges cover the entire file from byte zero. */
internal fun hasCompleteCacheCoverage(length: Long, ranges: List<Pair<Long, Long>>): Boolean {
    if (length <= 0) return false
    var covered = 0L
    for ((position, size) in ranges.sortedBy { it.first }) {
        if (position < 0 || size <= 0) continue
        if (position > covered) return false
        // Clamp before adding so even an unusually large span cannot overflow.
        val end = position + size.coerceAtMost(length - position)
        covered = maxOf(covered, end)
        if (covered >= length) return true
    }
    return false
}
