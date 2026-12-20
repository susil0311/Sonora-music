package moe.susil.sonora.ringtone

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RingtoneWaveformMathTest {
    @Test fun normalSongUsesSparsePcmSampling() {
        val binsPerFrame = 1200.0 / (240 * 48_000)
        assertEquals(24, RingtoneWaveformMath.samplingStride(48_000, binsPerFrame))
    }

    @Test fun shortClipsReceiveDenserSampling() {
        val binsPerFrame = 1200.0 / (0.5 * 48_000)
        val stride = RingtoneWaveformMath.samplingStride(48_000, binsPerFrame)
        assertTrue(stride * binsPerFrame <= 0.5)
        assertEquals(10, stride)
    }

    @Test fun partialSnapshotsPreserveUnknownBinsAndMeasuredSilence() {
        val raw = floatArrayOf(-1f, 0f, 0.25f, 0.5f, -1f)
        val snapshot = RingtoneWaveformMath.normalize(raw)
        assertArrayEquals(floatArrayOf(-1f, 0f, 0.5f, 1f, -1f), snapshot, 0f)
        raw[1] = 1f
        assertEquals(0f, snapshot[1], 0f)
    }

    @Test fun silentAndNotYetMeasuredClipsDoNotDivideByZero() {
        val raw = floatArrayOf(-1f, 0f, 0f)
        assertArrayEquals(raw, RingtoneWaveformMath.normalize(raw), 0f)
    }
}
