package moe.susil.sonora.ui.components

import org.junit.Assert.*
import org.junit.Test

class MiniPlayerProgressTest {
    @Test fun unknownDurationDoesNotShowFalseProgress() {
        assertNull(miniPlayerProgressFraction(500L, 0L))
        assertNull(miniPlayerProgressFraction(500L, -1L))
    }

    @Test fun progressClampsToTrackBoundaries() {
        assertEquals(0f, miniPlayerProgressFraction(-10L, 1000L)!!, 0f)
        assertEquals(1f, miniPlayerProgressFraction(2000L, 1000L)!!, 0f)
    }

    @Test fun normalProgressUsesDuration() {
        assertEquals(.25f, miniPlayerProgressFraction(250L, 1000L)!!, .0001f)
    }
}
