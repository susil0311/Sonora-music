package moe.susil.sonora.playback

import org.junit.Assert.*
import org.junit.Test

class ControllerConnectionLifetimeTest {
    @Test fun completionAfterDisposalCannotPublishController() {
        val emitted = mutableListOf<String?>()
        val lifetime = ControllerConnectionLifetime<String> { emitted.add(it) }
        lifetime.close()
        lifetime.publish("late controller")
        assertFalse(lifetime.isOpen)
        assertEquals(listOf<String?>(null), emitted)
    }

    @Test fun closeClearsConnectedControllerExactlyOnce() {
        val emitted = mutableListOf<String?>()
        val lifetime = ControllerConnectionLifetime<String> { emitted.add(it) }
        lifetime.publish("controller")
        lifetime.close()
        lifetime.close()
        lifetime.publish("late controller")
        assertEquals(listOf("controller", null), emitted)
    }

    @Test fun oldBindingCannotOverrideNewBinding() {
        var state: String? = null
        val old = ControllerConnectionLifetime<String> { state = it }
        old.close()
        val fresh = ControllerConnectionLifetime<String> { state = it }
        fresh.publish("new")
        old.publish("old")
        old.close()
        assertEquals("new", state)
    }
}
