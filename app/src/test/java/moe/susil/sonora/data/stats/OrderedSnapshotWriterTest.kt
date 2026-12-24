package moe.susil.sonora.data.stats

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class OrderedSnapshotWriterTest {
    @Test fun newerSnapshotsWaitForEarlierWrites() = runBlocking {
        val writer = OrderedSnapshotWriter(this)
        val release = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val order = mutableListOf<Int>()
        writer.submit {
            started.complete(Unit)
            release.await()
            order += 1
        }
        started.await()
        writer.submit { order += 2 }
        // A caller with no dirty data can still await the pending writer.
        val barrier = writer.tail()
        try {
            assertNotNull(barrier)
            assertFalse(barrier!!.isCompleted)
        } finally {
            release.complete(Unit)
        }
        barrier!!.join()
        assertEquals(listOf(1, 2), order)
    }
}
