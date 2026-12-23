package moe.susil.sonora.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExpiringLruCacheTest {
    @Test
    fun evictsOnlyTheLeastRecentlyUsedEntry() {
        val cache = ExpiringLruCache<String, String>(2, 100L) { 0L }
        cache["a"] = "first"
        cache["b"] = "second"
        assertEquals("first", cache["a"])
        cache["c"] = "third"
        assertNull(cache["b"])
        assertEquals("first", cache["a"])
        assertEquals("third", cache["c"])
    }

    @Test
    fun readsDoNotExtendTheExpiryOfAStream() {
        var now = 0L
        val cache = ExpiringLruCache<String, String>(2, 100L) { now }
        cache["track"] = "signed-url"
        now = 99L
        assertEquals("signed-url", cache["track"])
        now = 100L
        assertNull(cache["track"])
    }

    @Test
    fun negativeResultsCanExpireSoonerAndBeReplaced() {
        var now = 0L
        val cache = ExpiringLruCache<String, String>(2, 100L) { now }
        cache.put("track", "missing", 10L)
        now = 10L
        assertNull(cache["track"])
        cache["track"] = "found"
        now = 20L
        assertEquals("found", cache["track"])
    }

    @Test
    fun lateRefusalDoesNotInvalidateAReplacement() {
        val cache = ExpiringLruCache<String, String>(3, 100L) { 0L }
        cache["track"] = "old-url"
        cache["track"] = "fresh-url"
        cache["other"] = "old-url"
        cache.removeIf("track") { it == "old-url" }
        cache.removeMatching { it == "old-url" }
        assertEquals("fresh-url", cache["track"])
        assertNull(cache["other"])
        cache.clear()
        assertNull(cache["track"])
    }
}
