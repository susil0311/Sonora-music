package moe.susil.sonora.ui.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import moe.susil.sonora.LocalArtworkColor
import moe.susil.sonora.LocalPlayerConnection
import moe.susil.sonora.R
import moe.susil.sonora.ui.player.flagship.AnimatedPlayGlyph
import moe.susil.sonora.ui.utils.stableStatusBarsPadding

internal val MidnightPlayerKey = booleanPreferencesKey("sonoraMidnightPlayer")
internal val LocalMidnight = staticCompositionLocalOf { false }

@Composable
internal fun MidnightPlayer(
    transition: PlayerPageTransition,
    onCollapse: () -> Unit,
    onMenu: () -> Unit,
    onSwitchSource: () -> Unit,
) {
    val connection = LocalPlayerConnection.current ?: return
    val track by connection.uiState.trackInfo.collectAsState()
    val page = transition.page
    val tint by animateColorAsState(LocalArtworkColor.current, tween(650), label = "midnightArt")
    val backdrop = remember(tint) {
        Brush.verticalGradient(listOf(tint.copy(alpha = .42f), tint.copy(alpha = .14f), Color.Transparent))
    }
    var history by remember { mutableStateOf(false) }
    fun toggle(target: PlayerPage) {
        if (target == page) transition.close() else transition.open(target)
    }
    CompositionLocalProvider(LocalMidnight provides true) {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(Color(0xFF101016)).background(backdrop)
                .stableStatusBarsPadding().navigationBarsPadding(),
        ) {
            val short = maxHeight < 540.dp
            val gutter = if (maxWidth < 360.dp || short) 16.dp else 30.dp
            val viewportHeight = maxHeight
            val fullArt = minOf(maxWidth - gutter * 2, maxHeight - 405.dp).coerceAtLeast(54.dp)
            // Sonora's cover and credits share the page spring and arrive at a 54dp thumbnail together.
            val progress = if (short) 1f else transition.headerProgress.coerceIn(0f, 1f)
            val artSize = lerp(fullArt, 54.dp, progress)
            val radius = lerp(16.dp, 8.dp, progress)
            val artStart = lerp(((maxWidth - gutter * 2 - fullArt) / 2).coerceAtLeast(0.dp), 0.dp, progress)
            val coverSwipe = Modifier.pointerInput(connection, page) {
                if (page != PlayerPage.NONE) return@pointerInput
                var travel = 0f
                val threshold = 56.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { travel = 0f },
                    onDragEnd = {
                        val controls = connection.uiState.transportState.value
                        if (travel < -threshold && controls.canSkipNext) connection.seekToNext()
                        if (travel > threshold && controls.canSkipPrevious) connection.seekToPrevious()
                    },
                    onHorizontalDrag = { change, distance ->
                        change.consume()
                        travel += distance
                    },
                )
            }
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!short) {
                    Box(Modifier.fillMaxWidth().height(32.dp).clickable {
                        if (page == PlayerPage.NONE) onCollapse() else transition.close()
                    }, contentAlignment = Alignment.Center) {
                        Box(Modifier.size(40.dp, 5.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(.45f)))
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (progress < 1f) Spacer(Modifier.weight(1f - progress))
                        Box(Modifier.fillMaxWidth().padding(horizontal = gutter)) {
                            Crossfade(track.thumbnailUrl, modifier = Modifier.offset(x = artStart).size(artSize)
                                .clip(RoundedCornerShape(radius)).background(Color.White.copy(.08f)).then(coverSwipe)
                                .clickable { if (page != PlayerPage.NONE) transition.close() else onMenu() },
                                label = "midnightCover") { url ->
                                AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(
                                    start = lerp(0.dp, 66.dp, progress),
                                    top = lerp(fullArt + 18.dp, 0.dp, progress),
                                ).height(60.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f).clickable(onClick = onMenu)) {
                                    Text(track.title, Modifier.basicMarquee(), color = Color.White,
                                        maxLines = 1, fontSize = (23f - 5f * progress).sp, fontWeight = FontWeight.Bold)
                                    Text(track.artist, Modifier.basicMarquee(), color = Color.White.copy(.68f),
                                        maxLines = 1, fontSize = (18f - 3f * progress).sp)
                                }
                                MidnightIcon(if (track.liked) R.drawable.favorite else R.drawable.favorite_border,
                                    R.string.like, track.liked) { connection.toggleLike() }
                                MidnightIcon(R.drawable.more_horiz, R.string.midnight_options, action = onMenu)
                            }
                        }
                        if (page != PlayerPage.NONE) {
                            Crossfade(page, Modifier.weight(1f).fillMaxWidth(), label = "midnightPage") { shown ->
                                when (shown) {
                                    PlayerPage.LYRICS -> LyricsScreen(
                                        onClose = transition::close, screenHeight = viewportHeight,
                                        contentBottomInset = 0.dp, showHeader = false, onSwitchSource = onSwitchSource,
                                    )
                                    PlayerPage.QUEUE -> key(history) {
                                        QueueScreen(onClose = transition::close, contentBottomInset = 0.dp,
                                            controlsClearance = 0.dp, showHeader = false, showPlaying = false,
                                            showHistory = history)
                                    }
                                    PlayerPage.NONE -> Unit
                                }
                            }
                        } else Spacer(Modifier.weight(1f))
                    }
                }
                PlayerProgressSlider(horizontalPadding = gutter)
                MidnightTransport()
                if (!short && page == PlayerPage.NONE) {
                    Box(Modifier.padding(horizontal = gutter - 6.dp)) { VolumeRow(listening = true) }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = gutter), horizontalArrangement = Arrangement.SpaceBetween) {
                    MidnightIcon(R.drawable.lyrics, R.string.lyrics, page == PlayerPage.LYRICS) { toggle(PlayerPage.LYRICS) }
                    if (page == PlayerPage.QUEUE) {
                        MidnightIcon(R.drawable.history, R.string.history, history) { history = !history }
                    } else {
                        MidnightIcon(R.drawable.expand_more, R.string.midnight_collapse, action = onCollapse)
                    }
                    MidnightIcon(R.drawable.apple_queue, R.string.queue, page == PlayerPage.QUEUE) { toggle(PlayerPage.QUEUE) }
                }
            }
        }
    }
}

@Composable
private fun MidnightTransport() {
    val connection = LocalPlayerConnection.current ?: return
    val transport by connection.uiState.transportState.collectAsState()
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically) {
        MidnightIcon(R.drawable.shuffle, R.string.shuffle, transport.shuffleModeEnabled) { connection.toggleShuffle() }
        MidnightIcon(R.drawable.apple_skip_previous, R.string.previous, large = true, enabled = transport.canSkipPrevious) {
            connection.seekToPrevious()
        }
        val label = stringResource(if (transport.isPlaying) R.string.pause else R.string.play)
        IconButton(modifier = Modifier.size(62.dp).semantics { contentDescription = label }, onClick = {
            if (transport.playbackState == Player.STATE_ENDED) {
                connection.player.seekTo(0, 0)
                connection.player.playWhenReady = true
            } else connection.togglePlayPause()
        }) {
            AnimatedPlayGlyph(playing = transport.isPlaying, color = Color.White, height = 38.dp)
        }
        MidnightIcon(R.drawable.apple_skip_next, R.string.next, large = true, enabled = transport.canSkipNext) {
            connection.seekToNext()
        }
        MidnightIcon(if (transport.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.repeat_one else R.drawable.repeat,
            R.string.repeat, transport.repeatMode != Player.REPEAT_MODE_OFF) { connection.toggleRepeat() }
    }
}

@Composable
private fun MidnightIcon(
    icon: Int, description: Int, selected: Boolean = false, large: Boolean = false,
    enabled: Boolean = true, action: () -> Unit,
) {
    val background by animateColorAsState(if (selected) Color.White.copy(.2f) else Color.Transparent,
        label = "midnightSelection")
    IconButton(onClick = action, enabled = enabled) {
        Box(Modifier.size(if (large) 46.dp else 38.dp).clip(RoundedCornerShape(12.dp)).background(background),
            contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), stringResource(description), Modifier.size(if (large) 38.dp else 23.dp),
                tint = Color.White.copy(if (enabled) 1f else .35f))
        }
    }
}
