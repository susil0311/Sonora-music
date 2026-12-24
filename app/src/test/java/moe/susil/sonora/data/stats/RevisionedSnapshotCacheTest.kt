package moe.susil.sonora.data.stats

import org.junit.Assert.*
import org.junit.Test

class RevisionedSnapshotCacheTest {
    @Test fun resultIsReusableOnlyForMatchingInputs() {
        val cache = RevisionedSnapshotCache<String, String>()
        val revision = cache.captureRevision()
        cache.putIfCurrent("month", revision, "result")
        assertEquals("result", cache.get("month", revision))
        assertNull(cache.get("year", revision))
    }

    @Test fun invalidationRejectsOldComputedResult() {
        val cache = RevisionedSnapshotCache<String, String>()
        val old = cache.captureRevision()
        cache.invalidate()
        val current = cache.captureRevision()
        cache.putIfCurrent("month", old, "stale result")
        assertNull(cache.get("month", current))
        cache.putIfCurrent("month", current, "fresh result")
        cache.putIfCurrent("month", old, "late stale result")
        assertEquals("fresh result", cache.get("month", current))
    }

    @Test fun simultaneousInvalidationMakesPreviouslyCachedResultUnavailable() {
        val cache = RevisionedSnapshotCache<String, String>()
        val old = cache.captureRevision()
        cache.putIfCurrent("month", old, "old")
        cache.invalidate()
        assertNull(cache.get("month", old))
        assertNull(cache.get("month", cache.captureRevision()))
    }
}
