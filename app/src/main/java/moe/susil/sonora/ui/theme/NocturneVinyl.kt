package moe.susil.sonora.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke

/** Shared record texture. The highlight and groove strokes survive recomposition. */
@Composable
internal fun NocturneVinyl(modifier: Modifier) {
    Box(modifier.drawWithCache {
        val radius = size.minDimension * .49f
        val shadow = Color(0xFF141312)
        val gleam = Brush.sweepGradient(
            listOf(shadow, Color(0xFF554B40), Nocturne.champagne, shadow, shadow,
                Color(0xFF514D51), Color(0xFFB29976), shadow, shadow),
        )
        val groove = Stroke((radius / 96f).coerceAtLeast(.5f))
        onDrawBehind {
            drawCircle(gleam, radius)
            repeat(34) { i ->
                drawCircle(Nocturne.ink.copy(alpha = .54f), radius * (.32f + i * .02f), style = groove)
            }
            drawCircle(Nocturne.ink, radius * .31f)
            drawCircle(Nocturne.champagne, radius * .28f)
            drawCircle(Nocturne.ink, radius * .045f)
        }
    })
}
