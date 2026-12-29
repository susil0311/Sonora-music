package moe.susil.sonora.playback.audio

import org.json.JSONObject
import kotlin.math.abs

internal class Response(val rate: Int, val ll: FloatArray, val lr: FloatArray,
                        val rl: FloatArray, val rr: FloatArray) {
    companion object {
        fun parse(raw: String): Response {
            require(raw.length <= 32768)
            val json = JSONObject(raw)
            val rate = json.getDouble("sampleRate")
            require(rate == 44100.0 || rate == 48000.0)
            val n = json.getJSONArray("ll").length()
            require(n in 1..128)
            fun taps(key: String): FloatArray {
                val a = json.getJSONArray(key)
                require(a.length() == n)
                return FloatArray(n) { a.getDouble(it).toFloat().also { v -> require(abs(v) <= 2f) } }
            }
            val h = Response(rate.toInt(), taps("ll"), taps("lr"), taps("rl"), taps("rr"))
            fun checkEar(a: FloatArray, b: FloatArray) {
                val total = a.indices.sumOf { (abs(a[it])+abs(b[it])).toDouble() }
                require(total in .001..4.0)
            }
            checkEar(h.ll,h.rl)
            checkEar(h.lr,h.rr)
            return h
        }
    }
}

internal class EarFilter {
    private val x = FloatArray(128)
    private val y = FloatArray(128)
    private var index = 0
    private var current: Response? = null
    var left = 0f
    var right = 0f

    fun select(h: Response?) {
        if (h === current) return
        x.fill(0f)
        y.fill(0f)
        current = h
    }

    fun tick(l: Float, r: Float) {
        val h = current ?: return
        x[index] = l
        y[index] = r
        var a = 0f
        var b = 0f
        for (i in h.ll.indices) {
            val j = (index-i) and 127
            a += x[j]*h.ll[i] + y[j]*h.rl[i]
            b += x[j]*h.lr[i] + y[j]*h.rr[i]
        }
        index = (index+1) and 127
        left = a
        right = b
    }
}

// Estimate upper-band energy with a second difference. Gate the
// differentiated rectifier so bright material and silence get no extra air.
internal class Exciter {
    private var delta = 0f
    private var envelope = 0f
    private var upper = 0f
    private var rectified = 0f
    fun clear() {
        delta = 0f
        envelope = 0f
        upper = 0f
        rectified = 0f
    }
    fun tick(d: Float): Float {
        envelope += .001f * (abs(d)-envelope)
        upper += .001f * (abs(d-delta)-upper)
        delta = d
        val v = abs(d)
        val harmonic = v-rectified
        rectified = v
        if (envelope < .002f) return 0f
        return harmonic * ((1.15f-upper/envelope)*2f).coerceIn(0f,1f) * .12f
    }
}
