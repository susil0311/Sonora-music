package com.mochyy.mochymusic.ui.player.flagship

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.interaction.PressInteraction
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.FlagshipTransportLayout
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.component.tapOrHold
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.player.HoldFastFactor
import com.mochyy.mochymusic.ui.player.HoldSlowFactor
import com.mochyy.mochymusic.ui.player.HoldSpeed
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.mochyy.mochymusic.ui.component.RemoteFocus

// the design's phone is this many of its units across; one unit of every shape is the screen's width over this
private const val DesignWidth = 1172f

// where each button's centre sits across the row, as in the design

private val ThreeCentres = floatArrayOf(0.215f, 0.5f, 0.785f)
private val TenCentres = floatArrayOf(0.1485f, 0.2981f, 0.5f, 0.7019f, 0.8507f)

// the ten second row's white circle and its outer icons, in design units
private const val TenCircle = 187f
private const val TenIconWidth = 100f
private const val TenIconHeight = 99f
private const val QueueIconSize = 96f
private const val RepeatIconWidth = 80f
private const val RepeatIconHeight = 65f

// a finished song's replay arrow beside the height of the play triangle
internal const val ReplayShare = 0.9f

// how far a ten second skip goes
private const val TenSecondsMs = 10_000L

private val ButtonTouch = 76.dp
private val TenSkipTouch = 58.dp

// the play buttons and both skips, as the new flagship lays them out; reads the player itself
@Composable
fun FlagshipTransportRow(
    layout: FlagshipTransportLayout,
    modifier: Modifier = Modifier,
    sonora: Boolean = false,
    queueOpen: Boolean = false,
    onQueue: () -> Unit = {},
    // tighter sizing for compact landscape columns so buttons never collide
    compact: Boolean = false,
    // set when back, play and next travel in from the mini player
    flight: TransportFlight? = null,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val transportState by playerConnection.uiState.transportState.collectAsState()
    val shapes = rememberTransportShapes(small = layout != FlagshipTransportLayout.THREE)

    val holdSpeed = remember(playerConnection) { HoldSpeed { playerConnection.player } }
    // a hold that outlives the row (the player closed under the finger) still lets go
    DisposableEffect(holdSpeed) { onDispose { holdSpeed.end() } }

    val onPlayPause: () -> Unit = {
        if (transportState.playbackState == Player.STATE_ENDED) {
            playerConnection.player.seekTo(0, 0)
            playerConnection.player.playWhenReady = true
        } else {
            playerConnection.togglePlayPause()
        }
    }
    val (motionSetting) = com.mochyy.mochymusic.utils.rememberPreference(
        com.mochyy.mochymusic.constants.SonoraMotionKey, defaultValue = true,
    )
    val motion = !sonora || (motionSetting && com.mochyy.mochymusic.ui.utils.AppMotion.enabled)
    val ended = transportState.playbackState == Player.STATE_ENDED

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // scale down cleanly on narrow landscape columns so adjacent buttons never overlap
        val unit = (maxWidth / DesignWidth).coerceIn(if (compact) 0.14.dp else 0.18.dp, 0.42.dp)
        val threeTouch = minOf(if (compact) 50.dp else ButtonTouch, maxWidth * 0.27f).coerceAtLeast(36.dp)
        val fiveSkipTouch = minOf(if (compact) 42.dp else TenSkipTouch, maxWidth * 0.145f).coerceAtLeast(32.dp)
        val fiveOuterTouch = minOf(if (compact) 40.dp else 56.dp, maxWidth * 0.145f).coerceAtLeast(32.dp)
        val circle = if (layout == FlagshipTransportLayout.THREE) 0.dp else (unit * TenCircle).coerceAtMost(maxWidth * 0.19f)
        if (flight != null && layout != FlagshipTransportLayout.THREE) FlightLanding(flight, shapes, unit, circle)
        when (layout) {
            FlagshipTransportLayout.THREE -> {
                // Keep the reference targets until the whole row runs out of space.
                val preferredPlay = if (compact) 76.dp else 92.dp
                val fit = (maxWidth / (preferredPlay + 106.dp)).coerceIn(0f, 1f)
                val playTouch = if (sonora) preferredPlay * fit else threeTouch
                val playUnit = if (sonora) minOf(playTouch * 0.82f, if (compact) 34.dp else 38.dp) /
                    maxOf(shapes.playSize.height, shapes.playSize.width, 1f) else unit
                val skipUnit = if (sonora) minOf(threeTouch * 0.8f, if (compact) 40.dp else 45.dp) /
                    shapes.pairWidth else unit
                val skipTouch = if (sonora) 53.dp * fit else threeTouch
                val playIcon = if (sonora) minOf(playTouch, if (compact) 58.dp else 74.dp) else null
                val skipIcon = if (sonora) minOf(skipTouch, if (compact) 40.dp else 53.dp) else null
                if (flight != null) FlightLanding(flight, shapes, playUnit, circle, skipUnit, playIcon, skipIcon)
                // Match SpaceAround, including the wider play target.
                val edge = if (sonora && maxWidth > 0.dp) (skipTouch / 2 + (maxWidth - playTouch - skipTouch * 2) / 6) / maxWidth else 0f
                SlotRow(if (sonora) floatArrayOf(edge, .5f, 1f - edge) else ThreeCentres) {
                    SkipButton(
                        shapes = shapes, unit = skipUnit, backwards = true, flight = flight,
                        enabled = transportState.canSkipPrevious,
                        onClick = playerConnection::seekToPrevious,
                        onHoldStart = { holdSpeed.start(HoldSlowFactor) },
                        onHoldEnd = holdSpeed::end,
                        holdLabel = "0.5×", holdPulseMs = 900L,
                        description = stringResource(R.string.flagship_previous),
                        touch = skipTouch, motion = motion, sonoraSize = skipIcon,
                    )
                    PlayButton(
                        shapes = shapes, unit = playUnit, playing = transportState.isPlaying, ended = ended,
                            motion = motion, sonoraSize = playIcon,
                        circle = false, onClick = onPlayPause, touch = playTouch, flight = flight,
                    )
                    SkipButton(
                        shapes = shapes, unit = skipUnit, backwards = false, flight = flight,
                        enabled = transportState.canSkipNext,
                        onClick = playerConnection::seekToNext,
                        onHoldStart = { holdSpeed.start(HoldFastFactor) },
                        onHoldEnd = holdSpeed::end,
                        holdLabel = "2×", holdPulseMs = 420L,
                        description = stringResource(R.string.flagship_next),
                        touch = skipTouch, motion = motion, sonoraSize = skipIcon,
                    )
                }
            }
            FlagshipTransportLayout.TEN_SECONDS, FlagshipTransportLayout.QUEUE_REPEAT -> {
                val skipUnit = unit
                val playPad = minOf(if (compact) 6.dp else 14.dp, maxWidth * 0.025f)
                SlotRow(TenCentres) {
                    if (layout == FlagshipTransportLayout.TEN_SECONDS) {
                        TenSecondsButton(
                            forward = false,
                            iconSize = DpSize(unit * TenIconWidth, unit * TenIconHeight),
                            onClick = {
                                playerConnection.seekTo((playerConnection.effectivePositionMs - TenSecondsMs).coerceAtLeast(0L))
                            },
                            description = stringResource(R.string.flagship_back_ten),
                            touch = fiveOuterTouch,
                        )
                    } else {
                        QueueButton(
                            active = queueOpen,
                            iconSize = DpSize(unit * QueueIconSize, unit * QueueIconSize),
                            onClick = onQueue,
                            description = stringResource(R.string.flagship_queue),
                            touch = fiveOuterTouch,
                        )
                    }
                    SkipButton(
                        shapes = shapes, unit = skipUnit, backwards = true, flight = flight,
                        enabled = transportState.canSkipPrevious,
                        onClick = playerConnection::seekToPrevious,
                        onHoldStart = { holdSpeed.start(HoldSlowFactor) },
                        onHoldEnd = holdSpeed::end,
                        holdLabel = "0.5×", holdPulseMs = 900L,
                        description = stringResource(R.string.flagship_previous),
                        touch = fiveSkipTouch,
                    )
                    PlayButton(
                        shapes = shapes, unit = unit,
                        playing = transportState.isPlaying, ended = ended,
                        circle = true, circleSize = circle, onClick = onPlayPause, touch = circle + playPad, flight = flight,
                    )
                    SkipButton(
                        shapes = shapes, unit = skipUnit, backwards = false, flight = flight,
                        enabled = transportState.canSkipNext,
                        onClick = playerConnection::seekToNext,
                        onHoldStart = { holdSpeed.start(HoldFastFactor) },
                        onHoldEnd = holdSpeed::end,
                        holdLabel = "2×", holdPulseMs = 420L,
                        description = stringResource(R.string.flagship_next),
                        touch = fiveSkipTouch,
                    )
                    if (layout == FlagshipTransportLayout.TEN_SECONDS) {
                        TenSecondsButton(
                            forward = true,
                            iconSize = DpSize(unit * TenIconWidth, unit * TenIconHeight),
                            onClick = {
                                val duration = playerConnection.effectiveDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                                playerConnection.seekTo((playerConnection.effectivePositionMs + TenSecondsMs).coerceAtMost(duration))
                            },
                            description = stringResource(R.string.flagship_forward_ten),
                            touch = fiveOuterTouch,
                        )
                    } else {
                        RepeatButton(
                            repeatMode = transportState.repeatMode,
                            iconSize = DpSize(unit * RepeatIconWidth, unit * RepeatIconHeight),
                            onClick = playerConnection::toggleRepeat,
                            description = stringResource(R.string.flagship_repeat),
                            touch = fiveOuterTouch,
                        )
                    }
                }
            }
        }
    }
}

// each child centred on its share of the width, all on one centre line
@Composable
private fun SlotRow(centres: FloatArray, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        val width = constraints.maxWidth
        layout(width, height) {
            placeables.forEachIndexed { i, p ->
                val x = (width * centres.getOrElse(i) { 0.5f } - p.width / 2f).roundToInt()
                p.place(x, (height - p.height) / 2)
            }
        }
    }
}

// Draw outside the 53 dp skip target without expanding its hit area.
@Composable
private fun Modifier.sonoraFeedback(source: MutableInteractionSource, active: Boolean): Modifier {
    if (!active) return this
    val amount = remember(source) { Animatable(0f) }
    LaunchedEffect(source) {
        source.interactions.filterIsInstance<PressInteraction>().collectLatest { event ->
            when (event) {
                is PressInteraction.Press -> amount.animateTo(1f, androidx.compose.animation.core.tween(100))
                is PressInteraction.Release -> {
                    // A quick tap can deliver down and up in a single frame.
                    if (amount.value < .7f) amount.animateTo(.7f, androidx.compose.animation.core.tween(55))
                    amount.animateTo(0f, androidx.compose.animation.core.tween(260))
                }
                is PressInteraction.Cancel -> amount.animateTo(0f, androidx.compose.animation.core.tween(100))
                else -> Unit
            }
        }
    }
    return drawBehind {
        val progress = amount.value
        if (progress > 0f) {
            drawCircle(
                color = Color.White.copy(alpha = .16f * progress),
                radius = 30.dp.toPx() * (.76f + .24f * progress),
            )
        }
    }
}

// Move the rear triangle forward while a new one grows into the gap.
// Keep the original vector intact at rest and mirror travel for Previous.
private fun Modifier.sonoraSkipCycle(backwards: Boolean, phase: () -> Float) = drawWithContent {
    val p = phase().coerceIn(0f, 1f)
    if (p <= 0f || p >= 1f) {
        drawContent()
        return@drawWithContent
    }
    val direction = if (backwards) -1f else 1f
    val step = size.width * .436f * direction
    fun triangle(front: Boolean, offset: Float, factor: Float) {
        val left = if (front == backwards) 0f else center.x
        val pivot = androidx.compose.ui.geometry.Offset(left + size.width * .25f, center.y)
        translate(left = offset) {
            scale(scale = factor, pivot = pivot) {
                clipRect(left = left, right = left + size.width * .5f) {
                    this@drawWithContent.drawContent()
                }
            }
        }
    }
    triangle(true, step * p * .35f, 1f - p)
    triangle(false, step * p, 1f)
    triangle(false, -step * (1f - p) * .35f, p)
}

// shrinks a little under the finger and springs back, read while drawing only
@Composable
private fun pressScale(source: MutableInteractionSource, sonora: Boolean = false): () -> Float {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (!pressed) 1f else if (sonora) .93f else .86f,
        animationSpec = when {
            !sonora -> spring(dampingRatio = 0.54f, stiffness = 720f)
            pressed -> androidx.compose.animation.core.tween(100)
            else -> spring(dampingRatio = .72f, stiffness = 520f)
        },
        label = "flagshipPress",
    )
    return { scale.value }
}

@Composable
private fun PlayButton(
    shapes: TransportShapes,
    unit: Dp,
    playing: Boolean,
    ended: Boolean,
    circle: Boolean,
    onClick: () -> Unit,
    circleSize: Dp = 0.dp,
    touch: Dp = ButtonTouch,
    sonoraSize: Dp? = null,
    motion: Boolean = true,
    flight: TransportFlight? = null,
) {
    val haptics = LocalMochyHaptics.current
    val source = remember { MutableInteractionSource() }
    val press = pressScale(source, sonoraSize != null)
    val glyph = rememberPlayGlyph(playing)
    val animateGlyph = motion
    val description = stringResource(if (playing) R.string.flagship_pause else R.string.flagship_play)
    val glyphColor = if (circle) Color.Black else Color.White
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .landingSpot(flight, FlightPart.PLAY)
            .size(touch)
            .sonoraFeedback(source, sonoraSize != null && motion)
            .graphicsLayer {
                val s = if (animateGlyph) press() else 1f
                scaleX = s
                scaleY = s
            }
            .clickable(interactionSource = source, indication = RemoteFocus) {
                haptics.play(if (playing && !ended) HapticCue.PAUSE else HapticCue.PLAY)
                onClick()
            }
            .semantics {
                contentDescription = description
                role = Role.Button
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(if (circle) circleSize else touch)
                .then(
                    if (circle) {
                        // the white circle squashes and bounces along with its glyph
                        Modifier
                            .graphicsLayer {
                                val s = glyph.squash.value
                                scaleX = 0.85f + 0.15f * s
                                scaleY = 0.85f + 0.15f * s
                            }
                            .clip(CircleShape)
                            .background(Color.White)
                    } else Modifier
                ),
        ) {
            if (sonoraSize != null && !ended) {
                val pauseFraction = animateFloatAsState(
                    targetValue = if (playing) 1f else 0f,
                    animationSpec = androidx.compose.animation.core.tween(if (motion) 210 else 0),
                    label = "sonoraPlayPause",
                )
                repeat(2) { index ->
                    val pause = index == 1
                    Image(
                        painter = painterResource(if (pause) R.drawable.sonora_pause else R.drawable.sonora_play),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(Color.White),
                        modifier = Modifier.size(sonoraSize).graphicsLayer {
                            val fraction = if (motion) pauseFraction.value else if (playing) 1f else 0f
                            val visibility = if (pause) fraction else 1f - fraction
                            alpha = visibility
                            val squash = if (motion) glyph.squash.value else 1f
                            scaleX = (.62f + .38f * visibility) * squash
                            scaleY = (.84f + .16f * visibility) * squash
                        },
                    )
                }
            } else if (ended) {
                Image(
                    painter = painterResource(R.drawable.replay),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(glyphColor),
                    modifier = Modifier.size(shapes.playSize.height.let { unit * it * ReplayShare }),
                )
            } else {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind { drawPlayGlyph(shapes, glyph, unit.toPx(), glyphColor) },
                )
            }
        }
    }
}

@Composable
private fun SkipButton(
    shapes: TransportShapes,
    unit: Dp,
    backwards: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
    holdLabel: String,
    holdPulseMs: Long,
    description: String,
    // narrower in the ten second row, where a wide one would reach into the ring beside it
    touch: Dp = ButtonTouch,
    sonoraSize: Dp? = null,
    motion: Boolean = true,
    flight: TransportFlight? = null,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalMochyHaptics.current
    val cycle = remember(flight) { (if (backwards) flight?.previousCycle else flight?.nextCycle) ?: SkipCycleState() }
    val source = remember { MutableInteractionSource() }
    val press = pressScale(source, sonoraSize != null)
    var holding by remember { mutableStateOf(false) }
    // the triangles keep running while it's held, so the button itself shows it's going faster or slower
    LaunchedEffect(holding, motion) {
        while (holding && motion) {
            launch { cycle.step() }
            kotlinx.coroutines.delay(holdPulseMs)
        }
    }
    val badgeState = animateFloatAsState(
        targetValue = if (holding) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 520f),
        label = "flagshipHoldBadge",
    )
    val showBadge by remember { androidx.compose.runtime.derivedStateOf { badgeState.value > 0.01f } }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .landingSpot(flight, if (backwards) FlightPart.PREVIOUS else FlightPart.NEXT)
            .size(touch)
            .sonoraFeedback(source, sonoraSize != null && motion && enabled)
            .graphicsLayer {
                val s = if (motion) press() else 1f
                scaleX = s
                scaleY = s
                alpha = if (enabled) 1f else SkipDisabledAlpha
            }
            .tapOrHold(
                enabled = enabled,
                onTap = {
                    haptics.play(HapticCue.SKIP)
                    if (motion) scope.launch { cycle.step() }
                    onClick()
                },
                onHoldStart = {
                    holding = true
                    onHoldStart()
                },
                onHoldEnd = {
                    holding = false
                    onHoldEnd()
                },
                interactionSource = source,
            )
            .semantics {
                contentDescription = description
                role = Role.Button
            },
    ) {
        if (sonoraSize != null) {
            Image(
                painter = painterResource(if (backwards) R.drawable.sonora_previous else R.drawable.sonora_next),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color.White),
                modifier = Modifier.size(sonoraSize)
                    .graphicsLayer { scaleY = .85f }
                    .then(if (motion) Modifier.sonoraSkipCycle(backwards) { cycle.phase() } else Modifier),
            )
        } else Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind { drawSkipGlyph(shapes, cycle.phase(), unit.toPx(), Color.White, backwards) },
        )
        if (showBadge) {
            Text(
                text = holdLabel,
                color = Color.Black,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        val b = badgeState.value
                        alpha = b.coerceIn(0f, 1f)
                        val s = 0.6f + 0.4f * b
                        scaleX = s
                        scaleY = s
                        translationY = -(4.dp.toPx() + 12.dp.toPx() * b)
                    }
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.92f))
                    .padding(horizontal = 9.dp, vertical = 2.dp),
            )
        }
    }
}

// the design's round arrow with 10 in it; a tap gives it a quick turn its way and lets it bounce back
@Composable
private fun TenSecondsButton(
    forward: Boolean,
    iconSize: DpSize,
    onClick: () -> Unit,
    description: String,
    touch: Dp = 56.dp,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalMochyHaptics.current
    val spin = remember { Animatable(0f) }
    val source = remember { MutableInteractionSource() }
    val press = pressScale(source)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(touch)
            .graphicsLayer {
                val s = press()
                scaleX = s
                scaleY = s
            }
            .clickable(interactionSource = source, indication = RemoteFocus) {
                haptics.play(HapticCue.SKIP)
                onClick()
                scope.launch {
                    spin.animateTo(1f, tween(durationMillis = 120, easing = FastOutSlowInEasing))
                    spin.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 260f))
                }
            }
            .semantics {
                contentDescription = description
                role = Role.Button
            },
    ) {
        TenSecondsIcon(iconSize, spin = { spin.value * (if (forward) 32f else -32f) })
    }
}

// the design uses one picture for both ways, so it isn't mirrored (that would flip the 10 too)
@Composable
private fun TenSecondsIcon(size: DpSize, spin: () -> Float = { 0f }) {
    Image(
        painter = painterResource(R.drawable.flagship_ten_seconds),
        contentDescription = null,
        modifier = Modifier
            .size(size)
            .graphicsLayer { rotationZ = spin() },
    )
}

@Composable
private fun QueueButton(
    active: Boolean,
    iconSize: DpSize,
    onClick: () -> Unit,
    description: String,
    touch: Dp = 56.dp,
) {
    val haptics = LocalMochyHaptics.current
    val source = remember { MutableInteractionSource() }
    val press = pressScale(source)
    val lit by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "flagshipQueueLit",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(touch)
            .graphicsLayer {
                val s = press()
                scaleX = s
                scaleY = s
            }
            .clickable(interactionSource = source, indication = RemoteFocus) {
                haptics.play(HapticCue.TAP)
                onClick()
            }
            .semantics {
                contentDescription = description
                role = Role.Button
            },
    ) {
        QueueIcon(iconSize)
        ActiveDot(lit = { lit }, offsetY = iconSize.height / 2 + 5.dp)
    }
}

@Composable
private fun RepeatButton(
    repeatMode: Int,
    iconSize: DpSize,
    onClick: () -> Unit,
    description: String,
    touch: Dp = 56.dp,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalMochyHaptics.current
    val spin = remember { Animatable(0f) }
    val source = remember { MutableInteractionSource() }
    val press = pressScale(source)
    val active = repeatMode != Player.REPEAT_MODE_OFF
    val lit by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "flagshipRepeatLit",
    )
    val oneState = animateFloatAsState(
        targetValue = if (repeatMode == Player.REPEAT_MODE_ONE) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 520f),
        label = "flagshipRepeatOne",
    )
    val showOne by remember { androidx.compose.runtime.derivedStateOf { oneState.value > 0.01f } }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(touch)
            .graphicsLayer {
                val s = press()
                scaleX = s
                scaleY = s
            }
            .clickable(interactionSource = source, indication = RemoteFocus) {
                haptics.play(if (repeatMode == Player.REPEAT_MODE_ONE) HapticCue.TOGGLE_OFF else HapticCue.TOGGLE_ON)
                onClick()
                scope.launch {
                    spin.animateTo(1f, tween(durationMillis = 120, easing = FastOutSlowInEasing))
                    spin.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 260f))
                }
            }
            .semantics {
                contentDescription = description
                role = Role.Button
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            RepeatIcon(iconSize, spin = { spin.value * 28f })
            if (showOne) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 4.dp, y = 4.dp)
                        .size(13.dp)
                        .graphicsLayer {
                            val s = oneState.value.coerceIn(0f, 1.2f)
                            alpha = s.coerceIn(0f, 1f)
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(Color.White),
                ) {
                    Text(
                        text = "1",
                        color = Color.Black,
                        fontSize = 8.sp,
                        lineHeight = 8.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        ActiveDot(lit = { lit }, offsetY = iconSize.height / 2 + 6.dp)
    }
}

@Composable
private fun ActiveDot(lit: () -> Float, offsetY: Dp) {
    Box(
        modifier = Modifier
            .offset(y = offsetY)
            .size(4.dp)
            .graphicsLayer {
                val a = lit()
                alpha = a
                scaleX = a
                scaleY = a
            }
            .background(Color.White, CircleShape),
    )
}

@Composable
private fun QueueIcon(size: DpSize) {
    Image(
        painter = painterResource(R.drawable.flagship_queue),
        contentDescription = null,
        modifier = Modifier.size(size),
    )
}

@Composable
private fun RepeatIcon(size: DpSize, spin: () -> Float = { 0f }) {
    Image(
        painter = painterResource(R.drawable.repeat),
        contentDescription = null,
        colorFilter = ColorFilter.tint(Color.White),
        modifier = Modifier
            .size(size)
            .graphicsLayer { rotationZ = spin() },
    )
}

// a layout drawn small and still, for the editor's controls sheet
@Composable
fun TransportLayoutPreview(layout: FlagshipTransportLayout, modifier: Modifier = Modifier) {
    val five = layout != FlagshipTransportLayout.THREE
    val shapes = rememberTransportShapes(small = five)
    val still = remember { PlayGlyphState(playing = false) }
    val unit = 0.2.dp
    Row(
        horizontalArrangement = Arrangement.spacedBy(if (five) 12.dp else 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        when (layout) {
            FlagshipTransportLayout.TEN_SECONDS -> TenSecondsIcon(DpSize(unit * TenIconWidth, unit * TenIconHeight))
            FlagshipTransportLayout.QUEUE_REPEAT -> QueueIcon(DpSize(unit * QueueIconSize, unit * QueueIconSize))
            FlagshipTransportLayout.THREE -> {}
        }
        StillSkip(shapes, unit, backwards = true)
        if (five) {
            Box(
                modifier = Modifier
                    .size(unit * TenCircle)
                    .clip(CircleShape)
                    .background(Color.White)
                    .drawBehind { drawPlayGlyph(shapes, still, unit.toPx(), Color.Black) },
            )
        } else {
            Spacer(
                modifier = Modifier
                    .size(unit * shapes.playSize.height)
                    .drawBehind { drawPlayGlyph(shapes, still, unit.toPx(), Color.White) },
            )
        }
        StillSkip(shapes, unit, backwards = false)
        when (layout) {
            FlagshipTransportLayout.TEN_SECONDS -> TenSecondsIcon(DpSize(unit * TenIconWidth, unit * TenIconHeight))
            FlagshipTransportLayout.QUEUE_REPEAT -> RepeatIcon(DpSize(unit * RepeatIconWidth, unit * RepeatIconHeight))
            FlagshipTransportLayout.THREE -> {}
        }
    }
}

// the row at the live player's own size and spacing, still and playing, for setup's tutorial where there's no song to read
@Composable
internal fun TransportStill(layout: FlagshipTransportLayout, modifier: Modifier = Modifier) {
    val five = layout != FlagshipTransportLayout.THREE
    val shapes = rememberTransportShapes(small = five)
    val playing = remember { PlayGlyphState(playing = true) }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val unit = (maxWidth / DesignWidth).coerceIn(0.18.dp, 0.42.dp)
        if (!five) {
            SlotRow(ThreeCentres) {
                StillSkip(shapes, unit, backwards = true)
                Spacer(
                    modifier = Modifier
                        .size(ButtonTouch)
                        .drawBehind { drawPlayGlyph(shapes, playing, unit.toPx(), Color.White) },
                )
                StillSkip(shapes, unit, backwards = false)
            }
            return@BoxWithConstraints
        }
        val circle = (unit * TenCircle).coerceAtMost(maxWidth * 0.19f)
        SlotRow(TenCentres) {
            if (layout == FlagshipTransportLayout.TEN_SECONDS) {
                TenSecondsIcon(DpSize(unit * TenIconWidth, unit * TenIconHeight))
            } else {
                QueueIcon(DpSize(unit * QueueIconSize, unit * QueueIconSize))
            }
            StillSkip(shapes, unit, backwards = true)
            Box(
                modifier = Modifier
                    .size(circle)
                    .clip(CircleShape)
                    .background(Color.White)
                    .drawBehind { drawPlayGlyph(shapes, playing, unit.toPx(), Color.Black) },
            )
            StillSkip(shapes, unit, backwards = false)
            if (layout == FlagshipTransportLayout.TEN_SECONDS) {
                TenSecondsIcon(DpSize(unit * TenIconWidth, unit * TenIconHeight))
            } else {
                RepeatIcon(DpSize(unit * RepeatIconWidth, unit * RepeatIconHeight))
            }
        }
    }
}

@Composable
private fun StillSkip(shapes: TransportShapes, unit: Dp, backwards: Boolean) {
    Spacer(
        modifier = Modifier
            .size(width = unit * shapes.pairWidth + 2.dp, height = unit * shapes.skipSize.height + 2.dp)
            .drawBehind { drawSkipGlyph(shapes, 1f, unit.toPx(), Color.White, backwards) },
    )
}
