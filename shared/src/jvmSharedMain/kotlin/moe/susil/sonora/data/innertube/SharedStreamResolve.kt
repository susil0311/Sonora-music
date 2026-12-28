package moe.susil.sonora.data.innertube

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/** Shares an independent resolve only as long as at least one caller needs it. */
class SharedStreamResolve<K, V>(private val scope: CoroutineScope) {
    private class Flight<V>(val work: Deferred<V>, val priority: CompletableDeferred<Unit>, var waiters: Int = 1)

    private val lock = Any()
    private val flights = HashMap<K, Flight<V>>()

    /** Signal an existing request only. Completing outside the lock can resume a waiter. */
    internal fun promote(key: K): Boolean {
        val signal = synchronized(lock) { flights[key]?.priority } ?: return false
        return signal.complete(Unit)
    }

    suspend fun await(
        key: K,
        context: CoroutineContext = EmptyCoroutineContext,
        resolve: suspend () -> V,
    ): V = awaitPrioritized(key, context, false) { resolve() }

    /** Promote a shared request without replacing the work or losing its waiters. */
    internal suspend fun awaitPrioritized(
        key: K,
        context: CoroutineContext = EmptyCoroutineContext,
        selected: Boolean,
        resolve: suspend (Deferred<Unit>) -> V,
    ): V {
        val flight = synchronized(lock) {
            flights[key]?.takeUnless { it.work.isCancelled }?.also { it.waiters++ }
                ?: run {
                    val priority = CompletableDeferred<Unit>()
                    val work = scope.async(context, start = CoroutineStart.LAZY) { resolve(priority) }
                    val created = Flight(work, priority)
                    flights[key] = created
                    work.invokeOnCompletion {
                        synchronized(lock) {
                            if (flights[key] === created) flights.remove(key)
                        }
                    }
                    created
                }
        }
        try {
            if (selected) flight.priority.complete(Unit)
            flight.work.start()
            return flight.work.await()
        } finally {
            val abandoned = synchronized(lock) {
                flight.waiters--
                if (flight.waiters == 0 && flights[key] === flight && !flight.work.isCompleted) {
                    flights.remove(key)
                    true
                } else false
            }
            // Remove first, cancel outside the lock. A new caller will never
            // inherit a cancelled resolve, and other keys are unaffected.
            if (abandoned) flight.work.cancel()
        }
    }
}
