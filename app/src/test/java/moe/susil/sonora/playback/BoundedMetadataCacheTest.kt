package moe.susil.sonora.playback

import org.junit.Assert.*
import org.junit.Test

class BoundedMetadataCacheTest {
    @Test fun capacityEvictsOnlyOldestUntouchedEntry() {
        val cache = BoundedMetadataCache<String, String>(2)
        cache.put("old", "a")
        cache.put("recent", "b")
        assertEquals("a", cache["old"])
        cache.put("new", "c")
        assertNull(cache["recent"])
        assertEquals("a", cache["old"])
        assertEquals("c", cache["new"])
    }

    @Test fun updatingEntryReturnsOldMetadataAndDoesNotEvictAnother() {
        val cache = BoundedMetadataCache<String, String>(2)
        cache.put("a", "first")
        cache.put("b", "second")
        assertEquals("first", cache.put("a", "updated"))
        assertEquals("second", cache["b"])
        assertEquals("updated", cache["a"])
    }

    @Test fun playedMarkerCanBeRemovedWithoutClearingOthers() {
        val cache = BoundedMetadataCache<String, Unit>(2)
        cache.put("one", Unit)
        cache.put("two", Unit)
        assertTrue("one" in cache)
        cache.remove("one")
        assertFalse("one" in cache)
        assertTrue("two" in cache)
    }
}
