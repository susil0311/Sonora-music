package moe.susil.sonora.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShuffleDiversityTest {
    @Test fun repeatedTrackIsDeferredWithoutDroppingOccurrence() {
        val entries = listOf(ShuffleIdentity("a", "X"), ShuffleIdentity("a", "X"),
            ShuffleIdentity("b", "Y"), ShuffleIdentity("c", "Z"))
        val order = spreadShuffle(listOf(1, 2, 3), entries, listOf(entries[0]))
        assertEquals(2, order.first())
        assertEquals(listOf(1, 2, 3), order.sorted())
    }

    @Test fun artistAlternatesWhenAvailable() {
        val entries = listOf(ShuffleIdentity("a", "X"), ShuffleIdentity("b", "X"), ShuffleIdentity("c", "Y"))
        assertEquals(listOf(2, 1), spreadShuffle(listOf(1, 2), entries, listOf(entries[0])))
    }

    @Test fun unavoidableDuplicatesAndLargeQueuesKeepAllOccurrences() {
        val entries = List(10000) { ShuffleIdentity("a", "X") }
        val result = spreadShuffle(entries.indices.toList(), entries)
        assertEquals(entries.indices.toList(), result)
        assertTrue(spreadShuffle(emptyList(), entries).isEmpty())
    }
}
