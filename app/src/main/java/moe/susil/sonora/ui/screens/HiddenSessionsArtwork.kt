package moe.susil.sonora.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.data.settings.AppSettings
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.susil.sonora.R
import moe.susil.sonora.data.model.CARD_ART_PX
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.artworkAt
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.ui.onboarding.OnboardingType

@Composable
internal fun AlbumSleeve(
    song: Song,
    labelTint: Color,
    spinning: Boolean,
    motionActive: Boolean,
    progress: () -> Float?,
    revealProgress: () -> Float,
    closeProgress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val colors = sessionsColors
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val sleeve = minOf(218.dp, maxWidth / 1.47f, maxHeight)
        val reveal = sleeve * 0.43f
        val shape = RoundedCornerShape(9.dp)
        Box(
            Modifier.size(sleeve + reveal, sleeve).graphicsLayer {
                val fade = ((closeProgress() - 0.58f) / 0.42f).coerceIn(0f, 1f)
                alpha = 1f - fade
                scaleX = 1f - 0.06f * fade
                scaleY = scaleX
            },
        ) {
            VinylRecord(
                song.videoId, labelTint, spinning, motionActive,
                Modifier.size(sleeve * 0.97f).align(Alignment.CenterStart).graphicsLayer {
                    val insertion = (closeProgress() / 0.67f).coerceIn(0f, 1f)
                    translationX = (reveal.toPx() + sleeve.toPx() * 0.03f) * revealProgress() * (1f - insertion)
                }.shadow(7.dp, CircleShape, clip = false).drawWithCache {
                    // The sleeve covers the left side. Map the full duration to the exposed rim.
                    val rim = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
                    onDrawWithContent {
                        drawContent()
                        progress()?.let { fraction ->
                            drawArc(colors.panel.copy(alpha = 0.42f), -78f, 156f, false, style = rim)
                            drawArc(Color(0xFFFFB7B0), -78f, 156f * fraction, false, style = rim)
                        }
                    }
                },
            )
            Box(
                Modifier.size(sleeve).align(Alignment.CenterStart)
                    .shadow(10.dp, shape, clip = false, spotColor = Color(0xFF481526))
                    .clip(shape)
                    .background(colors.panel),
                contentAlignment = Alignment.Center,
            ) {
                Icon(SfIcons.MusicNote, null, Modifier.size(minOf(32.dp, sleeve * 0.24f)), tint = colors.mutedRose)
                song.artworkAt(CARD_ART_PX)?.let { artwork ->
                    AsyncImage(
                        model = artwork,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun VinylRecord(id: String, tint: Color, spinning: Boolean, motionActive: Boolean, modifier: Modifier) {
    var angle by rememberSaveable(id) { mutableFloatStateOf(0f) }
    val labelTint = rememberUpdatedState(tint)
    var speed by remember(id) { mutableFloatStateOf(0f) }
    val reduced = rememberMixtapeReduceMotion()
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    LaunchedEffect(id, spinning, reduced, motionActive, lightweightMotion) {
        if (reduced || lightweightMotion || !motionActive) {
            speed = 0f
            return@LaunchedEffect
        }
        if (!spinning && speed == 0f) return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (isActive && (spinning || speed > 0f)) {
            withFrameNanos { frame ->
                val seconds = (frame - previous).coerceIn(0L, 50_000_000L) / 1_000_000_000f
                speed = (speed + seconds * (if (spinning) 2.5f else -3f)).coerceIn(0f, 1f)
                // Slow enough for the sleeve to stay readable; visibly turns
                // without the record becoming a distracting fast spinner.
                angle = (angle + seconds * 48f * speed) % 360f
                previous = frame
            }
        }
    }
    Box(
        modifier.clip(CircleShape).graphicsLayer { rotationZ = angle }.drawWithCache {
            val radius = size.minDimension / 2f
            val reflection = Brush.sweepGradient(
                0f to Color.Transparent,
                0.22f to Color.Transparent,
                0.31f to Color(0x406D5965),
                0.38f to Color.Transparent,
                0.71f to Color.Transparent,
                0.81f to Color(0x387B6976),
                0.87f to Color.Transparent,
                1f to Color.Transparent,
                center = Offset(size.width / 2f, size.height / 2f),
            )
            val groove = Stroke(0.65.dp.toPx())
            val labelRule = Stroke(0.8.dp.toPx())
            onDrawBehind {
                drawCircle(Color(0xFF1C181B), radius)
                repeat(15) { ring ->
                    drawCircle(Color(0xFF44313A), radius * (0.40f + 0.039f * ring), style = groove)
                }
                drawCircle(reflection, radius)
                drawCircle(labelTint.value, radius * 0.33f)
                drawCircle(Color(0xFFF8F3E9).copy(alpha = 0.44f), radius * 0.26f, style = labelRule)
                drawArc(
                    Color(0xFFF8F3E9).copy(alpha = 0.72f), 186f, 80f, false,
                    topLeft = center - Offset(radius * 0.19f, radius * 0.19f),
                    size = Size(radius * 0.38f, radius * 0.38f),
                    style = labelRule,
                )
                drawCircle(Color(0xFF151014), radius * 0.035f)
            }
        },
    )
}

@Composable
internal fun HiddenSessionsConfirmation(reduceMotion: Boolean, onDismiss: () -> Unit) {
    val dismiss by rememberUpdatedState(onDismiss)
    val accessibility = LocalAccessibilityManager.current
    val haptics = rememberHaptics()
    val colors = sessionsColors
    val heart = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val fill = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val copy = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val signature = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var feedbackPlayed by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(reduceMotion) {
        if (!feedbackPlayed) {
            feedbackPlayed = true
            haptics.play(Haptic.ToggleOn)
        }
        if (reduceMotion) {
            heart.snapTo(1f)
            fill.snapTo(1f)
            copy.snapTo(1f)
            signature.snapTo(1f)
        } else {
            val outline = launch { heart.animateTo(1f, tween(350, easing = FastOutSlowInEasing)) }
            launch {
                delay(145)
                copy.animateTo(1f, tween(210))
            }
            launch {
                delay(280)
                signature.animateTo(1f, tween(200))
            }
            outline.join()
            fill.animateTo(1f, tween(160))
        }
        val hold = 2_500L
        delay(accessibility?.calculateRecommendedTimeoutMillis(
            hold, containsIcons = true, containsText = true, containsControls = true,
        ) ?: hold)
        dismiss()
    }

    Box(
        Modifier.fillMaxWidth().sessionsAtmosphere(colors.paper) { colors.wash }
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 24.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SonoraMascot(Modifier.size(64.dp).graphicsLayer {
                alpha = heart.value
                translationY = (1f - heart.value) * 22.dp.toPx()
            })
            Box(Modifier.size(86.dp, 64.dp).drawWithCache {
                val w = size.width
                val h = size.height
                val stroke = Stroke(1.2.dp.toPx())
                onDrawBehind {
                    val rim = colors.mutedRose.copy(alpha = 0.65f)
                    val left = Offset(0f, h * 0.25f)
                    val right = Offset(w, h * 0.25f)
                    val point = Offset(w / 2f, h * (0.04f + 0.61f * heart.value))
                    val flap = Path().apply {
                        moveTo(left.x, left.y)
                        lineTo(point.x, point.y)
                        lineTo(right.x, right.y)
                        close()
                    }
                    drawRect(colors.panel, left, Size(w, h * 0.72f))
                    drawRect(rim, left, Size(w, h * 0.72f), style = stroke)
                    drawPath(flap, colors.paper)
                    drawPath(flap, rim, style = stroke)
                }
            }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(26.dp).graphicsLayer {
                    translationY = 8.dp.toPx()
                    alpha = fill.value
                    scaleX = 1.25f - 0.25f * fill.value
                    scaleY = scaleX
                }.drawWithCache {
                    val w = size.width
                    val h = size.height
                    val path = Path().apply {
                        moveTo(w * 0.50f, h * 0.85f)
                        cubicTo(w * 0.42f, h * 0.77f, w * 0.10f, h * 0.59f, w * 0.10f, h * 0.36f)
                        cubicTo(w * 0.10f, h * 0.15f, w * 0.34f, h * 0.12f, w * 0.50f, h * 0.31f)
                        cubicTo(w * 0.66f, h * 0.12f, w * 0.90f, h * 0.15f, w * 0.90f, h * 0.36f)
                        cubicTo(w * 0.90f, h * 0.59f, w * 0.58f, h * 0.77f, w * 0.50f, h * 0.85f)
                        close()
                    }
                    val measure = PathMeasure().apply { setPath(path, false) }
                    val partial = Path()
                    val stroke = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    onDrawBehind {
                        partial.reset()
                        measure.getSegment(0f, measure.length * heart.value, partial, true)
                        drawCircle(colors.rose)
                        drawPath(path, colors.paper)
                        drawPath(partial, colors.paper, style = stroke)
                    }
                })
            }
            Column(
                Modifier.graphicsLayer { alpha = copy.value },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    sessionText(R.string.sessions_confirmation_heading),
                    style = sessionsDisplay(28, 34, true), color = colors.ink,
                    textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() },
                )
                Text(
                    sessionText(R.string.sessions_confirmation_message),
                    style = OnboardingType.ui(14, lineHeight = 21), color = colors.secondary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    sessionText(R.string.sessions_confirmation_closing),
                    style = OnboardingType.ui(13, FontWeight.Medium), color = colors.mutedRose,
                    textAlign = TextAlign.Center,
                )
            }
            SessionsSignature(
                sessionText(R.string.sessions_confirmation_signature), 25,
                Modifier.graphicsLayer {
                    alpha = signature.value
                    translationY = (1f - signature.value) * 8.dp.toPx()
                    rotationZ = (signature.value - 1f) * 3f
                },
            )
        }
        IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd)) {
            Icon(Icons.Rounded.Close, sessionText(R.string.sessions_dismiss_confirmation), tint = colors.mutedRose)
        }
    }
}
