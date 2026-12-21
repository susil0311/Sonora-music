package moe.susil.sonora.ringtone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Full-song timeline. The unselected part is a thin line; the selected clip
 * is thick. As the RangeSlider's track, it stays aligned with both handles
 * (including in RTL) without decoding audio or calculating waveform samples.
 */
@Composable
internal fun RingtoneTimeline(
    durationMs: Long,
    selection: RingtoneSelection,
    playheadMs: Long?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val inactive = colors.onSurfaceVariant.copy(alpha = if (enabled) 0.40f else 0.18f)
    val active = colors.primary.copy(alpha = if (enabled) 1f else 0.38f)

    Canvas(modifier.fillMaxWidth().height(20.dp)) {
        if (size.width <= 0f) return@Canvas
        val rtl = layoutDirection == LayoutDirection.Rtl
        fun x(ms: Long) = size.width * ringtoneTimelineFraction(ms, durationMs, rtl)
        val center = size.height / 2f
        val start = x(selection.startMs)
        val end = x(selection.endMs)
        drawLine(
            color = inactive,
            start = Offset(0f, center),
            end = Offset(size.width, center),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = active,
            start = Offset(start, center),
            end = Offset(end, center),
            strokeWidth = 7.dp.toPx(),
            cap = StrokeCap.Round,
        )
        playheadMs?.let {
            val position = x(it.coerceIn(selection.startMs, selection.endMs))
            drawLine(
                color = colors.onSurface,
                start = Offset(position, center - 7.dp.toPx()),
                end = Offset(position, center + 7.dp.toPx()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

/** Maps a time to a clamped fraction of the full track, mirrored for RTL. */
internal fun ringtoneTimelineFraction(ms: Long, durationMs: Long, rtl: Boolean): Float {
    val fraction = (ms.toDouble() / durationMs.coerceAtLeast(1L)).toFloat().coerceIn(0f, 1f)
    return if (rtl) 1f - fraction else fraction
}
