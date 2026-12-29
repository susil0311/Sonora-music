package moe.susil.sonora.ui.player

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val LocalPlayerAccent = androidx.compose.runtime.compositionLocalOf { IndustrialPlayerStyle.queueAccent }

// Choose a chromatic swatch, then lift all channels so black glyphs stay legible.
internal fun playerAccent(colors: List<Color>): Color {
    fun chroma(c: Color) = maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue)
    val seed = colors.maxByOrNull(::chroma)?.takeIf { chroma(it) >= 0.09f }
        ?: return IndustrialPlayerStyle.queueAccent
    return Color(0.68f + 0.32f * seed.red, 0.68f + 0.32f * seed.green, 0.68f + 0.32f * seed.blue)
}

/** The instrument-like surfaces of the optional Brutalist player. */
internal object IndustrialPlayerStyle {
    val panel = Color(0xFF171716)
    // A controlled amount of album colour can come through normal queue rows.
    // Dragged and selected rows and swipe reveals retain solid surfaces.
    val queuePanel = panel.copy(alpha = 0.88f)
    val amoledQueuePanel = Color(0xFF161616)
    val queueAccent = Color(0xFFC2DDB0)
    val key = Color(0xFF252624)
    val ink = Color(0xFFF4F2EC)
    val secondaryInk = Color(0xFFC7C3B9)
    val rim = Color(0xFFA09C93)
    val shadow = Color(0xFF090909)
    val signal = ink
    // Destructive actions keep a distinct warning colour without reintroducing orange.
    val destructiveInk = Color(0xFFFF9CA8)

    // Upcoming words inherit their row's opacity, so avoid multiplying two
    // overly faint alphas on top of the artwork.
    const val lyricInactiveAlphaFloor = 0.74f
    const val lyricUnsungAlpha = 0.90f
    const val lyricBrowsingAlpha = 0.92f
    const val lyricReturnMs = 280
    const val tamilLineHeightEm = 1.42f

    /** Opaque reveal keeps swipe action contrast independent of the album gradient. */
    fun swipeBackground(tint: Color): Color = tint.copy(alpha = 0.22f).compositeOver(panel)
}

/**
 * A quiet gradient over the backdrop only. The visible sleeve/video and all
 * player controls are drawn by siblings above it, so their colours are untouched.
 */
internal fun Modifier.industrialBackdropShade(blackFraction: () -> Float = { 0f }): Modifier = drawWithCache {
    val shade = Brush.verticalGradient(
        0f to Color.Black.copy(alpha = 0.36f),
        0.32f to Color.Black.copy(alpha = 0.60f),
        0.72f to Color.Black.copy(alpha = 0.66f),
        1f to Color.Black.copy(alpha = 0.81f),
    )
    onDrawWithContent {
        drawContent()
        drawRect(brush = shade)
        val black = blackFraction().coerceIn(0f, 1f)
        if (black > 0f) drawRect(Color.Black.copy(alpha = black))
    }
}

internal data class IndustrialTransportSizes(val play: Dp, val skip: Dp)

/** Preserve the large play key and minimum touch targets in both player orientations. */
internal fun industrialTransportSizes(width: Dp, compact: Boolean): IndustrialTransportSizes {
    val usable = ((if (width.value.isFinite()) width else 280.dp) - 12.dp).coerceAtLeast(0.dp)
    val play = minOf(
        if (compact) 66.dp else 78.dp,
        usable * 0.42f,
        usable - 96.dp,
    ).coerceAtLeast(48.dp)
    val skip = minOf(if (compact) 48.dp else 56.dp, (usable - play) / 2f).coerceAtLeast(48.dp)
    return IndustrialTransportSizes(play, skip)
}

/** A hard-edged sleeve mount, without changing artwork size or docking geometry. */
internal fun Modifier.industrialArtworkFrame(
    strength: () -> Float,
    radius: Dp = 10.dp,
): Modifier = drawWithContent {
    val alpha = strength().coerceIn(0f, 1f)
    if (alpha > 0f && size.width > 8.dp.toPx() && size.height > 8.dp.toPx()) {
        val offset = 4.dp.toPx()
        drawRoundRect(
            color = IndustrialPlayerStyle.shadow.copy(alpha = alpha),
            topLeft = Offset(offset, offset),
            size = size,
            cornerRadius = CornerRadius(radius.toPx()),
        )
        drawContent()
        val inset = 1.dp.toPx()
        drawRoundRect(
            color = IndustrialPlayerStyle.ink.copy(alpha = alpha),
            topLeft = Offset(inset, inset),
            size = Size(size.width - 2f * inset, size.height - 2f * inset),
            cornerRadius = CornerRadius((radius.toPx() - inset).coerceAtLeast(0f)),
            style = Stroke(width = 2.dp.toPx()),
        )
    } else {
        drawContent()
    }
}

internal val LocalSeekEnvelope = androidx.compose.runtime.compositionLocalOf<FloatArray?> { null }

/** Reject stale or partial measurements. Bin by time because samples may be irregular. */
internal fun seekEnvelope(
    state: moe.susil.sonora.data.settings.SmartAnalysis,
    mediaId: String,
    durationMs: Long,
): FloatArray? {
    val points = state.energy
    val seconds = durationMs / 1000.0
    if (state.mediaId != mediaId || seconds <= 0 || points.size < 8) return null
    if (points.first().time > seconds * .1 || points.last().time !in seconds * .9..seconds * 1.1) return null
    val bars = FloatArray(48)
    var previous = -1.0
    for (sample in points) {
        if (!sample.time.isFinite() || !sample.energy.isFinite() || sample.time < previous) return null
        val index = (sample.time / seconds * bars.size).toInt().coerceIn(bars.indices)
        bars[index] = maxOf(bars[index], sample.energy.toFloat())
        previous = sample.time
    }
    val peak = bars.maxOrNull()?.takeIf { it.isFinite() && it > 0f } ?: return null
    return FloatArray(bars.size) { i ->
        val left = bars[maxOf(0, i - 1)]
        val right = bars[minOf(i + 1, bars.lastIndex)]
        kotlin.math.sqrt((left * .2f + bars[i] * .6f + right * .2f) / peak)
    }
}
