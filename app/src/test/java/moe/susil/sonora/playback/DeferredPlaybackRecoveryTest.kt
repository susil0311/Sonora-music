package moe.susil.sonora.playback

import org.junit.Assert.*
import org.junit.Test

class DeferredPlaybackRecoveryTest {
    private val gate = DeferredPlaybackRecovery<Any, String, Any>()
    private val player = Any()
    private val error = Any()

    @Test fun unchangedAttemptCanRecover() {
        val ticket = gate.capture(player, "track", error)
        assertTrue(gate.allows(ticket, player, "track", error))
    }

    @Test fun seekOrReselectionInvalidatesEvenIdenticalTrack() {
        val ticket = gate.capture(player, "track", error)
        gate.invalidate()
        assertFalse(gate.allows(ticket, player, "track", error))
        assertTrue(gate.allows(gate.capture(player, "track", error), player, "track", error))
    }

    @Test fun replacementPlayerCannotBeMutatedByOldRepair() {
        val ticket = gate.capture(player, "track", error)
        assertFalse(gate.allows(ticket, Any(), "track", error))
    }

    @Test fun changedItemOrErrorInvalidatesRepair() {
        val ticket = gate.capture(player, "track", error)
        assertFalse(gate.allows(ticket, player, "different", error))
        assertFalse(gate.allows(ticket, player, "track", Any()))
        assertFalse(gate.allows(ticket, player, "track", null))
    }

    @Test fun healthyItemRepairCannotOverwriteNewFailure() {
        val ticket = gate.capture(player, "track", null)
        assertTrue(gate.allows(ticket, player, "track", null))
        assertFalse(gate.allows(ticket, player, "track", error))
    }
}
