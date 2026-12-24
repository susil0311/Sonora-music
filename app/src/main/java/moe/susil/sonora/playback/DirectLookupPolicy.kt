package moe.susil.sonora.playback

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select

/**
 * Return a direct stream only while its source is still eligible. A caller
 * whose policy changes can leave immediately without cancelling a shared
 * resolution another player/preloader may still be waiting on.
 */
internal suspend fun <T : Any> awaitDirectLookupResult(
    work: Deferred<T?>,
    eligibilityChanges: Flow<Unit>,
    isActive: () -> Boolean,
    isEligible: (T) -> Boolean,
): T? = coroutineScope {
    if (!isActive()) return@coroutineScope null

    val disabled = async(start = CoroutineStart.UNDISPATCHED) {
        eligibilityChanges.first { !isActive() }
    }
    try {
        select<T?> {
            disabled.onAwait { null }
            work.onAwait { value -> value?.takeIf { isActive() && isEligible(it) } }
        }
    } finally {
        disabled.cancel()
    }
}
