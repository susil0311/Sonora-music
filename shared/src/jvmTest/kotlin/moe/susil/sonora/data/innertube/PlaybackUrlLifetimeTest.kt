package moe.susil.sonora.data.innertube

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackUrlLifetimeTest {
    @Test fun cacheNeverOutlivesKnownExpiry() {
        fun ttl(query: String) = playbackUrlLifetimeMs("https://example.invalid/file?$query", 100_000L, 60_000L)
        assertEquals(60_000L, ttl("id=1"))
        assertEquals(60_000L, ttl("expire=999"))
        assertEquals(60_000L, ttl("expire=invalid"))
        assertEquals(5_000L, ttl("id=1&expire=120&other=2"))
        assertEquals(0L, ttl("expire=110"))
        assertEquals(0L, ttl("expire=99"))
    }
}
