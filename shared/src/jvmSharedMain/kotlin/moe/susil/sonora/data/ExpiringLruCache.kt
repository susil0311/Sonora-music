package moe.susil.sonora.data

/**
 * Small, thread-safe, access-ordered cache for disposable process-local data.
 * Expiry is based on the time of insertion, not on wall-clock time or access.
 * Values are non-null so callers can distinguish a cache miss from a cached
 * negative result by wrapping the latter explicitly.
 */
class ExpiringLruCache<K, V : Any>(
    private val maxEntries: Int,
    private val ttlMs: Long,
    private val now: () -> Long = { MonotonicClock.nowMs() },
) {
    private data class Entry<V>(val value: V, val inserted: Long, val ttl: Long)
    private val entries = LinkedHashMap<K, Entry<V>>(16, 0.75f, true)

    init {
        require(maxEntries > 0 && ttlMs > 0)
    }

    @Synchronized
    operator fun get(key: K): V? {
        val entry = entries[key] ?: return null
        val age = now() - entry.inserted
        if (age < 0 || age >= entry.ttl) {
            entries.remove(key)
            return null
        }
        return entry.value
    }

    @Synchronized
    fun put(key: K, value: V, lifetimeMs: Long = ttlMs) {
        require(lifetimeMs > 0)
        entries[key] = Entry(value, now(), lifetimeMs)
        while (entries.size > maxEntries) {
            val oldest = entries.entries.iterator()
            oldest.next()
            oldest.remove()
        }
    }

    operator fun set(key: K, value: V) = put(key, value)

    @Synchronized
    fun remove(key: K) {
        entries.remove(key)
    }

    /** Invalidate only the rendition that failed, not a newer replacement. */
    @Synchronized
    fun removeIf(key: K, predicate: (V) -> Boolean) {
        val entry = entries[key] ?: return
        if (predicate(entry.value)) entries.remove(key)
    }

    @Synchronized
    fun removeMatching(predicate: (V) -> Boolean) {
        entries.entries.removeAll { predicate(it.value.value) }
    }

    @Synchronized
    fun clear() = entries.clear()
}
