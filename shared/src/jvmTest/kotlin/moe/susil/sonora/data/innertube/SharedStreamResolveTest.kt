package moe.susil.sonora.data.innertube

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith

class SharedStreamResolveTest {
    @Test
    fun sameTrackSharesWorkEvenWhenOneCallerLeaves() = runBlocking {
        withTimeout(5_000L) {
            val owner = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                val pool = SharedStreamResolve<String, String>(owner)
                val started = CompletableDeferred<Unit>()
                val answer = CompletableDeferred<String>()
                val stopped = CompletableDeferred<Unit>()
                var calls = 0
                val first = async(start = CoroutineStart.UNDISPATCHED) {
                    pool.await("track") {
                        calls++
                        started.complete(Unit)
                        try { answer.await() } finally { stopped.complete(Unit) }
                    }
                }
                started.await()
                val second = async(start = CoroutineStart.UNDISPATCHED) {
                    pool.await("track") { error("A duplicate resolve ran") }
                }
                first.cancelAndJoin()
                assertFalse(stopped.isCompleted)
                answer.complete("stream")
                assertEquals("stream", second.await())
                assertEquals(1, calls)
            } finally {
                owner.cancel()
            }
        }
    }

    @Test
    fun losingLastWaiterCancelsOldTrackWithoutAffectingNewTrack() = runBlocking {
        withTimeout(5_000L) {
            val owner = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                val pool = SharedStreamResolve<String, String>(owner)
                val started = CompletableDeferred<Unit>()
                val stopped = CompletableDeferred<Unit>()
                val old = async(start = CoroutineStart.UNDISPATCHED) {
                    pool.await("old") {
                        started.complete(Unit)
                        try { awaitCancellation() } finally { stopped.complete(Unit) }
                    }
                }
                started.await()
                val nextAnswer = CompletableDeferred<String>()
                val next = async(start = CoroutineStart.UNDISPATCHED) {
                    pool.await("next") { nextAnswer.await() }
                }
                old.cancelAndJoin()
                stopped.await()
                assertFalse(next.isCompleted)
                nextAnswer.complete("next URL")
                assertEquals("next URL", next.await())
                // A later tap on the abandoned track gets a fresh resolve.
                assertEquals("new URL", pool.await("old") { "new URL" })
            } finally {
                owner.cancel()
            }
        }
    }

    @Test
    fun failedResolveDoesNotPoisonFutureAttempts() = runBlocking {
        withTimeout(5_000L) {
            val owner = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                val pool = SharedStreamResolve<String, String>(owner)
                assertFailsWith<IllegalStateException> { pool.await("track") { error("temporary failure") } }
                assertEquals("recovered", pool.await("track") { "recovered" })
            } finally {
                owner.cancel()
            }
        }
    }

    @Test
    fun tapPromotesExistingPrefetchWithoutStartingAnotherRequest() = runBlocking {
        withTimeout(5_000L) {
            val pool = SharedStreamResolve<String, String>(this)
            val started = CompletableDeferred<Unit>()
            val prefetch = async {
                pool.awaitPrioritized("same", selected = false) { priority ->
                    started.complete(Unit)
                    priority.await()
                    "resolved"
                }
            }
            started.await()
            val tap = pool.awaitPrioritized("same", selected = true) { error("duplicate request") }
            assertEquals("resolved", tap)
            assertEquals(tap, prefetch.await())
        }
    }
}
