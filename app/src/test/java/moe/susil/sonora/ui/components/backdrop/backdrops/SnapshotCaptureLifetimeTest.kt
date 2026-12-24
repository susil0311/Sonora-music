package moe.susil.sonora.ui.components.backdrop.backdrops

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SnapshotCaptureLifetimeTest {
    @Test fun newerUnrecordedRequestMakesOlderCaptureStale() {
        assertTrue(snapshotCaptureIsCurrent(3, 0, 3, 3, 0))
        assertFalse(snapshotCaptureIsCurrent(3, 0, 4, 3, 0))
        assertFalse(snapshotCaptureIsCurrent(3, 0, 3, 3, 1))
    }

    @Test fun cancelledScopeStillReleasesAllocatedLayer() = runBlocking {
        val cancelled = Job().apply { cancel() }
        val scope = CoroutineScope(coroutineContext + cancelled)
        var reads = 0
        var releases = 0
        scope.launchSnapshotReadback(release = { releases++ }) { reads++ }.join()
        assertEquals(0, reads)
        assertEquals(1, releases)
    }

    @Test fun successfulReadbackReleasesExactlyOnce() = runBlocking {
        var reads = 0
        var releases = 0
        launchSnapshotReadback(release = { releases++ }) { reads++ }.join()
        assertEquals(1, reads)
        assertEquals(1, releases)
    }
}
