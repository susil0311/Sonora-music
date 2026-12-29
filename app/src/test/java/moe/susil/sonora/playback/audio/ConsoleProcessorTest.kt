package moe.susil.sonora.playback.audio

import org.junit.Assert.*
import org.junit.Test

class ConsoleProcessorTest {
    private val processor = ConsoleProcessor().apply { configure(48000, 2) }
    private val on = StudioState(enabled = true, scene = Scene.CINEMA)

    @Test fun dryAndExclusivePathsDoNotChangeSamples() {
        for (state in listOf(on.copy(enabled = false), on.copy(comparing = true), StudioState(enabled = true), on)) {
            val data = floatArrayOf(.3f, -.7f)
            assertFalse(processor.process(data, data.size, state, state == on))
            assertArrayEquals(floatArrayOf(.3f, -.7f), data, 0f)
        }
        processor.configure(48000, 1)
        assertFalse(processor.process(FloatArray(100), 100, on, false))
    }

    @Test fun monoConvergesAndNewTracksDoNotInheritRoomTail() {
        val state = on.copy(controls = mapOf(Dial.MONO to 1f, Dial.DEPTH to .6f))
        val data = FloatArray(2048) { if (it % 2 == 0) .4f else 0f }
        assertTrue(processor.process(data, data.size, state, false))
        assertEquals(data[2046], data[2047], .00001f)
        processor.reset()
        val silence = FloatArray(16000)
        processor.process(silence, silence.size, state, false)
        assertTrue(silence.all { it == 0f })
    }

    @Test fun allScenesStayFiniteAtSupportedRates() {
        for (rate in listOf(16000, 44100, 48000, 96000)) {
            processor.configure(rate, 2)
            for (scene in Scene.entries) {
                val data = FloatArray(8192) { if (it % 32 == 0) .7f else 0f }
                val settings = on.copy(scene = scene, eq = List(10) { 9f },
                    controls = mapOf(Dial.Q to .3f, Dial.PEAK to 9f, Dial.DEPTH to 1f, Dial.TAIL to .75f))
                assertTrue(processor.process(data, data.size, settings, false))
                assertTrue(data.all { it.isFinite() })
            }
        }
    }
}
