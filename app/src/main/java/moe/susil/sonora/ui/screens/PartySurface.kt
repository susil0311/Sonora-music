package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.theme.MidnightTokens
import androidx.compose.animation.core.*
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

@Composable
internal fun PartyHero(state: ListenTogether.State, title: String, position: String, connection: String, progress: Float?) {
    val song = state.playback.track
    val accent = rememberArtworkPalette(song?.thumbnailUrl).accent
    val reduced = rememberMixtapeReduceMotion()
    val lightEffects by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val social = state.whispers?.social?.collectAsStateWithLifecycle()?.value
    // Use the already extracted palette, not a second image decode and a live blur.
    val shape = RoundedCornerShape(MidnightTokens.cardRadius)
    val ground = Color(0xFF17171A)
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(shape)
        .background(Brush.verticalGradient(listOf(lerp(ground, accent, .18f), ground)))
        .border(1.dp, Color.White.copy(alpha = .12f), shape)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy((-9).dp)) {
                    state.members.take(4).forEach { ListenerFace(it, social, lerp(accent, Color.White, .5f), 34.dp, reduced) }
                }
                val synced = state.canSyncPlayback && state.clockSynced && state.roundTripMs < 350L
                Row(Modifier.widthIn(max = 150.dp).background(Color.Black.copy(alpha = .38f), CircleShape)
                    .padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    val pulse = if (synced && state.playback.isPlaying && song != null && !reduced && !lightEffects)
                        rememberInfiniteTransition(label = "party sync").animateFloat(
                            0f, 1f, infiniteRepeatable(tween(1550, easing = LinearEasing)), label = "sync ring")
                    else null
                    Canvas(Modifier.size(16.dp)) {
                        val color = if (synced) Color(0xFFA0E8C4) else Color(0xFFFFCA8A)
                        pulse?.value?.let { t -> drawCircle(color, (3f + t * 5f).dp.toPx(), alpha = .55f * (1f - t)) }
                        drawCircle(color, 3.dp.toPx())
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(connection, fontSize = 12.sp, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.animation.Crossfade(targetState = song, animationSpec = tween(if (reduced) 0 else 320),
                    label = "Party artwork") { cover -> PartyCover(cover, Modifier.size(94.dp)) }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(if (song == null) "Ready to listen" else if (state.playback.isPlaying) "Now playing together" else "Room is paused",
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


