package moe.susil.sonora.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import moe.susil.sonora.playback.PlaybackPosition
import moe.susil.sonora.ui.theme.MidnightTokens

internal fun miniPlayerProgressFraction(positionMs: Long, durationMs: Long): Float? =
    if (durationMs <= 0L) null
    else (positionMs.toDouble() / durationMs.toDouble()).coerceIn(0.0, 1.0).toFloat()

/** Read the stable playhead in draw, not in composition or layout. */
@Composable
internal fun MiniPlayerProgressRail(
    position: PlaybackPosition,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val played = MidnightTokens.brandAccent(colors.surface)
    val track = colors.onSurface.copy(alpha = 0.14f)
    Canvas(modifier.fillMaxWidth().height(MidnightTokens.miniPlayerProgressHeight)) {
        val fraction = miniPlayerProgressFraction(position.positionMs, durationMs) ?: return@Canvas
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        val progressWidth = size.width * fraction
        if (progressWidth > 0f) {
            val start = if (layoutDirection == LayoutDirection.Rtl) size.width - progressWidth else 0f
            drawRoundRect(
                color = played,
                topLeft = Offset(start, 0f),
                size = Size(progressWidth, size.height),
                cornerRadius = radius,
            )
        }
    }
}
