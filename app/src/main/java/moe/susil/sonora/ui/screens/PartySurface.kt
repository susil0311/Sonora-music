package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.theme.MidnightTokens
import androidx.compose.animation.core.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import kotlin.math.sin
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import moe.susil.sonora.data.listentogether.*
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.ui.theme.rememberArtworkPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PartySheetFrame(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lerp(containerColor, accent, .07f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = MidnightTokens.sheetRadius, topEnd = MidnightTokens.sheetRadius),
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 600.dp).padding(horizontal = 22.dp)) {
            ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) { title() }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.weight(1f, fill = false)) { text() }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.End) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }
}

@Composable
internal fun PartyCover(track: PartyTrack?, modifier: Modifier) {
    val url = track?.thumbnailUrl?.takeIf { it.isNotBlank() }
        ?: track?.videoId?.takeIf { it.matches(Regex("[a-zA-Z0-9_-]{11}")) }?.let { "https://i.ytimg.com/vi/$it/mqdefault.jpg" }
    var loading by remember(url) { mutableStateOf(url != null) }
    val pulse = if (loading && !rememberMixtapeReduceMotion()) rememberInfiniteTransition(label = "cover")
        .animateFloat(.06f, .18f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "loading") else null
    Box(modifier.clip(RoundedCornerShape(MidnightTokens.artworkRadius)).background(Color.White.copy(alpha = pulse?.value ?: .1f)),
        contentAlignment = Alignment.Center) {
        Icon(SfIcons.MusicNote, null, tint = Color.White)
        if (url != null) key(url) {
            AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                onSuccess = { loading = false }, onError = { loading = false })
        }
    }
}

/**
 * A single artwork-derived colour for the room. No full-screen image decode,
 * continuous blur or shader: the art stays sharp in the player card.
 */
@Composable
internal fun roomArtworkAccent(state: ListenTogether.State, active: Boolean): Color {
    val colors = MaterialTheme.colorScheme
    val reduced = rememberMixtapeReduceMotion()
    val art = if (active && state.playback.track != null)
        rememberArtworkPalette(state.playback.track?.thumbnailUrl).accent else colors.primary
    val accent by animateColorAsState(lerp(colors.primary, art, .72f),
        animationSpec = tween(if (reduced) 0 else 600), label = "Room artwork colour")
    return accent
}

@Composable
internal fun roomAtmosphere(accent: Color, active: Boolean): Modifier {
    val colors = MaterialTheme.colorScheme
    val lightEffects by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    if (!active) return Modifier
    // This modifier is placed outside the scrolling content; its size is the
    // visible screen, not the height of every member row and setting.
    return Modifier.drawWithCache {
        val wash = Brush.verticalGradient(
            colors = listOf(lerp(colors.background, accent, if (lightEffects) .07f else .14f),
                colors.background),
            endY = minOf(size.height, 560.dp.toPx()).coerceAtLeast(1f)
        )
        val halo = if (lightEffects) null else Brush.radialGradient(
            colors = listOf(accent.copy(alpha = .11f), Color.Transparent),
            center = Offset(size.width * .82f, size.height * .12f),
            radius = (size.width * .9f).coerceAtLeast(1f)
        )
        onDrawBehind {
            drawRect(colors.background)
            drawRect(wash)
            halo?.let { drawRect(it) }
        }
    }
}

/** Entry-only animation; the outgoing screen is disposed immediately, so
 * nearby discovery, pairing dialogs and network effects never overlap. */
@Composable
internal fun partyArrival(identity: Any?, reduced: Boolean, distance: Dp = 9.dp,
    scale: Boolean = false, animate: Boolean = true): Modifier {
    val progress = remember(identity, reduced) { Animatable(if (reduced || !animate) 1f else 0f) }
    LaunchedEffect(identity, reduced) {
        if (reduced) progress.snapTo(1f)
        else if (progress.value < 1f) progress.animateTo(1f,
            tween(durationMillis = if (scale) 310 else 240, easing = FastOutSlowInEasing))
    }
    return Modifier.graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * distance.toPx()
        if (scale) {
            scaleX = .84f + .16f * p
            scaleY = scaleX
        }
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

@Composable
internal fun PartyHero(state: ListenTogether.State, title: String, position: String, connection: String, progress: Float?, accent: Color = rememberArtworkPalette(state.playback.track?.thumbnailUrl).accent) {
    val song = state.playback.track
    val reduced = rememberMixtapeReduceMotion()
    val lightEffects by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val social = state.whispers?.social?.collectAsStateWithLifecycle()?.value
    // Use the already extracted palette, not a second image decode and a live blur.
    val shape = RoundedCornerShape(MidnightTokens.cardRadius)
    val ground = Color(0xFF151519)
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(shape)
        .background(Brush.verticalGradient(listOf(lerp(ground, accent, .26f), ground)))
        .drawWithCache {
            val halo = if (lightEffects) null else Brush.radialGradient(
                colors = listOf(accent.copy(alpha = .20f), Color.Transparent),
                center = Offset(size.width * .09f, size.height * .64f),
                radius = (size.width * .72f).coerceAtLeast(1f)
            )
            onDrawBehind { halo?.let { drawRect(it) } }
        }
        .border(1.dp, Color.White.copy(alpha = .14f), shape)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy((-8).dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val members = state.members
                    val initialIds = remember(state.code) { members.map { it.memberId }.toSet() }
                    members.take(3).forEach { person ->
                        key(state.code, person.memberId) {
                            Box(partyArrival(person.memberId, reduced, 5.dp, scale = true,
                                animate = person.memberId !in initialIds)) {
                                ListenerFace(person, social, lerp(accent, Color.White, .5f), 34.dp, reduced || lightEffects)
                            }
                        }
                    }
                    if (members.size > 3) {
                        Box(Modifier.size(32.dp).background(Color(0xFF29282D), CircleShape)
                            .border(1.dp, Color.White.copy(alpha = .18f), CircleShape),
                            contentAlignment = Alignment.Center) {
                            Text("+" + (members.size - 3), color = Color.White,
                                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                val synced = state.canSyncPlayback && state.clockSynced && state.roundTripMs < 350L
                val playingTogether = synced && state.playback.isPlaying && song != null
                Row(Modifier.widthIn(max = 136.dp).background(Color.Black.copy(alpha = .38f), CircleShape)
                    .border(1.dp, Color.White.copy(alpha = .08f), CircleShape)
                    .padding(horizontal = 9.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val phase = if (playingTogether && !reduced && !lightEffects)
                        rememberInfiniteTransition(label = "Together playback").animateFloat(
                            0f, 6.283185f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "Wave")
                    else null
                    Canvas(Modifier.size(16.dp)) {
                        val color = if (synced) Color(0xFFA0E8C4) else Color(0xFFFFCA8A)
                        if (playingTogether) repeat(3) { index ->
                            val x = (4f + 4f * index).dp.toPx()
                            val half = (3.4f + 2.1f * sin((phase?.value ?: 0f) + index * 2f)).dp.toPx()
                            drawLine(color, Offset(x, center.y - half), Offset(x, center.y + half),
                                strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                        } else drawCircle(color, 3.dp.toPx())
                    }
                    Spacer(Modifier.width(5.dp))
                    Text(if (playingTogether) "Playing together" else connection,
                        style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.animation.Crossfade(targetState = song, animationSpec = tween(if (reduced) 0 else 320),
                    label = "Party artwork") { cover -> PartyCover(cover, Modifier.size(94.dp)) }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(if (song == null) "Ready to listen" else if (state.playback.isPlaying) "Now playing" else "Room is paused",
                        color = Color.White.copy(alpha = .76f), style = MaterialTheme.typography.labelMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(5.dp))
                    Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF5F3EF),
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (song != null) {
                        Text(song.artist, color = Color.White.copy(alpha = .82f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(position, color = Color.White.copy(alpha = .72f), fontSize = 12.sp)
                    } else {
                        Text(if (state.you?.isHost == true) "Play a song in Sonora to begin." else "Waiting for music to start.",
                            color = Color.White.copy(alpha = .78f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (progress != null) LinearProgressIndicator(progress = { progress },
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp).height(4.dp),
                color = Color(0xFFF5F3EF), trackColor = Color.White.copy(alpha = .22f))
        }
    }
}

@Composable
internal fun PartyShortcuts(state: ListenTogether.State, invite: () -> Unit, openChat: () -> Unit, unread: Int, accent: Color) {
    val colors = MaterialTheme.colorScheme
    val foreground = colors.onSurface
    var queue by remember(state.code) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        listOf("Invite", "Whispers", "Queue").forEachIndexed { i, label ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(MidnightTokens.artworkRadius))
                .background(lerp(colors.surfaceContainerHigh, accent, .09f))
                .border(1.dp, colors.outlineVariant.copy(alpha = .5f), RoundedCornerShape(MidnightTokens.artworkRadius))
                .clickable(role = Role.Button) {
                    when (i) {
                        0 -> invite()
                        1 -> openChat()
                        else -> queue = true
                    }
                }.padding(vertical = 11.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(38.dp).background(colors.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.Center) {
                    if (i == 1) ChatGlyph(foreground)
                    else Icon(if (i == 0) SfIcons.Share else SfIcons.PlaylistPlay, null, Modifier.size(22.dp), tint = foreground)
                    if (i == 1 && unread > 0) Badge(Modifier.align(Alignment.TopEnd).offset(10.dp, (-4).dp)) { Text(unread.toString()) }
                }
                Text(label, Modifier.padding(top = 4.dp), color = foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
    if (queue) PartySheetFrame(onDismissRequest = { queue = false }, accent = accent,
        title = { Text("Party queue") }, confirmButton = { TextButton(onClick = { queue = false }) { Text("Done") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                state.playback.track?.let { Text("Now playing · " + it.title, fontWeight = FontWeight.Bold) }
                val room = state.whispers
                val social = room?.social?.collectAsStateWithLifecycle()?.value
                if (room != null && social != null) VotePanel(state, room, social, rememberMixtapeReduceMotion())
                else state.queue.items.drop((state.playback.queueIndex + 1).coerceAtLeast(0)).forEach { Text(it.title) }
            }
        })
}


