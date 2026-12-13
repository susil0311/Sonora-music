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
import androidx.compose.ui.platform.LocalContext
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
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("whispers", 0) }
    var bubbles by remember { mutableStateOf(prefs.getBoolean("messages", true)) }
    var emoji by remember { mutableStateOf(prefs.getBoolean("reactions", true)) }
    val accent = lerp(rememberArtworkPalette(state.playback.track?.thumbnailUrl).accent, Color.White, .48f)
    val unread = if (history.unread > 0) " · ${history.unread}" else ""
    if (player) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight
            val top = if (wide) 12.dp else 66.dp
            Column(
                Modifier.statusBarsPadding().padding(start = 16.dp, top = top)
                    .widthIn(max = if (wide) maxWidth * .4f else maxWidth * .78f),
                horizontalAlignment = Alignment.Start,
            ) {
                Surface(
                    onClick = { open = true }, shape = CircleShape, color = glass,
                    border = BorderStroke(1.dp, accent.copy(alpha = .32f)),
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(SfIcons.GraphicEq, null, Modifier.size(17.dp), tint = accent)
                        Spacer(Modifier.width(7.dp))
                        Text("Whispers$unread", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
                if (!open && state.canSyncPlayback && (bubbles || emoji)) {
                    FloatingWhispers(room, bubbles, emoji, accent, if (wide) 1 else 3)
                }
            }
        }
    } else {
        FilledTonalButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(SfIcons.GraphicEq, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Whispers$unread")
        }
    }
    if (open) {
        WhisperSheet(state, room, history, accent, bubbles, emoji, { messages, reactionsOn ->
            bubbles = messages
            emoji = reactionsOn
            prefs.edit().putBoolean("messages", messages).putBoolean("reactions", reactionsOn).apply()
        }) { open = false }
    }
}

@Composable
private fun FloatingWhispers(room: WhisperRoom, bubbles: Boolean, emoji: Boolean, accent: Color, limit: Int) {
    val reduced = rememberMixtapeReduceMotion()
    val visible = remember(room, bubbles, emoji) { mutableStateListOf<Whisper>() }
    LaunchedEffect(bubbles, emoji, room, reduced, limit) {
        room.events.collect { event ->
            when (event.kind) {
                "delete" -> visible.removeAll { it.id == event.target }
                "reaction" -> if (emoji) visible.add(event)
                "message", "request", "lyric" -> if (bubbles) visible.add(event)
            }
            while (visible.size > limit) visible.removeAt(0)
        }
    }
    Box(Modifier.fillMaxWidth().height(if (limit == 1) 80.dp else 172.dp).clip(RoundedCornerShape(12.dp))) {
        visible.forEachIndexed { index, item ->
            key(item.id) {
                val reaction = item.kind == "reaction"
                val life = if (reaction) 2100 else 5000
                val progress = remember { Animatable(0f) }
                LaunchedEffect(reduced) {
                    if (reduced) delay(life.toLong()) else progress.animateTo(1f, tween(life, easing = LinearEasing))
                    visible.remove(item)
                }
                if (reaction) {
                    repeat(if (item.burst && !reduced) 3 else 1) { n ->
                        Text(item.text, fontSize = 27.sp, modifier = Modifier.align(Alignment.BottomCenter).graphicsLayer {
                            val t = if (reduced) .5f else progress.value
                            translationY = -t * (if (limit == 1) 40.dp else 126.dp).toPx()
                            translationX = (sin(t * 5f + index + n) * 23f + n * 29f - 24f).dp.toPx()
                            alpha = ((1f - t) * 4f).coerceIn(0f, 1f)
                        })
                    }
                } else {
                    Row(
                        Modifier.offset(y = (index * 54 + 8).dp).graphicsLayer {
                            if (!reduced) {
                                val t = progress.value
                                translationY = (1f - t * 2f) * 7.dp.toPx()
                                alpha = minOf(t * 12, (1f - t) * 8, 1f)
                            }
                        }.background(glass, RoundedCornerShape(14.dp)).padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(item.name, Modifier.widthIn(max = 72.dp), color = accent, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(7.dp))
                        Text(item.text.ifBlank { "♫ " + item.title }, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun WhisperSheet(
    state: ListenTogether.State, room: WhisperRoom, history: WhisperLog, accent: Color,
    bubbles: Boolean, emoji: Boolean, preferences: (Boolean, Boolean) -> Unit, dismiss: () -> Unit,
) {
    val me = state.you?.memberId
    val track = state.playback.track
    val live = state.canSyncPlayback
    val list = rememberLazyListState()
    var draft by remember(room) { mutableStateOf("") }
    var reply by remember(room) { mutableStateOf<Whisper?>(null) }
    var stamp by remember(track?.videoId) { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Whispers", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 23.sp)
                TextButton(onClick = { settings = !settings }) { Text(if (settings) "Done" else "Effects", color = accent) }
                IconButton(onClick = dismiss) { Icon(SfIcons.Close, "Close chat", Modifier.size(18.dp)) }
            }
            if (settings) {
                EffectSwitch("Floating messages", bubbles) { preferences(it, emoji) }
                EffectSwitch("Flying reactions", emoji) { preferences(bubbles, it) }
            }
            Text(
                when {
                    !live -> "Reconnecting…"
                    notice?.kind == "rejected" -> "Couldn’t send. Check the message or try again shortly."
                    notice != null -> "${notice?.name} reacted ${notice?.text}" +
                        (history.entries.find { it.id == notice?.target }?.let { " to " + it.text.ifBlank { it.title } } ?: "")
                    typing != null -> "${typing?.name} is typing…"
                    track != null -> "♫  ${track.title}  ·  ${state.members.size} in room"
                    else -> "Only people in this room can see the chat"
                }, color = accent, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(), state = list, reverseLayout = true,
                contentPadding = PaddingValues(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val entries = history.entries.asReversed()
                if (entries.isEmpty()) item {
                    Text("Start the conversation or send a reaction.", color = Color.LightGray, modifier = Modifier.padding(vertical = 18.dp))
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
            reply?.let { selected ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("↪ ${selected.name} · ${selected.text.ifBlank { selected.title }}", Modifier.weight(1f), color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = { reply = null }) { Icon(SfIcons.Close, "Cancel reply", Modifier.size(16.dp)) }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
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
private fun EffectSwitch(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, change)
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
            Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(18.dp))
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
