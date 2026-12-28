package moe.susil.sonora.data.innertube

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FastHedgeHintTest {
    @Test
    fun tapReleasesPrefetchDelayWithoutCancellingThePrimary() = runBlocking {
        withTimeout(5_000L) {
            val primary = CompletableDeferred<Unit>()
            val tap = CompletableDeferred<Unit>()
            val waiting = async(start = CoroutineStart.UNDISPATCHED) {
                awaitPlaybackHedge(primary, tap, 60_000L)
            }
            assertFalse(waiting.isCompleted)
            tap.complete(Unit)
            waiting.await()
            assertFalse(primary.isCompleted)
            primary.complete(Unit)
        }
        Unit
    }

    @Test
    fun backgroundWaitEndsOnPrimaryCompletion() = runBlocking {
        withTimeout(5_000L) {
            val primary = CompletableDeferred<Unit>()
            val waiting = async(start = CoroutineStart.UNDISPATCHED) {
                awaitPlaybackHedge(primary, null, 60_000L)
            }
            assertFalse(waiting.isCompleted)
            primary.complete(Unit)
            waiting.await()
        }
    }

    @Test
    fun noEarlyHedgeUntilThereIsAFastSuccessfulFallback() {
        val hint = FastHedgeHint()
        assertFalse(hint.isRecent(1_000L))
        hint.record(2_000L, 1_001L)
        assertFalse(hint.isRecent(2_001L))
        hint.record(3_000L, 450L)
        assertTrue(hint.isRecent(3_001L))
        assertFalse(hint.isRecent(2_999L))
        assertFalse(hint.isRecent(603_000L))
    }

    @Test
    fun slowFallbackOrSettingsChangeRemovesTheHint() {
        val hint = FastHedgeHint()
        hint.record(1_000L, 500L)
        hint.record(2_000L, 1_500L)
        assertFalse(hint.isRecent(2_001L))
        hint.record(3_000L, 500L)
        hint.clear()
        assertFalse(hint.isRecent(3_001L))
    }
}
