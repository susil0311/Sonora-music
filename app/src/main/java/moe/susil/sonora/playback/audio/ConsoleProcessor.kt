package moe.susil.sonora.playback.audio

import kotlin.math.*

/** One per decoder. Fixed memory, no allocation or I/O inside the sample loop. */
internal class ConsoleProcessor {
    private val ears = EarFilter()
    private val exciteL = Exciter()
    private val exciteR = Exciter()
    var treble = "Idle"
        private set
    private var enhancedFrames = 0
    private var rate = 0
    private var stereo = false
    private val left = FloatArray(16384)
    private val right = FloatArray(16384)
    private val filters = Array(11) { Bell() }
    private var previous: StudioState? = null
    private var cursor = 0
    private var lowL = 0f
    private var lowR = 0f
    private var sub = 0f
    private var lastL = 0f
    private var lastR = 0f
    private var wind = 0f
    private var seed = 173
    private var phase = 0.0
    private var wet = 0f
    private var position = 0f
    private var earPan = 0f
    private var trackedHeight = 0f
    private var gain = 1f

    fun configure(sampleRate: Int, channels: Int) {
        rate = sampleRate
        stereo = channels == 2
        reset()
    }
    fun supportsFormat() = stereo && rate in 16000..96000
    fun reset() {
        treble = "Idle"
        enhancedFrames = 0
        ears.select(null)
        exciteL.clear()
        exciteR.clear()
        left.fill(0f); right.fill(0f)
        filters.forEach { it.clear() }
        cursor = 0
        lowL = 0f; lowR = 0f; lastL = 0f; lastR = 0f; sub = 0f
        phase = 0.0; wind = 0f; wet = 0f; position = 0f; earPan = 0f; trackedHeight = 0f
        previous = null
    }

    fun process(samples: FloatArray, count: Int, s: StudioState, bypass: Boolean): Boolean {
        if (bypass || !supportsFormat() || !s.active || !s.shapesAudio) {
            if (previous != null) reset()
            return false
        }
        if (previous !== s) {
            for (i in 0..9) filters[i].configure(rate, frequencies[i].toFloat(), 1.35f, s.eq[i])
            filters[10].configure(rate, s[Dial.FREQ], s[Dial.Q], s[Dial.PEAK])
            gain = 10.0.pow(s[Dial.GAIN] / 20.0).toFloat()
            previous = s
        }
        val scene = s.scene
        val width = 1f + scene.space + s[Dial.WIDTH] * .6f
        val bass = s[Dial.BASS] * .65f + if (scene == Scene.CINEMA) .22f else 0f
        val air = scene.tone + s[Dial.AIR] * .22f
        val response = if (scene == Scene.BINAURAL) SoundStudio.response.value?.takeIf { it.rate == rate } else null
        ears.select(response)
        val mime = moe.susil.sonora.data.NerdStats.current.value?.mimeType
        val detail = if (rate in 44100..48000 && (mime == "audio/opus" || mime == "audio/mpeg" ||
            mime == "audio/mp4a-latm" || mime == "audio/vorbis")) s[Dial.DETAIL] else 0f
        if (detail == 0f) { exciteL.clear(); exciteR.clear() }
        val cross = s[Dial.CROSS] * .35f + if (scene == Scene.REFERENCE) .12f else 0f
        val depth = max(s[Dial.DEPTH], if (scene == Scene.RESONANCE) .42f else 0f)
        val echo = (rate * (.019f + .064f * depth + .015f * s[Dial.HEIGHT])).toInt()
        val spread = (rate * .012f * s[Dial.SPACE]).toInt()
        val shadow = (rate * s[Dial.HEAD] / 34300f).toInt()
        val orbit = s[Dial.ORBIT] > .5f
        if (s[Dial.LOCK] < .5f || !orbit) {
            position = if (orbit) sin(phase).toFloat() * .85f else s[Dial.AZIMUTH]
            if (orbit) phase = (phase + PI * count / (rate * 8.0)) % (2 * PI)
        }
        // A single pose snapshot per PCM block. Do not move the saved source or orbit.
        val pose = if (scene == Scene.BINAURAL) HeadMotion.pose else null
        val targetPan = (position + (pose?.pan ?: 0f)).coerceIn(-1f, 1f)
        val binaural = scene == Scene.BINAURAL
        val fixed = (abs(position) * shadow).roundToInt()
        val targetHeight = pose?.elevation ?: 0f
        val ease = 1f - exp(-1f / (.035f * rate))
        val far = if (scene == Scene.BINAURAL) .38f else .16f
        val distance = 1f - .36f * s[Dial.DISTANCE]
        val elevation = s[Dial.ELEVATION]
        val lp = 1f - exp(-942f / rate)
        val subLp = 1f - exp(-377f / rate)
        val punch = s[Dial.PUNCH] * .38f
        val hiss = s[Dial.DEESS] * .55f
        val cut = 1f - s[Dial.VOICE]
        val warmth = s[Dial.WARMTH]
        val mono = s[Dial.MONO] > .5f
        val noise = s[Dial.NOISE] * .025f
        val tail = s[Dial.TAIL] * depth
        val subGain = s[Dial.SUB] * .55f
        var added = false
        var i = 0
        while (i + 1 < count) {
            val dryL = samples[i].takeIf { it.isFinite() } ?: 0f
            val dryR = samples[i + 1].takeIf { it.isFinite() } ?: 0f
            var l = dryL
            var r = dryR
            for (filter in filters) if (filter.on) {
                l = filter.tick(l, 0); r = filter.tick(r, 1)
            }
            lowL += lp * (l - lowL); lowR += lp * (r - lowR)
            sub += subLp * ((lowL + lowR) * .5f - sub)
            val dl = l - lastL; val dr = r - lastR
            lastL = l; lastR = r
            if (binaural) {
                earPan += (targetPan - earPan) * ease
                trackedHeight += (targetHeight - trackedHeight) * ease
            } else {
                earPan = targetPan
                trackedHeight = 0f
            }
            val high = air + (elevation + trackedHeight).coerceIn(-1f, 1f) * .16f
            val transient = high + punch - hiss * min(1f, (abs(dl) + abs(dr)) * 3f)
            l += lowL * bass + sub * subGain + dl * transient + cross * (lowR - lowL)
            r += lowR * bass + sub * subGain + dr * transient + cross * (lowL - lowR)
            if (detail > 0f) {
                val extraL = detail * exciteL.tick(dl)
                val extraR = detail * exciteR.tick(dr)
                if (abs(extraL) + abs(extraR) > .00001f) added = true
                l += extraL
                r += extraR
            }
            val mid = (l + r) * .5f * cut
            val side = (l - r) * .5f * width
            val a = left[(cursor - echo) and 16383]
            val b = right[(cursor - echo - spread) and 16383]
            l = mid + side; r = mid - side
            left[cursor] = (l + b * tail).coerceIn(-2f, 2f)
            right[cursor] = (r + a * tail).coerceIn(-2f, 2f)
            // Fractional delay avoids single-sample jumps when the listener turns.
            val amount = abs(earPan)
            if (!binaural) {
                if (fixed > 0) {
                    val index = (cursor - fixed) and 16383
                    if (earPan > 0) l = left[index] * (1f - amount * far)
                    else r = right[index] * (1f - amount * far)
                }
            } else if (amount > .0001f) {
                val lag = amount * shadow
                val whole = lag.toInt()
                val blend = lag - whole
                val first = (cursor - whole) and 16383
                val second = (first - 1) and 16383
                val history = if (earPan > 0f) left else right
                val near = if (whole > 0) history[first] else if (earPan > 0f) l else r
                val delayed = (near + (history[second] - near) * blend) * (1f - amount * far)
                if (earPan > 0f) l = delayed else r = delayed
            }
            if (response != null) {
                ears.tick(l,r)
                l = ears.left
                r = ears.right
            } else if (scene == Scene.BINAURAL) {
                l += .12f * (right[(cursor - shadow) and 16383] - l)
                r += .12f * (left[(cursor - shadow) and 16383] - r)
            }
            cursor = (cursor + 1) and 16383
            l = l * distance + b * depth * .3f
            r = r * distance + a * depth * .3f
            if (warmth > 0f) {
                l += warmth * (tanh(1.4f * l) - l)
                r += warmth * (tanh(1.4f * r) - r)
            }
            if (s.bed != Bed.OFF) {
                seed = seed * 1664525 + 1013904223
                val white = seed / 2147483648f
                wind += .014f * (white - wind)
                val sound = noise * when (s.bed) {
                    Bed.WIND -> wind * 3f
                    Bed.VINYL -> if (white > .9996f) white else white * .06f
                    else -> white * .45f + wind
                }
                l += sound; r += sound
            }
            if (mono) { l = (l + r) * .5f; r = l }
            wet = min(1f, wet + 100f / rate)
            samples[i] = dryL + (l * gain - dryL) * wet
            samples[i + 1] = dryR + (r * gain - dryR) * wet
            i += 2
        }
        enhancedFrames = if (added) rate / 2 else (enhancedFrames - count / 2).coerceAtLeast(0)
        treble = when {
            detail == 0f -> "Bypassed for this format"
            enhancedFrames > 0 -> "Adding subtle harmonics"
            else -> "Listening for weak highs"
        }
        return true
    }

    private class Bell {
        var on = false
        private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0; private var a2 = 0.0
        private val z1 = DoubleArray(2)
        private val z2 = DoubleArray(2)
        fun clear() { z1.fill(0.0); z2.fill(0.0) }
        fun configure(rate: Int, hz: Float, q: Float, db: Float) {
            on = db != 0f && hz < rate * .48f
            if (!on) { clear(); return }
            val omega = 2 * PI * hz / rate
            val alpha = sin(omega) / (2 * q)
            val a = 10.0.pow(db / 40.0)
            val scale = 1 + alpha / a
            b0 = (1 + alpha * a) / scale
            b1 = -2 * cos(omega) / scale
            b2 = (1 - alpha * a) / scale
            a2 = (1 - alpha / a) / scale
        }
        fun tick(x: Float, ch: Int): Float {
            val y = b0 * x + z1[ch]
            z1[ch] = b1 * (x - y) + z2[ch]
            z2[ch] = b2 * x - a2 * y
            return y.toFloat()
        }
    }
}
