package moe.susil.sonora.playback

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow

/**
 * A bounded, allocation-free-per-block stereo reverb. Four damped feedback
 * delays per channel create the tail; wet gain is smoothed across settings
 * changes. Multichannel formats are deliberately left untouched.
 */
class ReverbProcessor {
    private data class Target(val enabled: Boolean, val settings: ReverbSettings)
    @Volatile private var target = Target(false, ReverbSettings.DEFAULT)
    @Volatile var isActive = false
        private set

    private class Delay(val length: Int) {
        val data = FloatArray(length)
        var position = 0
        var low = 0f
        var feedback = 0f
        fun clear() {
            data.fill(0f)
            position = 0
            low = 0f
        }
        fun next(input: Float, damping: Float): Float {
            val delayed = data[position]
            low += damping * (delayed - low)
            data[position] = input + low * feedback
            position++
            if (position == length) position = 0
            return delayed
        }
    }

    private var rate = 0
    private var channels = 0
    private var left = emptyArray<Delay>()
    private var right = emptyArray<Delay>()
    private var pre = FloatArray(0)
    private var preIndex = 0
    private var wet = 0f
    private var applied: Target? = null
    private var damping = 1f
    private var preFrames = 0
    private var width = 1f

    fun setTarget(enabled: Boolean, settings: ReverbSettings) {
        target = Target(enabled, settings.clamped())
    }

    fun configure(sampleRate: Int, channelCount: Int) {
        rate = sampleRate
        channels = channelCount
        if (rate <= 0 || channels !in 1..2) {
            left = emptyArray()
            right = emptyArray()
            pre = FloatArray(0)
            reset()
            return
        }
        fun bank(times: IntArray) = Array(times.size) { index ->
            Delay((rate.toLong() * times[index] / 1000).toInt().coerceAtLeast(1))
        }
        left = bank(intArrayOf(29, 37, 41, 53))
        right = bank(intArrayOf(31, 39, 47, 59))
        pre = FloatArray((rate / 5 + 1).coerceAtLeast(1))
        reset()
    }

    fun reset() {
        left.forEach { it.clear() }
        right.forEach { it.clear() }
        pre.fill(0f)
        preIndex = 0
        wet = 0f
        applied = null
        isActive = false
    }

    fun process(samples: FloatArray, sampleCount: Int) {
        if (channels !in 1..2 || rate <= 0 || pre.isEmpty()) return
        val next = target
        if (!next.enabled && !isActive) return
        if (applied != next) {
            val s = next.settings
            for (delay in left) delay.feedback = 10.0.pow(-3.0 * delay.length * 1000 / (rate.toDouble() * s.decayMs)).toFloat()
            for (delay in right) delay.feedback = 10.0.pow(-3.0 * delay.length * 1000 / (rate.toDouble() * s.decayMs)).toFloat()
            damping = (1.0 - exp(-2 * PI * s.dampingHz.coerceAtMost(rate / 2) / rate)).toFloat()
            preFrames = (rate.toLong() * s.preDelayMs / 1000).toInt().coerceIn(0, pre.lastIndex)
            width = s.width
            applied = next
        }
        val desired = if (next.enabled) next.settings.mix else 0f
        if (wet == 0f && desired == 0f) {
            if (isActive) reset()
            return
        }
        isActive = true
        val coefficient = (1.0 - exp(-1.0 / (rate * 0.025))).toFloat()
        val count = sampleCount.coerceIn(0, samples.size)
        var i = 0
        while (i + channels <= count) {
            val a = samples[i]
            val b = if (channels == 2) samples[i + 1] else a
            val input = (a + b) * 0.5f
            val readIndex = preIndex - preFrames
            val delayed = if (preFrames == 0) input else pre[if (readIndex < 0) readIndex + pre.size else readIndex]
            pre[preIndex] = input
            preIndex++
            if (preIndex == pre.size) preIndex = 0
            var l = 0f
            var r = 0f
            for (j in left.indices) {
                l += left[j].next(delayed, damping)
                r += right[j].next(delayed, damping)
            }
            l *= 0.25f
            r *= 0.25f
            val mid = (l + r) * 0.5f
            wet += coefficient * (desired - wet)
            samples[i] = a * (1f - wet) + (mid + (l - mid) * width) * wet
            if (channels == 2) samples[i + 1] = b * (1f - wet) + (mid + (r - mid) * width) * wet
            i += channels
        }
        if (desired == 0f && wet < 0.0001f) reset()
    }
}
