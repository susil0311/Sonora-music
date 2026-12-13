package moe.susil.sonora.ui.onboarding

import androidx.compose.runtime.mutableFloatStateOf
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.isActive
import moe.susil.sonora.sharedui.resources.Res
import moe.susil.sonora.sharedui.resources.ic_sonora_logo
import org.jetbrains.compose.resources.painterResource

private const val AuroraCycleMillis = 32_000

private class AuroraLight(
    val brush: Brush,
    val driftX: Float,
    val driftY: Float,
    val shift: Float,
    val alpha: Float,
    val swing: Float,
)

/**
 * Slow, seamless aurora. Everything that moves is read in the draw phase only, so the static ticket
 * content above never recomposes because of it. Gradient brushes are built once per size and
 * translated per frame, so no allocation happens while it runs. The cycle only uses whole
 * harmonics of the phase, so the 1 -> 0 reset is invisible.
 */
@Composable
internal fun OnboardingAuroraBackground(
    running: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running, reduceMotion) {
        if (!running || reduceMotion) return@LaunchedEffect
        // Slow lighting only needs 24 updates per second, even on 120 Hz displays.
        val start = android.os.SystemClock.uptimeMillis()
        val initial = phase.floatValue
        while (isActive) {
            delay(42L)
            val elapsed = android.os.SystemClock.uptimeMillis() - start
            phase.floatValue = (initial + (elapsed % AuroraCycleMillis) / AuroraCycleMillis.toFloat()) % 1f
        }
    }
    Box(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val reach = size.maxDimension.coerceAtLeast(1f)
            val base = Brush.verticalGradient(
                listOf(OnboardingColors.NearBlackPurple, OnboardingColors.BlackCherry, OnboardingColors.NearBlackPurple),
            )
            fun light(color: Color, x: Float, y: Float, radius: Float, drift: Float, shift: Float, alpha: Float): AuroraLight {
                val stops = arrayOf(
                    0f to color,
                    0.28f to color.copy(alpha = 0.66f),
                    0.58f to color.copy(alpha = 0.26f),
                    0.84f to color.copy(alpha = 0.06f),
                    1f to color.copy(alpha = 0f),
                )
                return AuroraLight(
                    Brush.radialGradient(*stops, center = Offset(w * x, h * y), radius = reach * radius),
                    driftX = reach * drift, driftY = reach * drift * 0.8f, shift = shift, alpha = alpha, swing = 0.06f,
                )
            }
            // Four corner regions plus a plum/black-cherry core; each drifts on its own phase.
            val lights = arrayOf(
                light(OnboardingColors.MidnightBlue, 0.14f, 0.86f, 0.70f, 0.08f, 0.55f, 0.95f),
                light(OnboardingColors.DeepViolet, 0.88f, 0.14f, 0.72f, 0.09f, 0.30f, 1.00f),
                light(OnboardingColors.DarkPlum, 0.50f, 0.50f, 0.60f, 0.07f, 0.10f, 0.85f),
                light(OnboardingColors.Raspberry, 0.10f, 0.12f, 0.66f, 0.10f, 0.00f, 0.88f),
                light(OnboardingColors.WarmCopper, 0.92f, 0.90f, 0.56f, 0.07f, 0.78f, 0.55f),
            )
            val margin = reach * 0.2f
            onDrawBehind {
                val turn = phase.floatValue * 2f * PI.toFloat()
                drawRect(base)
                for (light in lights) {
                    val angle = turn + light.shift * 2f * PI.toFloat()
                    withTransform({ translate(sin(angle) * light.driftX, cos(angle) * light.driftY) }) {
                        drawRect(
                            light.brush,
                            topLeft = Offset(-margin, -margin),
                            size = Size(w + margin * 2f, h + margin * 2f),
                            alpha = (light.alpha + light.swing * cos(angle * 2f)).coerceIn(0f, 1f),
                        )
                    }
                }
            }
        },
        content = { content() },
    )
}

/** Per-track variation of the record so TRACK 02 reads as Side B, not a copy. */
internal class VinylStyle(
    val grooves: FloatArray,
    /** Groove indices drawn as broken arcs. */
    val interrupted: Set<Int>,
    val alphaScale: Float,
    val centerX: Float,
    val centerY: Float,
    val tilt: Float,
    val showLogo: Boolean,
) {
    companion object {
        val SideA = VinylStyle(
            grooves = floatArrayOf(0.95f, 0.90f, 0.84f, 0.80f, 0.73f, 0.69f, 0.62f, 0.58f, 0.50f, 0.44f, 0.38f),
            interrupted = setOf(2, 6, 9), alphaScale = 1f, centerX = 0.38f, centerY = 0f, tilt = 0f, showLogo = true,
        )
        val SideB = VinylStyle(
            grooves = floatArrayOf(0.94f, 0.86f, 0.78f, 0.70f, 0.61f, 0.52f, 0.43f),
            interrupted = setOf(1, 4), alphaScale = 0.62f, centerX = 0.30f, centerY = 0.12f, tilt = 55f, showLogo = false,
        )
    }
}

private fun vinylCenter(size: Size, diameter: Float, style: VinylStyle, density: Density): Offset {
    val radius = diameter / 2f
    return Offset(
        size.width - radius + diameter * style.centerX,
        radius - with(density) { 8.dp.toPx() } + diameter * style.centerY,
    )
}

/**
 * A partly visible record printed on the sleeve. It is painted behind the content without taking
 * layout space, so it never makes the ticket taller; the ticket's own clip trims the overflow.
 */
@Composable
internal fun VinylRecordArtwork(
    diameter: Dp,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    style: VinylStyle = VinylStyle.SideA,
    turn: () -> Float = { 0f },
) {
    val logo = painterResource(Res.drawable.ic_sonora_logo)
    Box(
        modifier
            .graphicsLayer {
                val p = progress()
                val center = vinylCenter(size, diameter.toPx(), style, this)
                transformOrigin = TransformOrigin(
                    (center.x / size.width.coerceAtLeast(1f)), (center.y / size.height.coerceAtLeast(1f)),
                )
                rotationZ = -25f * (1f - p) + turn()
                alpha = p
            }
            .drawWithCache {
                val d = diameter.toPx()
                val r = d / 2f
                val c = vinylCenter(size, d, style, this)
                val glint = OnboardingColors.SoftCherry.copy(alpha = 0.16f * style.alphaScale)
                val sheen = Brush.sweepGradient(
                    listOf(Color.Transparent, glint, Color.Transparent, Color.Transparent, glint, Color.Transparent),
                    center = c,
                )
                val labelRadius = r * 0.29f
                val hairline = 0.8.dp.toPx()
                val logoSize = labelRadius * 1.05f
                val grooveBox = style.grooves.map { fraction ->
                    Rect(c - Offset(r * fraction, r * fraction), Size(r * fraction * 2f, r * fraction * 2f))
                }
                onDrawBehind {
                    val ink = OnboardingColors.Cherry
                    val k = style.alphaScale
                    drawCircle(sheen, r, c)
                    drawCircle(ink, r, c, alpha = 0.24f * k, style = Stroke(1.3.dp.toPx()))
                    style.grooves.forEachIndexed { index, fraction ->
                        // Groove weight varies a little, as on a pressed record.
                        val width = hairline * (if (index % 3 == 0) 1.5f else if (index % 3 == 1) 1.0f else 0.75f)
                        val alpha = (if (index % 3 == 0) 0.25f else 0.19f) * k
                        if (index in style.interrupted) {
                            val box = grooveBox[index]
                            val start = style.tilt + index * 47f
                            drawArc(ink, start, 118f, false, box.topLeft, box.size, alpha, Stroke(width, cap = StrokeCap.Round))
                            drawArc(ink, start + 150f, 140f, false, box.topLeft, box.size, alpha, Stroke(width, cap = StrokeCap.Round))
                            drawArc(ink, start + 308f, 40f, false, box.topLeft, box.size, alpha, Stroke(width, cap = StrokeCap.Round))
                        } else {
                            drawCircle(ink, r * fraction, c, alpha = alpha, style = Stroke(width))
                        }
                    }
                    drawCircle(ink, labelRadius, c, alpha = 0.32f * k.coerceAtLeast(0.8f))
                    drawCircle(OnboardingColors.Paper, labelRadius * 0.84f, c, alpha = 0.4f, style = Stroke(hairline))
                    if (style.showLogo) {
                        translate(c.x - logoSize / 2f, c.y - logoSize / 2f) {
                            with(logo) { draw(Size(logoSize, logoSize), alpha = 0.92f) }
                        }
                    } else {
                        // Tiny checkmark: personalisation complete. Off-centre, so rotation still reads.
                        val u = labelRadius * 0.34f
                        val tick = Path().apply {
                            moveTo(c.x - u, c.y + u * 0.05f)
                            lineTo(c.x - u * 0.3f, c.y + u * 0.75f)
                            lineTo(c.x + u, c.y - u * 0.7f)
                        }
                        drawPath(
                            tick, OnboardingColors.Paper, alpha = 0.9f,
                            style = Stroke(hairline * 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                    drawCircle(OnboardingColors.Paper, r * 0.035f, c)
                }
            },
    )
}

// Irregular, song-like amplitude: quiet gaps, uneven peaks, a loud mid-section, a ragged tail.
private val WaveformBars = intArrayOf(
    3, 6, 4, 9, 13, 5, 3, 2, 4, 10, 16, 20, 11, 5, 2, 3,
    7, 4, 12, 8, 17, 14, 6, 3, 2, 5, 9, 15, 7, 4, 8, 3, 2, 4,
)

/** Static track amplitude. Deliberately not animated: it is an ornament, not a player. */
@Composable
internal fun DecorativeAudioWaveform(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(20.dp)) {
        val pitch = size.width / WaveformBars.size
        val stroke = (pitch * 0.34f).coerceAtMost(2.5.dp.toPx())
        WaveformBars.forEachIndexed { index, bar ->
            val x = (index + 0.5f) * pitch
            val half = bar.dp.toPx() / 2f
            drawLine(
                OnboardingColors.Cherry, Offset(x, center.y - half), Offset(x, center.y + half),
                strokeWidth = stroke, cap = StrokeCap.Round, alpha = 0.25f,
            )
        }
    }
}

/** One deterministic grain tile per density, shared by every surface instead of one per measure. */
private object GrainTile {
    private var density = 0f
    private var path: Path? = null

    @Synchronized
    fun get(density: Float): Path {
        path?.let { if (this.density == density) return it }
        val tile = Path()
        repeat(420) { index ->
            val x = ((index * 863 + 27) % 997) / 997f * 440f * density
            val y = ((index * 571 + 91) % 991) / 991f * 560f * density
            val radius = (0.35f + (index % 4) * 0.12f) * density
            tile.addOval(Rect(Offset(x, y), radius))
        }
        this.density = density
        path = tile
        return tile
    }
}

/** Clean ~2% grain, only noticeable up close. Must sit after the surface's own clip. */
internal fun Modifier.paperGrain() = drawWithCache {
    val tile = GrainTile.get(density)
    onDrawBehind { drawPath(tile, OnboardingColors.Ink, alpha = 0.02f) }
}
