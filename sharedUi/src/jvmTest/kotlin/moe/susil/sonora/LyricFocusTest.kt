package moe.susil.sonora

import moe.susil.sonora.data.lyrics.LyricLine
import moe.susil.sonora.ui.player.activeLyricRows
import moe.susil.sonora.ui.player.LyricBoundaries
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricFocusTest {
    @Test fun stripMatchesProviderOrderAtDuplicatesGapsAndBackwardSeeks() {
        for (starts in listOf(emptyList(), listOf(100L, 100L, 500L), listOf(500L, 50L, 300L))) {
            val rows = starts.map { LyricLine(it, "line") }
            val boundaries = LyricBoundaries(rows)
            for (time in listOf(Long.MIN_VALUE, 100L, 501L, 80L, 300L, 99L, Long.MAX_VALUE)) {
                assertEquals(rows.indexOfLast { it.timeMs <= time }, boundaries.latestAt(time))
            }
        }
    }

    private val overlap = listOf(
        LyricLine(1_000, "upper", sungUntilMs = 4_000),
        LyricLine(2_000, "middle", sungUntilMs = 5_000),
        LyricLine(3_000, "lower", sungUntilMs = 6_000),
    )

    @Test fun upperLineKeepsAnchorAcrossThreeOverlappingVocals() {
        assertEquals(listOf(0, 1, 2), activeLyricRows(overlap, 3_500))
    }

    @Test fun anchorAdvancesExactlyWhenUpperVocalEnds() {
        assertEquals(listOf(1, 2), activeLyricRows(overlap, 4_000))
        assertEquals(listOf(2), activeLyricRows(overlap, 5_000))
    }

    @Test fun finishedMiddleRowDoesNotCutOffLongUpperVocal() {
        val lines = overlap.toMutableList()
        lines[1] = lines[1].copy(sungUntilMs = 2_900)
        assertEquals(listOf(0, 2), activeLyricRows(lines, 3_500))
    }

    @Test fun backgroundVocalKeepsItsParentRowAnchored() {
        val lines = listOf(
            LyricLine(1_000, "lead", sungUntilMs = 1_900,
                background = LyricLine(1_500, "echo", sungUntilMs = 3_000)),
            LyricLine(2_000, "next", sungUntilMs = 4_000),
        )
        assertEquals(listOf(0, 1), activeLyricRows(lines, 2_500))
        assertEquals(listOf(1), activeLyricRows(lines, 3_000))
    }

    @Test fun plainLrcAdvancesWithoutInventingAnOverlap() {
        val lines = overlap.map { it.copy(sungUntilMs = null) }
        assertEquals(listOf(1), activeLyricRows(lines, 2_500))
    }

    @Test fun backwardSeekRecomputesTheAnchor() {
        assertEquals(listOf(2), activeLyricRows(overlap, 5_500))
        assertEquals(listOf(0), activeLyricRows(overlap, 1_500))
        assertEquals(emptyList<Int>(), activeLyricRows(overlap, 500))
    }

    @Test fun indexedFocusMatchesDirectQueriesAcrossStartsEndsAndSeeks() {
        val lines = overlap + listOf(
            LyricLine(3_000, "duet", background = LyricLine(3_200, "echo", sungUntilMs = 6_900)),
            LyricLine(6_000, ""),
            LyricLine(7_000, "last"),
        )
        for (input in listOf(lines, lines.reversed(), emptyList())) {
            val boundaries = LyricBoundaries(input)
            for (ms in 8_000L downTo 0L) {
                val time = boundaries.at(ms)
                assertEquals(activeLyricRows(input, ms), activeLyricRows(input, time))
                assertEquals(input.indexOfLast { it.timeMs <= ms }, input.indexOfLast { it.timeMs <= time })
            }
        }
    }
}
