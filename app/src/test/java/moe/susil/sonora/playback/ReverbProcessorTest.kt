package moe.susil.sonora.playback

import org.junit.Assert.*
import org.junit.Test

class ReverbProcessorTest {
    @Test fun disabledPreservesPcm() {
        val processor = ReverbProcessor()
        processor.configure(48000, 2)
        val original = floatArrayOf(0.25f, -0.5f, 1f, -1f)
        val actual = original.copyOf()
        processor.process(actual, actual.size)
        assertArrayEquals(original, actual, 0f)
        assertFalse(processor.isActive)
    }

    @Test fun impulseProducesFiniteTail() {
        val processor = ReverbProcessor()
        processor.configure(48000, 2)
        processor.setTarget(true, ReverbSettings.DEFAULT)
        val samples = FloatArray(48000 * 2)
        samples[0] = 0.5f
        samples[1] = 0.5f
        processor.process(samples, samples.size)
        assertTrue(samples.all { it.isFinite() })
        assertTrue(samples.drop(2).any { it != 0f })
        assertTrue(processor.isActive)
        processor.reset()
        assertFalse(processor.isActive)
    }

    @Test fun settingsRoundTripAndSanitize() {
        val settings = ReverbSettings.DEFAULT.withPreset(ReverbPreset.ROOM)
        assertEquals(settings, ReverbSettings.decode(settings.encode()))
        assertEquals(ReverbSettings.DEFAULT.mix, ReverbSettings.decode("1,999,1,NaN,Infinity").mix)
        assertEquals(200, ReverbSettings.decode("1,999,1,NaN,Infinity").preDelayMs)
    }
}
