package moe.susil.sonora.playback

import org.junit.Assert.*
import org.junit.Test

class QueueSelectionTimingTest {
    @Test fun staleCallbacksCannotConsumeNewSelection() {
        val timing = QueueSelectionTiming()
        assertEquals(20L, timing.begin("old", 10L, 30L, true))
        timing.begin("new", 50L, 60L, true)
        assertNull(timing.firstAudio("old", 70L))
        assertEquals(30L, timing.firstAudio("new", 80L))
        assertNull(timing.firstAudio("new", 90L))
    }

    @Test fun rejectRemoteInvalidOrSupersededSamples() {
        val timing = QueueSelectionTiming()
        assertNull(timing.begin("a", 10, 20, false))
        assertNull(timing.begin("a", 30, 20, true))
        timing.begin("a", 10, 20, true)
        timing.retainOnly("b")
        assertNull(timing.firstAudio("a", 40))
    }
}
