package moe.susil.sonora.playback

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Cancel only the speculative waiter when it no longer serves a purpose.
 * The real playback request may still be awaiting a shared resolution.
 */
internal suspend fun runSpeculativeWarmup(
    warm: suspend () -> Unit,
    invalidated: suspend () -> Unit,
    preferredReady: suspend () -> Boolean,
) = coroutineScope {
    val warming = launch { warm() }
    val closed = launch {
        invalidated()
        warming.cancel()
    }
    val preferred = launch {
        if (preferredReady()) warming.cancel()
    }
    try {
        warming.join()
    } finally {
        closed.cancel()
        preferred.cancel()
    }
}
