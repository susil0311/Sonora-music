package moe.susil.sonora.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheCoverageTest {
    @Test
    fun unorderedContiguousSpansCoverAFile() {
        assertTrue(hasCompleteCacheCoverage(100, listOf(50L to 50L, 0L to 50L)))
    }

    @Test
    fun gapsCannotBeHiddenByExtraBytesPastTheEnd() {
        assertFalse(hasCompleteCacheCoverage(100, listOf(0L to 40L, 50L to 100L)))
        assertFalse(hasCompleteCacheCoverage(100, listOf(1L to 100L)))
    }

    @Test
    fun unknownLengthAndMissingTailAreIncomplete() {
        assertFalse(hasCompleteCacheCoverage(-1, listOf(0L to 100L)))
        assertFalse(hasCompleteCacheCoverage(100, listOf(0L to 99L)))
        assertFalse(hasCompleteCacheCoverage(100, emptyList()))
    }

    @Test
    fun overlapsAndLargeLengthsAreSafe() {
        assertTrue(hasCompleteCacheCoverage(100, listOf(0L to 60L, 50L to 50L)))
        assertTrue(hasCompleteCacheCoverage(Long.MAX_VALUE, listOf(0L to 10L, 10L to Long.MAX_VALUE)))
    }
}
