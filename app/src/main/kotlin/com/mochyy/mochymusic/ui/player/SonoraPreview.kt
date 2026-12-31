package com.mochyy.mochymusic.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextLayoutResult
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
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.SizeTransform
import androidx.compose.ui.graphics.Brush
import com.mochyy.mochymusic.ui.player.styles.rememberStyleLyrics

@Composable
internal fun SonoraPreview(
    lyricsOpen: Boolean,
    open: () -> Unit,
    changeSource: () -> Unit,
) {
    val connection = LocalPlayerConnection.current ?: return
    val lyrics = rememberStyleLyrics(readings = true)
    val metadata by connection.mediaMetadata.collectAsState()
    val lines = lyrics.lines
    val entity by connection.currentLyrics.collectAsState(initial = null)
    val loaded = metadata != null && entity?.id == metadata?.id
    val progress = connection.progressState.collectAsState()
    val offset = connection.lyricsOffsetMs.collectAsState()
    val current by remember(lines, connection) {
        derivedStateOf {
            sonoraSungIndex(lines, progress.value.position + offset.value)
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
        Modifier.fillMaxWidth().offset(y = 6.dp).heightIn(min = 32.dp)
            .clickable(onClick = if (lyricsOpen) changeSource else open)
            .padding(horizontal = SonoraGutter, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val entry = lines.getOrNull(current)?.takeIf {
            !lyricsOpen && loaded && lyrics.mediaId == metadata?.id && it.text.isNotBlank()
        }
        val end = lines.getOrNull(current + 1)?.time
            ?: metadata?.duration?.toLong()?.times(1000L) ?: 0L
        key(metadata?.id, lyricsOpen) {
            AnimatedContent(
                targetState = StripLine(current, entry, label, end),
                transitionSpec = {
                    slideInVertically(tween(340, easing = FastOutSlowInEasing)) { (it * .35f).toInt() }
                        .togetherWith(fadeOut(tween(340, easing = FastOutSlowInEasing)) +
                            slideOutVertically(tween(340, easing = FastOutSlowInEasing)) { -(it * .35f).toInt() })
                        .using(SizeTransform(clip = false) { _, _ -> tween(340, easing = FastOutSlowInEasing) })
                },
                modifier = Modifier.weight(1f, fill = false),
                label = "sonoraLyric",
            ) { line ->
                StripText(line) { progress.value.position + offset.value }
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
        fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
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
private fun StripText(line: StripLine, clock: () -> Long) {
    val entry = line.entry
    val start = entry?.time ?: 0L
    val end = line.end.takeIf { it > start } ?: (start + 4000L)
    val words = entry?.words.orEmpty()
    val sungEnd = words.lastOrNull()?.let { (it.endTime * 1000).toLong() }
        ?.takeIf { it > start }?.coerceAtMost(end) ?: end
    val fade = ((end - start) * .28f).coerceIn(160f, 700f)
    val rtl = remember(line.text) { java.text.Bidi(line.text, java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseLevel == 1 }
    val ranges = remember(line) {
        var cursor = 0
        words.mapNotNull { word ->
            val token = word.text.trim()
            val from = line.text.indexOf(token, cursor)
            if (from < 0 || token.isEmpty()) null else {
                cursor = from + token.length
                Triple(word, from, cursor)
            }
        }
    }
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        line.text, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
        fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
        color = Color.White, onTextLayout = { layout = it },
        modifier = Modifier.clipToBounds().graphicsLayer {
            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
            alpha = if (entry == null || line.end <= start) .88f
                else .88f * ((end - clock()) / fade).coerceIn(0f, 1f)
        }.layout { measurable, constraints ->
            val child = measurable.measure(constraints.copy(maxWidth = Constraints.Infinity))
            val width = minOf(child.width, constraints.maxWidth)
            layout(width, child.height) {
                val t = if (entry == null || child.width == width) 0f else
                    (((clock() - start).toFloat() / (sungEnd - start) - .12f) / .70f).coerceIn(0f, 1f)
                val amount = t * t * (3f - 2f * t)
                child.place(((width - child.width) * if (rtl) 1f - amount else amount).toInt(), 0)
            }
        }.drawWithContent {
            val measured = layout
            if (measured == null || ranges.isEmpty()) {
                drawContent()
            } else {
                val seconds = clock() / 1000.0
                val active = ranges.firstOrNull { it.first.endTime > seconds }
                if (active == null) {
                    drawContent()
                } else {
                    val (word, from, to) = active
                    val t = ((seconds - word.startTime) / (word.endTime - word.startTime).coerceAtLeast(.001))
                        .coerceIn(0.0, 1.0).toFloat()
                    val a = measured.getHorizontalPosition(from, true)
                    val b = measured.getHorizontalPosition(to, true)
                    val edge = (a + (b - a) * t).coerceIn(0f, size.width)
                    drawContent()
                    // Grow the leading feather from zero so the first word starts dim.
                    val feather = minOf(30.dp.toPx(), if (rtl) size.width - edge else edge)
                    val dim = Color.Black.copy(alpha = .45f)
                    val mask = if (feather < .5f) {
                        androidx.compose.ui.graphics.SolidColor(dim)
                    } else {
                        Brush.horizontalGradient(
                            colors = if (rtl) listOf(dim, Color.Transparent) else listOf(Color.Transparent, dim),
                            startX = if (rtl) edge - feather else edge,
                            endX = if (rtl) edge else edge + feather,
                        )
                    }
                    drawRect(brush = mask,
                        topLeft = androidx.compose.ui.geometry.Offset(if (rtl) 0f else edge, 0f),
                        size = androidx.compose.ui.geometry.Size(if (rtl) edge else size.width - edge, size.height),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
                }
            }
        },
    )
}

@Composable
internal fun SonoraQuality(open: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val metadata by connection.mediaMetadata.collectAsState()
    val id = metadata?.id ?: return
    key(id) {
        val facts by remember(connection, id) { connection.streamFacts(id) }.collectAsState(initial = null)
        val codec = facts?.codec
        if (codec == "FLAC" || codec == "ALAC") {
            Row(Modifier.clickable(onClick = open), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.Canvas(Modifier.size(16.dp, 10.dp)) {
                    val wave = androidx.compose.ui.graphics.Path()
                    for (i in 0..48) {
                        val t = i / 48f
                        val y = size.height * (.5f - .34f * kotlin.math.sin(t * 6f * kotlin.math.PI).toFloat())
                        if (i == 0) wave.moveTo(0f, y) else wave.lineTo(t * size.width, y)
                    }
                    drawPath(wave, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                }
                Spacer(Modifier.width(4.dp))
                Text("Lossless", color = Color.White, fontSize = 12.sp, maxLines = 1)
            }
        } else if (!codec.isNullOrBlank()) {
            Text(codec, color = Color.White.copy(alpha = .9f), fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 88.dp).clickable(onClick = open))
        }
    }
}
