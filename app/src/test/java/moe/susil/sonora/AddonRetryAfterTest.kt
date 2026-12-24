package moe.susil.sonora

import moe.susil.sonora.data.sources.addon.addonRetryAfterMs
import org.junit.Assert.assertEquals
import org.junit.Test

class AddonRetryAfterTest {
    @Test
    fun `delta seconds and HTTP dates honor cooldowns`() {
        assertEquals(20_000L, addonRetryAfterMs("20", 0, 0L))
        assertEquals(25_000L, addonRetryAfterMs("Thu, 01 Jan 1970 00:00:30 GMT", 0, 5_000L))
        assertEquals(60_000L, addonRetryAfterMs("120", 0, 0L))
    }

    @Test
    fun `invalid or expired dates use bounded backoff`() {
        assertEquals(500L, addonRetryAfterMs(null, 0, 0L))
        assertEquals(1_000L, addonRetryAfterMs("invalid", 1, 0L))
        assertEquals(2_000L, addonRetryAfterMs("Thu, 01 Jan 1970 00:00:01 GMT", 2, 2_000L))
    }
}
