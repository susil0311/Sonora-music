package moe.susil.sonora.ui.screens

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import moe.susil.sonora.data.listentogether.*
import moe.susil.sonora.ui.components.ListenTogetherAvatar
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.ui.theme.rememberArtworkPalette
import kotlin.math.sin

private val reactions = listOf("❤️", "🔥", "😭", "🫶", "✨", "🎶", "😂")
private val glass = Color(0xEA201C24)

@Composable
internal fun WhispersEntry(state: ListenTogether.State, player: Boolean = false) {
    val room = state.whispers ?: return
    val history by room.history.collectAsStateWithLifecycle()
    var open by remember(room) { mutableStateOf(false) }
    val unread = history.unread
    if (player) {
        Box(
            Modifier.width(52.dp).fillMaxHeight()
                .semantics { contentDescription = if (unread > 0) "Whispers, $unread unread" else "Whispers" }
                .clickable(role = androidx.compose.ui.semantics.Role.Button) { open = true },
            contentAlignment = Alignment.Center,
        ) {
            ChatGlyph(Color.White)
            if (unread > 0) {
                Box(Modifier.offset(x = 10.dp, y = (-9).dp).size(9.dp)
                    .background(Color(0xFFFF6984), CircleShape).border(1.dp, glass, CircleShape))
            }
        }
    } else {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable { open = true }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChatGlyph(MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Text("Whispers", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            if (unread > 0) Badge { Text(unread.toString()) }
            Icon(SfIcons.ChevronRight, null, Modifier.padding(start = 10.dp).size(16.dp))
        }
    }
    if (open) {
        val accent = lerp(rememberArtworkPalette(state.playback.track?.thumbnailUrl).accent, Color.White, .48f)
        WhisperSheet(state, room, history, accent) { open = false }
    }
}

@Composable
private fun ChatGlyph(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val unit = size.width / 22f
        drawRoundRect(color, Offset(unit, 2 * unit), androidx.compose.ui.geometry.Size(20 * unit, 16 * unit),
            CornerRadius(7 * unit))
        drawPath(androidx.compose.ui.graphics.Path().apply {
            moveTo(5 * unit, 15 * unit)
            lineTo(4 * unit, 21 * unit)
            lineTo(11 * unit, 17 * unit)
            close()
        }, color)
        for (x in 7..15 step 4) drawCircle(glass, 1.15f * unit, Offset(x * unit, 10 * unit))
    }
}

@Composable
private fun ReactionFlight(room: WhisperRoom) {
    val visible = remember(room) { mutableStateListOf<Whisper>() }
    LaunchedEffect(room) {
        room.events.collect { event ->
            if (event.kind == "reaction") {
                if (visible.size == 3) visible.removeAt(0)
                visible.add(event)
            }
        }
    }
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))) {
        visible.forEachIndexed { index, item ->
            key(item.id) {
                val progress = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    progress.animateTo(1f, tween(1750, easing = LinearEasing))
                    visible.remove(item)
                }
                repeat(if (item.burst) 3 else 1) { n ->
                    Text(item.text, fontSize = 24.sp, modifier = Modifier.align(Alignment.BottomEnd).graphicsLayer {
                        val t = progress.value
                        translationY = -t * 112.dp.toPx()
                        translationX = (sin(t * 5f + index + n) * 12f - n * 24f - 16f).dp.toPx()
                        alpha = minOf(t * 10f, (1f - t) * 3f, 1f)
                    })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun WhisperSheet(
    state: ListenTogether.State, room: WhisperRoom, history: WhisperLog, accent: Color,
    dismiss: () -> Unit,
) {
    val me = state.you?.memberId
    val track = state.playback.track
    val live = state.canSyncPlayback
    val list = rememberLazyListState()
    var draft by remember(room) { mutableStateOf("") }
    var reply by remember(room) { mutableStateOf<Whisper?>(null) }
    var stamp by remember(track?.videoId) { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("whispers", 0) }
    var animateReactions by remember { mutableStateOf(prefs.getBoolean("reactions", true)) }
    var lastTyped by remember { mutableLongStateOf(0L) }
    var typing by remember { mutableStateOf<Whisper?>(null) }
    var notice by remember { mutableStateOf<Whisper?>(null) }
    val reduced = rememberMixtapeReduceMotion()
    LaunchedEffect(room) {
        room.events.collect { e ->
            when (e.kind) {
                "typing" -> if (e.by != me) typing = e
                "reaction", "rejected" -> notice = e
                "delete" -> if (reply?.id == e.target) reply = null
                else -> if (typing?.by == e.by) typing = null
            }
        }
    }
    LaunchedEffect(typing) { delay(2600); typing = null }
    LaunchedEffect(notice) { delay(2300); notice = null }
    LaunchedEffect(history.entries) {
        if (reply != null && history.entries.none { it.id == reply?.id }) reply = null
    }
    LaunchedEffect(history.entries.lastOrNull()?.id) {
        room.markRead()
        if (history.entries.isNotEmpty() && (list.firstVisibleItemIndex == 0 || history.entries.last().by == me)) {
            if (reduced) list.scrollToItem(0) else list.animateScrollToItem(0)
        }
    }
    ModalBottomSheet(
        onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF17151B), contentColor = Color.White,
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.84f).imePadding().padding(horizontal = 16.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(34.dp, 4.dp).background(Color.DarkGray, CircleShape))
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(accent.copy(alpha = .13f), CircleShape), contentAlignment = Alignment.Center) {
                    ChatGlyph(accent)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Whispers", fontWeight = FontWeight.Bold, fontSize = 21.sp)
                    Text("${state.members.size} in room", fontSize = 12.sp, color = Color.LightGray)
                }
                if (!reduced) IconToggleButton(checked = animateReactions, onCheckedChange = {
                    animateReactions = it
                    prefs.edit().putBoolean("reactions", it).apply()
                }) {
                    Icon(SfIcons.GraphicEq, "Animate reactions", tint = if (animateReactions) accent else Color.Gray)
                }
                IconButton(onClick = dismiss) { Icon(SfIcons.Close, "Close chat", Modifier.size(18.dp)) }
            }
            Text(
                when {
                    !live -> "Reconnecting…"
                    notice?.kind == "rejected" -> "Couldn’t send. Check the message or try again shortly."
                    notice != null -> "${notice?.name} reacted ${notice?.text}" +
                        (history.entries.find { it.id == notice?.target }?.let { " to " + it.text.ifBlank { it.title } } ?: "")
                    typing != null -> "${typing?.name} is typing…"
                    track != null -> "♫  ${track.title}" + track.artist.takeIf { it.isNotBlank() }?.let { "  ·  $it" }.orEmpty()
                    else -> "Only people in this room can see the chat"
                }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    .background(accent.copy(alpha = .08f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                color = accent, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(), state = list, reverseLayout = true,
                    contentPadding = PaddingValues(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val entries = history.entries.asReversed()
                    if (entries.isEmpty()) item {
                        Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            ChatGlyph(accent)
                            Text("What’s on your mind?", Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
                            Text("Send a reaction or share a lyric.", color = Color.LightGray, fontSize = 13.sp)
                        }
                    }
                    itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                        WhisperBubble(entry, history.entries.find { it.id == entry.target }, state, room, accent) { reply = entry }
                        val previous = entries.getOrNull(index + 1)
                        if (entry.position >= 0 && entry.trackId != previous?.trackId) {
                            Text("♫  " + entry.title, color = accent, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    item { Text("The last 40 messages are shared with everyone who joins. Chat clears when the room ends.", color = Color.Gray, fontSize = 12.sp) }
                }
                if (!reduced && animateReactions) ReactionFlight(room)
            }
            HorizontalDivider(color = Color.White.copy(alpha = .08f))
            reply?.let { selected ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("↪ ${selected.name} · ${selected.text.ifBlank { selected.title }}", Modifier.weight(1f), color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = { reply = null }) { Icon(SfIcons.Close, "Cancel reply", Modifier.size(16.dp)) }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.SpaceEvenly) {
                reactions.forEach { symbol ->
                    fun react(burst: Boolean) {
                        if (ListenTogether.whisper(room, "reaction", symbol, reply?.id.orEmpty(), burst = burst)) reply = null
                    }
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).combinedClickable(
                            enabled = live, onClick = { react(false) }, onLongClick = { react(true) },
                        ), contentAlignment = Alignment.Center,
                    ) { Text(symbol, fontSize = 22.sp) }
                }
            }
            Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = draft,
                    onValueChange = { value ->
                        if (value.length <= 280) draft = value
                        val now = SystemClock.elapsedRealtime()
                        if (value.isNotBlank() && now - lastTyped > 2000) {
                            ListenTogether.whisper(room, "typing")
                            lastTyped = now
                        }
                    },
                    modifier = Modifier.weight(1f), maxLines = 3, shape = RoundedCornerShape(24.dp),
                    placeholder = { Text(if (stamp) "At this moment…" else "Message…") },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = glass, unfocusedContainerColor = glass,
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedPlaceholderColor = Color.LightGray, unfocusedPlaceholderColor = Color.LightGray,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, cursorColor = accent,
                    ),
                    trailingIcon = {
                        if (track != null) IconToggleButton(checked = stamp, onCheckedChange = { stamp = it }) {
                            Icon(SfIcons.MusicNote, "Include song and timestamp", Modifier.size(19.dp), tint = if (stamp) accent else Color.Gray)
                        }
                    },
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    enabled = live && draft.isNotBlank(),
                    modifier = Modifier.background(if (live && draft.isNotBlank()) accent else glass, CircleShape),
                    onClick = {
                        if (ListenTogether.whisper(room, "message", draft.trim(), reply?.id.orEmpty(), if (stamp) track?.videoId.orEmpty() else "")) {
                            draft = ""
                            reply = null
                        }
                    },
                ) { Icon(SfIcons.Upload, "Send", tint = if (live && draft.isNotBlank()) Color.Black else Color.Gray) }
            }
        }
    }
}

@Composable
private fun WhisperBubble(
    entry: Whisper, parent: Whisper?, state: ListenTogether.State, room: WhisperRoom, accent: Color, reply: () -> Unit,
) {
    val mine = entry.by == state.you?.memberId
    val member = state.members.find { it.memberId == entry.by }
    var actions by remember { mutableStateOf(false) }
    val live = state.canSyncPlayback
    Row(
        Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (!mine) {
            val url = member?.avatarUrl
            if (url.isNullOrBlank()) {
                Box(Modifier.size(30.dp).background(glass, CircleShape), contentAlignment = Alignment.Center) {
                    Text(entry.name.take(1), color = accent)
                }
            } else ListenTogetherAvatar(url, 30.dp)
            Spacer(Modifier.width(7.dp))
        }
        Column(
            Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(
                topStart = 18.dp, topEnd = 18.dp,
                bottomStart = if (mine) 18.dp else 5.dp, bottomEnd = if (mine) 5.dp else 18.dp,
            ))
                .background(if (mine) lerp(glass, accent, .23f) else glass)
                .clickable { actions = !actions }.padding(horizontal = 13.dp, vertical = 9.dp),
        ) {
            Text((if (mine) "You" else entry.name) + (if (member?.isHost == true) " · Host" else ""),
                color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (entry.target.isNotBlank()) {
                Text("↪ " + (parent?.let { it.name + " · " + it.text.ifBlank { it.title } } ?: "Earlier message"),
                    color = Color.LightGray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (entry.kind == "request") {
                Text("♫  " + entry.title, fontWeight = FontWeight.Bold)
                Text(entry.artist, fontSize = 13.sp, color = Color.LightGray)
                if (!state.controlsLocked) {
                    val queued = state.queue.items.any { it.videoId == entry.trackId }
                    TextButton(enabled = live && !queued, onClick = {
                        val latest = ListenTogether.state.value
                        if (latest.whispers === room && latest.canSyncPlayback && !latest.controlsLocked) {
                            ListenTogether.queueAdd(listOf(PartyTrack(entry.trackId, entry.title, entry.artist)))
                        }
                    }) { Text(if (queued) "In queue" else "+ Add to queue", color = accent) }
                }
            } else {
                Text(if (entry.kind == "lyric") "“${entry.text}”" else entry.text, color = Color.White)
                if (entry.position >= 0) {
                    val sec = entry.position / 1000
                    Text("♫  ${entry.title} · ${sec / 60}:${(sec % 60).toString().padStart(2, '0')}", fontSize = 12.sp, color = accent)
                }
            }
            if (actions) {
                Row {
                    TextButton(onClick = { reply(); actions = false }) { Text("Reply / react", color = accent) }
                    if (mine || state.you?.isHost == true) TextButton(
                        enabled = live, onClick = { ListenTogether.whisper(room, "delete", target = entry.id) },
                    ) { Text("Remove", color = Color(0xFFFFA69F)) }
                }
            }
        }
    }
}
