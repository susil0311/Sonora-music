package moe.susil.sonora.data.stats

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Snapshots must reach disk in submission order, not dispatcher scheduling order. */
internal class OrderedSnapshotWriter(private val scope: CoroutineScope) {
    private var last: Job? = null

    @Synchronized
    fun submit(write: suspend () -> Unit): Job {
        val previous = last
        return scope.launch {
            previous?.join()
            write()
        }.also { last = it }
    }

    /** A read can await the already queued tail even if no new snapshot was submitted. */
    @Synchronized
    fun tail(): Job? = last
}
