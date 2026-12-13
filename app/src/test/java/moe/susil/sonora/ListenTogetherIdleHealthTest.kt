package moe.susil.sonora

import moe.susil.sonora.data.listentogether.ListenTogether
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenTogetherIdleHealthTest {
    @Test
    fun `only explicit room and membership errors stop reconnecting`() {
        assertTrue(ListenTogether.membershipExpired(404, "no_such_party"))
        assertTrue(ListenTogether.membershipExpired(401, "bad_token"))
        assertFalse(ListenTogether.membershipExpired(404, "http_404"))
        assertFalse(ListenTogether.membershipExpired(401, "http_401"))
        assertFalse(ListenTogether.membershipExpired(503, "no_such_party"))
    }

    @Test
    fun `screen closed never probes`() {
        assertTrue(ListenTogether.shouldSkipIdleProbe(false, false, false, null))
        assertTrue(ListenTogether.shouldSkipIdleProbe(false, false, true, false))
        assertTrue(ListenTogether.shouldSkipIdleProbe(false, true, true, false))
    }

    @Test
    fun `live socket never probes idle server`() {
        assertTrue(ListenTogether.shouldSkipIdleProbe(true, true, true, false))
        assertTrue(ListenTogether.shouldSkipIdleProbe(true, true, false, null))
    }

    @Test
    fun `metered with no party skips`() {
        assertTrue(ListenTogether.shouldSkipIdleProbe(true, false, false, true))
    }

    @Test
    fun `open screen probes on wifi or unknown network`() {
        assertFalse(ListenTogether.shouldSkipIdleProbe(true, false, false, false))
        assertFalse(ListenTogether.shouldSkipIdleProbe(true, false, false, null))
    }

    @Test
    fun `in party probes even on metered when socket down`() {
        assertFalse(ListenTogether.shouldSkipIdleProbe(true, false, true, true))
    }
}
