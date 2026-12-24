package moe.susil.sonora.playback

import java.util.concurrent.ConcurrentHashMap

/**
 * Expiry is conditional on the exact value read. A concurrent playback or
 * prefetch writer may have installed a new stream while expiry was checked;
 * neither removing by key nor returning an expired snapshot is safe then.
 */
internal fun <K : Any, V : Any> ConcurrentHashMap<K, V>.getUnexpired(
    key: K,
    expired: (V) -> Boolean,
): V? {
    while (true) {
        val value = this[key] ?: return null
        if (!expired(value)) return value
        if (remove(key, value)) return null
        // A replacement may already be valid; check it instead.
    }
}
