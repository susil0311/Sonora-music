package moe.susil.sonora.data.stats

import java.util.concurrent.atomic.AtomicLong

/** One cached result bound to the revision that its caller actually read. */
internal class RevisionedSnapshotCache<K, V : Any> {
    private data class Entry<K, V>(val key: K, val revision: Long, val value: V)

    private val revision = AtomicLong()
    @Volatile private var entry: Entry<K, V>? = null

    fun captureRevision(): Long = revision.get()

    @Synchronized
    fun invalidate() {
        revision.incrementAndGet()
        entry = null
    }

    @Synchronized
    fun get(key: K, readRevision: Long): V? =
        entry?.takeIf {
            it.key == key && it.revision == readRevision && revision.get() == readRevision
        }?.value

    @Synchronized
    fun putIfCurrent(key: K, readRevision: Long, value: V) {
        if (revision.get() == readRevision) entry = Entry(key, readRevision, value)
    }
}
