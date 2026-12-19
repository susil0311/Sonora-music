package moe.susil.sonora.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class DirectStartupBudgetTest {
    @Test fun defaultUsesSevenSecondPreference() {
        assertEquals(7_000L, directStartupWaitMs(7_000L))
    }

    @Test fun keepsTimeForNextTrackBuffering() {
        assertEquals(15_000L, directStartupWaitMs(30_000L))
    }

    @Test fun lateJoinDoesNotRestartTimeout() {
        assertEquals(2_000L, directRemainingWaitMs(7_000L, 5_000L))
        assertEquals(0L, directRemainingWaitMs(7_000L, 8_000L))
    }

    @Test fun invalidBudgetOrElapsedIsClamped() {
        assertEquals(0L, directStartupWaitMs(-1L))
        assertEquals(7_000L, directRemainingWaitMs(7_000L, -1L))
    }
}
