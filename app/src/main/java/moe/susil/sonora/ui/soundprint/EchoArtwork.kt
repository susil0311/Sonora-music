package moe.susil.sonora.ui.soundprint

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Normalized contours used by both the onboarding canvas and exported artwork. */
internal const val ECHO_RINGS = 12
internal const val ECHO_SEGMENTS = 120

internal data class EchoPoint(val x: Float, val y: Float)

internal fun echoPoint(samples: List<Float>, ring: Int, segment: Int): EchoPoint {
    val phase = segment * 2.0 * PI / ECHO_SEGMENTS
    val spread = ring.toFloat() / (ECHO_RINGS - 1)
    fun sample(index: Int) = samples.getOrElse(index) { .5f }.coerceIn(0f, 1f)
    val radius = (.19 + spread * .59 +
        (.04 + sample(3) * .09) * sin(phase * 3 + sample(8) * 2 * PI + spread * .85) +
        (.025 + sample(16) * .055) * cos(phase * 5 + sample(24) * 2 * PI - spread * .65) +
        .035 * sample(36) * sin(phase * 2 + sample(42) * 2 * PI)).coerceIn(.05, .96)
    return EchoPoint((cos(phase) * radius).toFloat(), (sin(phase) * radius).toFloat())
}

/** A deterministic signature colour; the name-only seed is shared with onboarding. */
internal data class EchoPalette(val light: Int, val accent: Int, val deep: Int)

private val echoPalettes = listOf(
        EchoPalette(0xFFF8CDD8.toInt(), 0xFFF08097.toInt(), 0xFF9F4F76.toInt()),
        EchoPalette(0xFFFFDAB7.toInt(), 0xFFEAA36E.toInt(), 0xFFAA6953.toInt()),
        EchoPalette(0xFFE0D3FF.toInt(), 0xFFB29AEF.toInt(), 0xFF785FA9.toInt()),
        EchoPalette(0xFFCAE8FF.toInt(), 0xFF80B9EF.toInt(), 0xFF4A729F.toInt()),
        EchoPalette(0xFFC7F5E2.toInt(), 0xFF83C9B3.toInt(), 0xFF468F86.toInt()),
        EchoPalette(0xFFFFE6BA.toInt(), 0xFFE2BB74.toInt(), 0xFF987C47.toInt()),
)

internal fun echoPalette(samples: List<Float>): EchoPalette {
    val tone = ((samples.getOrElse(12) { .5f } + samples.getOrElse(31) { .5f }) * 5).toInt().coerceIn(0, echoPalettes.lastIndex)
    return echoPalettes[tone]
}
