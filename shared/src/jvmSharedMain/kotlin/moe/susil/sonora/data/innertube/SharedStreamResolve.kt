package moe.susil.sonora.data.innertube

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/** Shares an independent resolve only as long as at least one caller needs it. */
internal class SharedStreamResolve<K, V>(private val scope: CoroutineScope) {
    private class Flight<V>(val work: Deferred<V>, var waiters: Int = 1)

    private val lock = Any()
    private val flights = HashMap<K, Flight<V>>()

    suspend fun await(
        key: K,
        context: CoroutineContext = EmptyCoroutineContext,
        resolve: suspend () -> V,
    ): V {
        val flight = synchronized(lock) {
            flights[key]?.takeUnless { it.work.isCancelled }?.also { it.waiters++ }
                ?: run {
                    val work = scope.async(context, start = CoroutineStart.LAZY) { resolve() }
                    val created = Flight(work)
                    flights[key] = created
                    work.invokeOnCompletion {
                        synchronized(lock) {
                            if (flights[key] === created) flights.remove(key)
                            Unit
                        }
                    }
                    created
                }
        }
        try {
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
