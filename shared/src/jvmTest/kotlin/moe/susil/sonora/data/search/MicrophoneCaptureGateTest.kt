package moe.susil.sonora.data.search

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MicrophoneCaptureGateTest {
    @Test fun exclusiveOwnershipAndIdempotentRelease() {
        val gate = MicrophoneCaptureGate()
        val first = assertNotNull(gate.tryAcquire())
        assertNull(gate.tryAcquire())
        first.close()
        val second = assertNotNull(gate.tryAcquire())
        first.close()
        assertNull(gate.tryAcquire())
        second.close()
        assertNotNull(gate.tryAcquire()).close()
    }
}
