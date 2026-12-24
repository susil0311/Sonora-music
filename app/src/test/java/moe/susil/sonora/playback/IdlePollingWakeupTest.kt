package moe.susil.sonora.playback

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class IdlePollingWakeupTest {
    @Test fun onlyFullyIdlePlaybackMaySlowDown() {
        assertTrue(canSlowIdlePlaybackPolling(false, false, false))
        assertFalse(canSlowIdlePlaybackPolling(true, true, false))
        assertFalse(canSlowIdlePlaybackPolling(false, true, false)) // buffering / awaiting focus
        assertFalse(canSlowIdlePlaybackPolling(false, false, true)) // active transition or UI
    }

    @Test fun earlierWakeupIsRetainedButRepeatedEventsCoalesce() = runBlocking {
        val wakeup = IdlePollingWakeup()
        repeat(20) { wakeup.signal() }
        assertTrue(withTimeout(1_000) { wakeup.await(60_000) })
        assertFalse(wakeup.await(25))
    }

    @Test fun subsequentEventsCanWakeAnotherIdleWait() = runBlocking {
        val wakeup = IdlePollingWakeup()
        repeat(2) {
            wakeup.signal()
            assertTrue(withTimeout(1_000) { wakeup.await(60_000) })
        }
    }
}
