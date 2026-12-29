package moe.susil.sonora.playback.audio

import org.junit.Assert.*
import org.junit.Test

class FieldResponseTest {
    @Test fun lockAndBalance() {
        val bright = StudioState(eq = List(10) { if (it >= 7) 9f else 0f })
        val locked = bright.copy(controls = mapOf(Dial.LOCK to 1f))
        assertSame(locked, locked.matchField())
        assertEquals(.5f, bright.matchField()[Dial.ELEVATION], .0001f)
        assertEquals(0f, StudioState().matchField()[Dial.WIDTH], 0f)
    }

    @Test fun delayedCrossPathAndReset() {
        val zero = FloatArray(2)
        val direct = floatArrayOf(1f,0f)
        val h = Response(48000, direct, floatArrayOf(0f,.25f), zero, direct)
        val ears = EarFilter()
        ears.select(h)
        ears.tick(1f,0f)
        assertEquals(1f, ears.left, 0f)
        assertEquals(0f, ears.right, 0f)
        ears.tick(0f,0f)
        assertEquals(.25f, ears.right, 0f)
        ears.tick(1f,0f)
        ears.select(null)
        ears.select(h)
        ears.tick(0f,0f)
        assertEquals(0f, ears.right, 0f)
    }
}
