package com.mochyy.mochymusic.ui.player

import com.mochyy.mochymusic.lyrics.LyricsEntry
import com.mochyy.mochymusic.lyrics.LyricsUtils

/** A short reply can end before the lead voice. Cache the last audible end through each row. */
internal class SonoraTimeline(private val lines: List<LyricsEntry>) {
    private val ends = LongArray(lines.size)
    private val latest = LongArray(lines.size)

    init {
        for (i in lines.indices.reversed()) {
            val line = lines[i]
            val next = lines.getOrNull(i + 1)
            val timedEnd = maxOf(
                line.syllables?.maxOfOrNull { it.endTime } ?: 0.0,
                line.words?.maxOfOrNull { it.endTime } ?: 0.0,
            )
            ends[i] = when {
                timedEnd.isFinite() && timedEnd * 1000 > line.time -> (timedEnd * 1000).toLong()
                next != null && next.time == line.time -> ends[i + 1]
                next != null -> next.time
                else -> maxOf(line.time + 1L, LyricsUtils.lineEndMs(lines, i))
            }
        }
        for (i in lines.indices) latest[i] = if (i == 0) ends[i] else maxOf(ends[i], latest[i - 1])
    }

    fun endThrough(index: Int): Long = latest[index]
    fun current(now: Long): Int = sonoraSungIndex(lines, now, latest.lastOrNull() ?: 0L)
    fun finished(index: Int, now: Long): Boolean = now >= ends[index]

    fun anchor(now: Long, index: Int = current(now)): Int {
        if (index !in lines.indices) return index
        var low = 0
        var high = index
        while (low < high) {
            val mid = (low + high) ushr 1
            if (latest[mid] <= now) low = mid + 1 else high = mid
        }
        return low
    }
}
