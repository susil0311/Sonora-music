package com.mochyy.mochymusic.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.res.painterResource
import com.mochyy.mochymusic.ui.utils.AppMotion
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.unit.constrainWidth
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.ui.player.sonora.LyricClock
import kotlinx.coroutines.flow.collect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.mochyy.mochymusic.lyrics.LyricsEntry
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.isSpecified
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.SizeTransform
import com.mochyy.mochymusic.ui.player.styles.rememberStyleLyrics

@Composable
internal fun SonoraPreview(
    lyricsOpen: Boolean,
    clock: () -> Long,
    open: () -> Unit,
    changeSource: () -> Unit,
) {
    val connection = LocalPlayerConnection.current ?: return
    val lyrics = rememberStyleLyrics(readings = true)
    val metadata by connection.mediaMetadata.collectAsState()
    val lines = lyrics.lines
    val entity by connection.currentLyrics.collectAsState(initial = null)
    val loaded = metadata != null && entity?.id == metadata?.id
    val (motion) = com.mochyy.mochymusic.utils.rememberPreference(
        com.mochyy.mochymusic.constants.SonoraMotionKey, defaultValue = true,
    )
    val animate = motion && com.mochyy.mochymusic.ui.utils.AppMotion.enabled
    val timeline = remember(lines) { SonoraTimeline(lines) }
    val current by remember(lines, clock, lyricsOpen) {
        derivedStateOf(structuralEqualityPolicy()) {
            if (lyricsOpen) return@derivedStateOf -1
            val now = clock()
            val index = timeline.current(now)
            if (index in lines.indices && timeline.finished(index, now)) timeline.anchor(now, index) else index
        }
    }
    val provider = entity?.provider?.takeIf {
        loaded && it.isNotBlank() && it != "Unknown" &&
            it != com.mochyy.mochymusic.lyrics.LyricsHelper.NoConnectionProvider &&
            it != com.mochyy.mochymusic.lyrics.LyricsHelper.NotReadyProvider
    }
    val label = when {
        lyricsOpen -> provider ?: stringResource(R.string.settings_lyrics_sources)
        !loaded || lyrics.mediaId != metadata?.id -> stringResource(R.string.widget_np_lyrics_loading)
        else -> lines.getOrNull(current)?.text?.takeIf { it.isNotBlank() } ?: stringResource(R.string.lyrics)
    }
    // Keep the same measured line while fetching, switching songs or viewing the queue.
    Row(
        Modifier.fillMaxWidth().offset(y = 6.dp).height(with(androidx.compose.ui.platform.LocalDensity.current) {
            (androidx.compose.material3.MaterialTheme.typography.titleMedium.lineHeight.takeIf { it.isSpecified }?.toDp() ?: 24.dp) + 8.dp
        })
            .clickable(onClick = if (lyricsOpen) changeSource else open)
            .padding(horizontal = SonoraGutter, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val entry = lines.getOrNull(current)?.takeIf {
            !lyricsOpen && loaded && lyrics.mediaId == metadata?.id && it.text.isNotBlank()
        }
        val end = if (entry == null) 0L else lines.getOrNull(current + 1)?.time
            ?: metadata?.duration?.toLong()?.times(1000L) ?: 0L
        key(metadata?.id, lyricsOpen) {
            AnimatedContent(
                targetState = StripLine(current, entry, label, end),
                transitionSpec = {
                    if (!animate) {
                        androidx.compose.animation.fadeIn(tween(100)).togetherWith(fadeOut(tween(100)))
                    } else slideInVertically(tween(340, easing = FastOutSlowInEasing)) { (it * .35f).toInt() }
                        .togetherWith(fadeOut(tween(340, easing = FastOutSlowInEasing)) +
                            slideOutVertically(tween(340, easing = FastOutSlowInEasing)) { -(it * .35f).toInt() })
                        .using(SizeTransform(clip = false) { _, _ -> tween(340, easing = FastOutSlowInEasing) })
                },
                modifier = Modifier.weight(1f, fill = false),
                label = "sonoraLyric",
            ) { line ->
                StripText(line, clock, animate)
            }
        }
        Text("  ›", fontSize = 20.sp, lineHeight = 24.sp, color = Color.White.copy(alpha = 0.65f))
    }
}

@Composable
internal fun SonoraOrigin(modifier: Modifier, open: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val queue by connection.queueSnapshot.collectAsState()
    val title = queue.title?.takeIf { it.isNotBlank() } ?: return
    Text(
        text = androidx.compose.ui.res.stringResource(com.mochyy.mochymusic.R.string.s3_playing_from, title),
        color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
        fontSize = 11.sp, fontWeight = FontWeight.Medium,
        style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(
            color = Color.Black, blurRadius = 8f,
        )),
        modifier = modifier.widthIn(max = 280.dp).clickable(onClick = open).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
internal fun SonoraStreamStats(open: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val metadata by connection.mediaMetadata.collectAsState()
    val id = metadata?.id ?: return
    key(id) {
        val facts by remember(connection, id) { connection.streamFacts(id) }.collectAsState(initial = null)
        val format by connection.currentFormat.collectAsState()
        val stream = facts
        if (stream != null) {
            val label = stream.describe(format?.takeIf { it.id == id && !stream.fromModule })
            if (label != null) {
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = androidx.compose.ui.text.TextStyle(
                        shadow = androidx.compose.ui.graphics.Shadow(color = Color.Black, blurRadius = 8f),
                    ),
                    modifier = Modifier.clickable(onClick = open).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

private data class StripLine(val index: Int, val entry: LyricsEntry?, val text: String, val end: Long)

@Composable
private fun StripText(line: StripLine, clock: () -> Long, animate: Boolean) {
    val entry = line.entry
    val start = entry?.time ?: 0L
    val end = line.end.takeIf { it > start } ?: (start + 4000L)
    val words = entry?.syllables ?: entry?.words.orEmpty()
    val sungEnd = words.lastOrNull()?.let { (it.endTime * 1000).toLong() }
        ?.takeIf { it > start }?.coerceAtMost(end) ?: end
    val fade = ((end - start) * .28f).coerceIn(160f, 700f)
    val rtl = remember(line.text) { java.text.Bidi(line.text, java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseLevel == 1 }
    val timed = remember(line) { com.mochyy.mochymusic.ui.player.sonora.timedLine(line.text, words, entry?.syllables != null) }
    val strip = Modifier.graphicsLayer {
        alpha = if (entry == null) .88f else .88f * ((end - clock()) / fade).coerceIn(0f, 1f)
    }.lyricStripScroll(rtl, rasterizeText = timed == null) {
        if (entry == null || !animate) 0f else stripScrollAmount(clock(), start, sungEnd)
    }
    val style = androidx.compose.material3.MaterialTheme.typography.titleMedium.copy(
        fontSize = 15.5.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium,
    )
    if (timed != null) {
        com.mochyy.mochymusic.ui.player.sonora.SweptLyricLine(
            line = timed, clock = clock, style = style, dimAlpha = 0.55f,
            modifier = strip, maxLines = 1, rise = false, feather = animate,
            glowAlpha = if (!animate || !com.mochyy.mochymusic.ui.utils.AppMotion.elementBlur || timed.growingWords.isEmpty()) 0f else 0.62f,
        )
    } else {
        Text(line.text, modifier = strip, style = style, color = Color.White,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
    }
}

@Composable
internal fun SonoraQuality(open: () -> Unit, active: Boolean) {
    val connection = LocalPlayerConnection.current ?: return
    val metadata by connection.mediaMetadata.collectAsState()
    val id = metadata?.id ?: return
    key(id) {
        val facts by remember(connection, id) { connection.streamFacts(id) }.collectAsState(initial = null)
        val upgrade by connection.qualityUpgrade.collectAsState()
        val stream = facts
        val codec = stream?.codec?.uppercase()
        val lossless = codec == "FLAC" || codec == "ALAC" || codec == "PCM" || codec == "DSD"
        val upgrading = !lossless && upgrade?.mediaId == id
        val atmos = codec == "DOLBY ATMOS" || codec == "AC-4"
        val label = when {
            upgrading -> R.string.sonora_quality_upgrading
            lossless && (stream?.sampleRate ?: 0) > 48_000 -> R.string.sonora_quality_hires
            lossless -> R.string.sonora_quality_lossless
            atmos -> R.string.sonora_quality_atmos
            !codec.isNullOrBlank() && (stream?.encodedBitrate ?: 0) >= 256_000 ->
                R.string.sonora_quality_high
            else -> return@key
        }
        val (motion) = com.mochyy.mochymusic.utils.rememberPreference(
            com.mochyy.mochymusic.constants.SonoraMotionKey, defaultValue = true,
        )
        val sweep = if (active && motion && AppMotion.enabled && AppMotion.elementBlur &&
            (upgrading || lossless || atmos)
        ) {
            rememberInfiniteTransition(label = "quality").animateFloat(
                0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing)), label = "highlight",
            )
        } else null
        val tint = Color.White.copy(alpha = if (lossless || atmos) .82f else .72f)
        Row(
            Modifier.fillMaxWidth(.48f).clickable(onClick = open).graphicsLayer {
                if (upgrading && sweep != null) alpha = .55f + .9f * kotlin.math.abs(sweep.value - .5f)
            },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val icon = when (label) {
                R.string.sonora_quality_high -> R.drawable.sonora_headphones
                R.string.sonora_quality_atmos -> R.drawable.ic_dolby_atmos
                else -> R.drawable.ic_lossless
            }
            androidx.compose.material3.Icon(painterResource(icon), contentDescription = null, tint = tint)
            Spacer(Modifier.width(4.dp))
            val shimmer = if (sweep == null || upgrading) Modifier else Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val x = size.width * (1.6f * sweep.value - .3f)
                    val radius = size.width * .3f
                    if (radius > 0f) drawRect(
                        Brush.horizontalGradient(listOf(tint, Color.White, tint), x - radius, x + radius),
                        blendMode = BlendMode.SrcIn,
                    )
                }
            Text(
                stringResource(label), modifier = shimmer,
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium, fontSize = 11.5.sp,
                color = if (sweep != null && !upgrading) Color.White else tint,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// Keep the timeline independent of composition. A new position sample must
// not cancel an in-flight frame or restart the line transition.
@Composable
internal fun rememberPlayerLyricClock(connection: PlayerConnection, enabled: Boolean): () -> Long {
    // Avoid subscribing to playback and offset changes when no lyric surface is visible.
    if (!enabled) return remember(connection) { { 0L } }
    val metadata by connection.mediaMetadata.collectAsState()
    val track = metadata?.id
    val visible by connection.isUiVisible.collectAsState()
    val running = visible && track != null
    val playing by connection.isEffectivelyPlaying.collectAsState()
    val offset by connection.lyricsOffsetMs.collectAsState()
    // A stopped composition can miss a complete false -> true visibility cycle.
    // Rebind the clock on focus return even if the track and play state are unchanged.
    val view = androidx.compose.ui.platform.LocalView.current
    var foreground by remember(view) { mutableIntStateOf(0) }
    DisposableEffect(view) {
        val observer = view.viewTreeObserver
        val listener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if (focused) foreground++
        }
        observer.addOnWindowFocusChangeListener(listener)
        onDispose {
            if (observer.isAlive) observer.removeOnWindowFocusChangeListener(listener)
        }
    }
    val position = remember(connection, track, foreground) {
        mutableLongStateOf(if (running) connection.effectivePositionMs else 0L)
    }
    LaunchedEffect(connection, track, running, playing, position) {
        if (!running) return@LaunchedEffect
        position.longValue = connection.effectivePositionMs
        if (!playing) {
            connection.progressState.collect { position.longValue = connection.effectivePositionMs }
            return@LaunchedEffect
        }
        val engine = LyricClock(connection.effectivePositionMs)
        var previous = Long.MIN_VALUE
        var generation = 0L
        while (true) {
            withFrameNanos { vsync ->
                val system = System.nanoTime()
                val now = if (kotlin.math.abs(system - vsync) < 250_000_000L) vsync else system
                val reported = connection.effectivePositionMs
                if (previous != Long.MIN_VALUE && kotlin.math.abs(reported - previous) > 500L) generation++
                previous = reported
                position.longValue = engine.frame(now / 1_000_000.0, reported, Double.NaN, generation)
            }
        }
    }
    val offsetState = rememberUpdatedState(offset)
    return remember(position) { { position.longValue + offsetState.value.toLong() } }
}

private val GLOW_ROOM = 10.dp
private const val STRIP_SCROLL_START = 0.12f
private const val STRIP_SCROLL_END = 0.82f
private val STRIP_EDGE_FADE = 22.dp

/** Zenith's eased travel, with a hold at each end of the scroll window. */
private fun stripScrollAmount(positionMs: Long, startMs: Long, endMs: Long): Float {
    if (endMs <= startMs) return 0f
    val progress = (positionMs - startMs).toFloat() / (endMs - startMs)
    val t = ((progress - STRIP_SCROLL_START) / (STRIP_SCROLL_END - STRIP_SCROLL_START)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Measures the actual text before clipping it to the row's available width. */
@Composable
private fun Modifier.lyricStripScroll(
    rtl: Boolean,
    rasterizeText: Boolean,
    amount: () -> Float,
): Modifier {
    val overflow = remember { mutableFloatStateOf(0f) }
    return this
        .drawWithCache {
            val outset = GLOW_ROOM.toPx()
            val bounds = Rect(0f, -outset, size.width, size.height + outset)
            val paint = Paint()
            val fadeWidth = minOf(STRIP_EDGE_FADE.toPx(), size.width / 3f)
            onDrawWithContent {
                val range = overflow.floatValue
                if (range <= 0f) {
                    drawContent()
                } else if (fadeWidth > 0f) {
                    val consumed = range * amount()
                    val startFade = (consumed / fadeWidth).coerceIn(0f, 1f)
                    val endFade = ((range - consumed) / fadeWidth).coerceIn(0f, 1f)
                    val leftFade = if (rtl) endFade else startFade
                    val rightFade = if (rtl) startFade else endFade
                    val edge = fadeWidth / size.width
                    // Clip horizontally without trimming the strip's existing vertical glow.
                    clipRect(top = bounds.top, bottom = bounds.bottom) {
                        drawContext.canvas.withSaveLayer(bounds, paint) {
                            this@onDrawWithContent.drawContent()
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0f to Color.White.copy(alpha = 1f - leftFade),
                                    edge to Color.White,
                                    (1f - edge) to Color.White,
                                    1f to Color.White.copy(alpha = 1f - rightFade),
                                ),
                                topLeft = bounds.topLeft,
                                size = bounds.size,
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    }
                }
            }
        }
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
            val width = constraints.constrainWidth(placeable.width)
            val range = (placeable.width - width).coerceAtLeast(0).toFloat()
            overflow.floatValue = range
            layout(width, placeable.height) {
                if (range <= 0f || width == 0) {
                    placeable.place(0, 0)
                } else {
                    placeable.placeWithLayer(0, 0) {
                        // Move one rasterized plain-text line instead of re-snapping
                        // individual glyphs as its fractional position changes.
                        if (rasterizeText) compositingStrategy = CompositingStrategy.Offscreen
                        val consumed = range * amount()
                        translationX = if (rtl) consumed - range else -consumed
                    }
                }
            }
        }
}
