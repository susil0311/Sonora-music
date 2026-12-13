package moe.susil.sonora.ui.player

import moe.susil.sonora.data.lyrics.LyricLine

/** Keep every unfinished vocal visible, including overlaps spanning more than two rows. */
internal fun activeLyricRows(lines: List<LyricLine>, positionMs: Long): List<Int> {
    val latest = lines.indexOfLast { it.timeMs <= positionMs }
    if (latest < 0) return emptyList()
    return (0..latest).filter { index ->
        val line = lines[index]
        index == latest || (line.canOverlap() && line.timeMs <= positionMs && positionMs < line.endMs)
    }
}

/**
 * Row membership changes only at a start or a known vocal end. Quantize only
 * focus calculations to these boundaries. Word painting keeps the frame clock.
 * Sorting timestamps separately preserves provider order, including equal starts.
 */
internal class LyricBoundaries(lines: List<LyricLine>) {
    private val times = LongArray(lines.size + lines.count { it.canOverlap() }).apply {
        var i = 0
        for (line in lines) {
            this[i++] = line.timeMs
            if (line.canOverlap()) this[i++] = line.endMs
        }
        sort()
    }

    fun at(positionMs: Long): Long {
        val result = times.binarySearch(positionMs)
        val index = if (result >= 0) result else -result - 2
        return if (index >= 0) times[index] else Long.MIN_VALUE
    }
}

private fun LyricLine.canOverlap() = !isGap && (hasKnownEnd || background?.hasKnownEnd == true)
