package moe.susil.sonora.playback

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeculativeWarmupTest {
    @Test fun abandonedTrackCancelsWarmup() = runBlocking {
        withTimeout(2_000) {
            val started = CompletableDeferred<Unit>()
            val closed = CompletableDeferred<Unit>()
            val stopped = CompletableDeferred<Unit>()
            val job = launch {
                runSpeculativeWarmup(
                    warm = { try { started.complete(Unit); awaitCancellation() } finally { stopped.complete(Unit) } },
                    invalidated = { closed.await() },
                    preferredReady = { awaitCancellation() },
                )
            }
            started.await()
            closed.complete(Unit)
            job.join()
            assertTrue(stopped.isCompleted)
        }
    }

    @Test fun readyPreferredSourceCancelsWarmup() = runBlocking {
        withTimeout(2_000) {
            val started = CompletableDeferred<Unit>()
            val preferred = CompletableDeferred<Boolean>()
            val stopped = CompletableDeferred<Unit>()
            val job = launch {
                runSpeculativeWarmup(
                    warm = { try { started.complete(Unit); awaitCancellation() } finally { stopped.complete(Unit) } },
                    invalidated = { awaitCancellation() },
                    preferredReady = { preferred.await() },
                )
            }
            started.await()
            preferred.complete(true)
            job.join()
            assertTrue(stopped.isCompleted)
        }
    }

    @Test fun missingPreferredSourceAllowsFallbackToFinish() = runBlocking {
        withTimeout(2_000) {
            val preferred = CompletableDeferred<Boolean>()
            val finished = CompletableDeferred<Unit>()
            runSpeculativeWarmup(
                warm = { preferred.await(); finished.complete(Unit) },
                invalidated = { awaitCancellation() },
                preferredReady = { preferred.complete(false); false },
            )
            assertTrue(finished.isCompleted)
        }
    }
}
