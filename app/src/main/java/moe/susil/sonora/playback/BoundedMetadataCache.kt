package moe.susil.sonora.playback

/** Thread-safe access-ordered metadata bookkeeping, without a full-map reset. */
internal class BoundedMetadataCache<K, V : Any>(private val maxEntries: Int) {
    init { require(maxEntries > 0) }

    private val entries = LinkedHashMap<K, V>(16, 0.75f, true)

    @Synchronized
    operator fun get(key: K): V? = entries[key]

    @Synchronized
    operator fun contains(key: K): Boolean = entries[key] != null

    @Synchronized
    fun put(key: K, value: V): V? {
        val previous = entries.put(key, value)
        if (entries.size > maxEntries) {
            entries.entries.iterator().apply { next(); remove() }
        }
        return previous
    }

    @Synchronized
    fun remove(key: K): V? = entries.remove(key)
}
