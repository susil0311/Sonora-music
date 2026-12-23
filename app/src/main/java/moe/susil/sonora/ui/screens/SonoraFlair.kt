package moe.susil.sonora.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import moe.susil.sonora.ui.theme.AccentRed

/**
 * Four little level bars. Sonora's one recurring flourish: it sits under the
 * About hero, ends the page like the last bar of a track, and idles on the
 * mixtape. Static when [animate] is false (reduce motion).
 */
@Composable
internal fun MiniEqualizer(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    animate: Boolean = true,
    bars: Int = 4,
) {
    val levels: List<State<Float>> = if (animate) {
        val transition = rememberInfiniteTransition(label = "miniEq")
        List(bars) { i ->
            transition.animateFloat(
                initialValue = 0.2f + 0.05f * i,
                targetValue = 1f - 0.08f * i,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 480 + i * 140, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "miniEqBar$i",
            )
        }
    } else {
        val still = remember(bars) { List(bars) { i -> mutableFloatStateOf(0.35f + 0.18f * ((i * 3) % 4)) } }
        still
    }
    Canvas(modifier.size(width = (bars * 5 - 2).dp, height = 14.dp)) {
        val gap = 2.dp.toPx()
        val barW = (size.width - gap * (bars - 1)) / bars
        levels.forEachIndexed { i, level ->
            val barH = size.height * level.value.coerceIn(0.1f, 1f)
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barW + gap), size.height - barH),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f),
            )
        }
    }
}

/** Soft bloom behind a hero element. Tinted to theme accent, never loud, works on light and dark. */
internal fun Modifier.sonoraGlow(
    alpha: Float = 0.14f,
    color: Color = Color(0xFFDAC8B4),
): Modifier = drawBehind {
    val radius = size.minDimension * 0.9f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), Color.Transparent),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

/** Thin rule beside a block of text, like a margin note in liner notes. */
@Composable
internal fun LinerNote(
    modifier: Modifier = Modifier,
    ruleColor: Color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit,
) {
    Row(modifier = modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(CircleShape)
                .drawBehind { drawRect(ruleColor) },
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}
