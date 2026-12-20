package moe.susil.sonora.ringtone

internal object RingtoneWaveformMath {
    /** Limit PCM reads while maintaining at least two samples per bin where possible. */
    fun samplingStride(sampleRate: Int, binsPerFrame: Double): Int =
        minOf(32, (sampleRate / 2_000).coerceAtLeast(1),
            (0.5 / binsPerFrame).toInt().coerceAtLeast(1))

    /** Return an independent snapshot; never turn unknown bins into measured silence. */
    fun normalize(peaks: FloatArray): FloatArray {
        val max = peaks.maxOrNull()?.coerceAtLeast(0f) ?: 0f
        return FloatArray(peaks.size) { i ->
            if (peaks[i] < 0f || max == 0f) peaks[i] else peaks[i] / max
        }
    }
}
