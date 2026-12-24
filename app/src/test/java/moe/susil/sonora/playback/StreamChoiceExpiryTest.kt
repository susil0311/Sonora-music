package moe.susil.sonora.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class StreamChoiceExpiryTest {

    @Test fun expiredEntryIsRemoved() {
        val choices = ConcurrentHashMap<String, Long>()
        choices["track"] = 10L
        assertNull(choices.getUnexpired("track") { it < 20L })
        assertFalse(choices.containsKey("track"))
    }

    @Test fun freshEntryRemains() {
        val choices = ConcurrentHashMap<String, Long>()
        choices["track"] = 30L
        assertEquals(30L, choices.getUnexpired("track") { it < 20L } ?: -1L)
        assertEquals(30L, choices["track"] ?: -1L)
    }

    @Test fun replacementDuringExpiryIsNotEvicted() {
        val choices = ConcurrentHashMap<String, Long>()
        choices["track"] = 10L
        val current = choices.getUnexpired("track") { at ->
            // Deterministically simulate a prefetch pin arriving while an
            // earlier reader is checking the expired snapshot.
            if (at == 10L) choices["track"] = 30L
            at < 20L
        }
        assertEquals(30L, current ?: -1L)
        assertEquals(30L, choices["track"] ?: -1L)
    }

    @Test fun missingEntryDoesNotEvaluateExpiry() {
        val choices = ConcurrentHashMap<String, Long>()
        assertNull(choices.getUnexpired("track") { error("missing entry") })
    }
}
