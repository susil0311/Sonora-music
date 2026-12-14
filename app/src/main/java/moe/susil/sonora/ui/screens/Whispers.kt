package moe.susil.sonora.ui.screens

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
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
import androidx.compose.ui.zIndex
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
import kotlinx.coroutines.launch
import androidx.compose.animation.animateColorAsState
import moe.susil.sonora.data.listentogether.*
import moe.susil.sonora.ui.components.ListenTogetherAvatar
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.ui.theme.rememberArtworkPalette
import kotlin.math.sin

private val reactions = listOf("❤️", "🔥", "😭", "🫶", "✨", "🎶", "😂")
private val glass = Color(0xEA201C24)

@Composable
internal fun WhispersEntry(state: ListenTogether.State, player: Boolean = false, invite: (() -> Unit)? = null) {
    val room = state.whispers ?: return
    val history by room.history.collectAsStateWithLifecycle()
    var open by remember(room) { mutableStateOf(false) }
    val direct by room.direct.collectAsStateWithLifecycle()
    val unread = history.unread + direct.unread
    val target = lerp(rememberArtworkPalette(state.playback.track?.thumbnailUrl).accent, Color.White, .48f)
    val reduced = rememberMixtapeReduceMotion()
    val accent by animateColorAsState(target, tween(if (reduced) 0 else 650), label = "party palette")
    if (player) {
        Box(
            Modifier.width(52.dp).fillMaxHeight()
                .semantics { contentDescription = if (unread > 0) "Whispers, $unread unread" else "Whispers" }
                .clickable(role = androidx.compose.ui.semantics.Role.Button) { open = true },
            contentAlignment = Alignment.Center,
        ) {
            ChatGlyph(Color.White)
            if (unread > 0) {
                val dot = remember { Animatable(if (reduced) 1f else .55f) }
                LaunchedEffect(unread, reduced) {
                    if (!reduced) dot.animateTo(1.23f, tween(120))
                    dot.animateTo(1f, tween(if (reduced) 0 else 170))
                }
                Box(Modifier.offset(x = 10.dp, y = (-9).dp).size(9.dp)
                    .graphicsLayer { scaleX = dot.value; scaleY = dot.value }
                    .background(accent, CircleShape).border(1.dp, glass, CircleShape))
            }
        }
    } else if (invite != null) {
        PartyShortcuts(state, invite, { open = true }, unread, accent)
    }
    if (open) {
        WhisperSheet(state, room, history, accent) { open = false }
    }
}

@Composable
internal fun Portrait(name: String, url: String?, accent: Color, size: Dp = 36.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(lerp(glass, accent, .18f))
        .border(1.dp, Color(0xFF17151B), CircleShape), contentAlignment = Alignment.Center) {
        Text(name.trim().split(' ').filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.take(1) }.uppercase().ifBlank { "?" },
            color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
        if (url != null && url.startsWith("https://", true)) ListenTogetherAvatar(url, size)
    }
}

@Composable
private fun MusicCard(entry: Whisper, accent: Color) {
    val seconds = entry.position / 1000
    val cover = entry.cover?.takeIf { it.startsWith("https://", true) }
        ?: entry.trackId.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }?.let { "https://i.ytimg.com/vi/$it/mqdefault.jpg" }
    Row(Modifier.widthIn(max = 235.dp).fillMaxWidth().padding(vertical = 5.dp)
        .background(Color.Black.copy(alpha = .22f), RoundedCornerShape(13.dp)).padding(9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(9.dp)).background(glass), contentAlignment = Alignment.Center) {
            Icon(SfIcons.MusicNote, null, tint = accent)
            if (cover != null) AsyncImage(model = cover, contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(when (entry.kind) {
                "request" -> "Song request"
                "lyric" -> "Shared lyric"
                else -> "Shared moment"
            } + if (entry.position >= 0) " · ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}" else "",
                color = accent, fontSize = 11.sp)
            Text(entry.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (entry.artist.isNotBlank()) Text(entry.artist, color = Color.LightGray, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun ChatGlyph(color: Color) {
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
        listOf(2f, 4f, 2.8f, 1.4f).forEachIndexed { index, height ->
            val x = (6.5f + 3f * index) * unit
            drawLine(glass, Offset(x, (10 - height) * unit), Offset(x, (10 + height) * unit),
                1.6f * unit, androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

@Composable
private fun ReactionFlight(room: WhisperRoom, faces: List<String>, accent: Color) {
    val visible = remember(room) { mutableStateListOf<Whisper>() }
    LaunchedEffect(room) {
        room.events.collect { event ->
            if (event.kind == "reaction" && (event.target.isBlank() || event.by in event.reactions)) {
                if (visible.size == 3) visible.removeAt(0)
                visible.add(event)
            }
        }
    }
    visible.forEach { item ->
        key(item.id) {
            val progress = remember { Animatable(0f) }
            LaunchedEffect(item.id) {
                progress.animateTo(1f, tween(1300, easing = LinearEasing))
                visible.remove(item)
            }
            val slot = faces.indexOf(item.by)
            // The header overlaps 28dp portraits by 10dp. Overflow senders
            // briefly occupy the last slot so their reaction has a source too.
            val origin = if (slot >= 0) slot else faces.lastIndex.coerceAtLeast(0)
            Box(Modifier.offset(x = (origin * 18).dp).size(28.dp), contentAlignment = Alignment.Center) {
                if (slot < 0) Box(Modifier.graphicsLayer {
                    alpha = ((1f - progress.value) * 4f).coerceAtMost(1f)
                }) { Portrait(item.name, item.avatarUrl, accent, 28.dp) }
                repeat(if (item.burst) 3 else 1) { n ->
                    Text(item.text, fontSize = 21.sp, maxLines = 1, modifier = Modifier.graphicsLayer {
                        val t = progress.value
                        val spread = if (item.burst) n - 1 else 0
                        translationY = (t * 95f - sin(t * 3.14159f) * 12f).dp.toPx()
                        translationX = (t * (24f + spread * 20f) + sin(t * 6f) * 6f).dp.toPx()
                        alpha = minOf(t * 12f, (1f - t) * 3f, 1f)
                        scaleX = .55f + .55f * sin(t * 3.14159f)
                        scaleY = scaleX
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
    val live = state.canMessage
    val list = rememberLazyListState()
    val muted by room.muted.collectAsStateWithLifecycle()
    val pending by room.pending.collectAsStateWithLifecycle()
    val failed by room.failed.collectAsStateWithLifecycle()
    var panel by remember { mutableStateOf("") }
    val online = state.members.filter { it.connected }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val directory by room.crypto.roster.collectAsStateWithLifecycle()
    val social by room.social.collectAsStateWithLifecycle()
    val direct by room.direct.collectAsStateWithLifecycle()
    var peer by remember(room) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val atBottom by remember { derivedStateOf { list.firstVisibleItemIndex == 0 } }
    val firstUnread = remember(room) { history.entries.firstOrNull { it.id in history.unreadIds }?.id }
    val initialIds = remember(room) { history.entries.map { it.id }.toSet() }
    var draft by remember(room) { mutableStateOf("") }
    var reply by remember(room) { mutableStateOf<Whisper?>(null) }
    var stamp by remember(track?.videoId) { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("whispers", 0) }
    var ambient by remember { mutableStateOf(prefs.getBoolean("ambient", false)) }
    var animateReactions by remember { mutableStateOf(prefs.getBoolean("reactions", true)) }
    var feedback by remember { mutableStateOf(prefs.getBoolean("feedback", false)) }
    var dots by remember { mutableIntStateOf(3) }
    var lastTyped by remember { mutableLongStateOf(0L) }
    var typing by remember { mutableStateOf<Whisper?>(null) }
    var notice by remember { mutableStateOf<Whisper?>(null) }
    val reduced = rememberMixtapeReduceMotion()
    LaunchedEffect(typing, reduced) {
        dots = 3
        while (typing != null && !reduced) {
            delay(360)
            dots = dots % 3 + 1
        }
    }
    LaunchedEffect(room) {
        room.events.collect { e ->
            if (feedback && e.by != me && e.kind in listOf("message", "request", "lyric")) {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            }
            when (e.kind) {
                "typing" -> if (e.by != me) typing = e
                "reaction" -> if (e.target.isBlank() || e.by in e.reactions) notice = e else notice = null
                "rejected" -> notice = e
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
    LaunchedEffect(atBottom, history.unread, peer, panel) { if (atBottom && peer == null && panel.isEmpty()) room.markRead() }
    LaunchedEffect(social?.privateChat, state.members) {
        if (social?.privateChat != true || state.members.none { it.memberId == peer }) peer = null
    }
    LaunchedEffect(history.entries.lastOrNull()?.id, peer) {
        if (peer != null) return@LaunchedEffect
        if (history.entries.isNotEmpty() && (list.firstVisibleItemIndex == 0 || history.entries.last().by == me)) {
            if (reduced) list.scrollToItem(0) else list.animateScrollToItem(0)
        }
    }
    ModalBottomSheet(
        onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF17151B), contentColor = Color.White,
        dragHandle = null,
    ) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(.88f)) thread@ {
            PartyBackdrop(accent, ambient, reduced)
            val other = state.members.find { it.memberId == peer }
            if (social?.privateChat == true && other != null) {
                key(other.memberId, social?.generation) { PrivateThread(room, state, other, accent) { peer = null } }
                return@thread
            }
            Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 12.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(34.dp, 4.dp).background(Color.DarkGray, CircleShape))
                Row(Modifier.fillMaxWidth().zIndex(1f).padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clickable { panel = "Listeners" }.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        val faces = state.members.take(3)
                        Box(Modifier.zIndex(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                                faces.forEach { person -> ListenerFace(person, social, accent, 28.dp, reduced) }
                            }
                            if (live && !reduced && animateReactions && panel.isEmpty()) {
                                Box(Modifier.matchParentSize()) {
                                    ReactionFlight(room, faces.map { it.memberId }, accent)
                                }
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text("Whispers", fontWeight = FontWeight.Bold, fontSize = 19.sp, maxLines = 1)
                            Text(if (direct.unread > 0) "${direct.unread} private" else if (live) "●  ${online.size} online" else "Reconnecting chat…",
                                fontSize = 12.sp, color = if (live) accent else Color.LightGray, maxLines = 1)
                        }
                    }
                    if (social != null) IconButton(onClick = { panel = "Votes & polls" }) {
                        Icon(SfIcons.GraphicEq, "Votes and polls", Modifier.size(20.dp),
                            tint = if (social?.question.isNullOrBlank()) Color.White else accent)
                    }
                    IconButton(onClick = { panel = "Chat settings" }) { Icon(SfIcons.Settings, "Chat settings", Modifier.size(19.dp)) }
                    IconButton(onClick = dismiss) { Icon(SfIcons.Close, "Close chat", Modifier.size(18.dp)) }
                }
                if (panel.isNotEmpty()) {
                    PartySheetFrame(onDismissRequest = { panel = "" }, accent = accent, title = { Text(panel) },
                        confirmButton = { TextButton(onClick = { panel = "" }) { Text("Done") } },
                        text = {
                            Column(Modifier.verticalScroll(rememberScrollState())) {
                                if (panel == "Votes & polls") {
                                    social?.let { VotePanel(state, room, it, reduced) }
                                } else if (panel == "Listeners") {
                                    state.members.forEach { person ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            val canChat = directory?.keys?.containsKey(person.memberId) == true && person.memberId != me && social?.privateChat == true && person.memberId !in muted
                                            val openThread: () -> Unit = {
                                                panel = ""
                                                peer = person.memberId
                                            }
                                            Box(Modifier.combinedClickable(enabled = canChat, onClick = openThread, onLongClick = openThread)) {
                                                ListenerFace(person, social, accent, 38.dp, reduced)
                                            }
                                            Column(Modifier.weight(1f).padding(8.dp)) {
                                                Text(person.displayName, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                Text((if (person.isHost) "♛ Host · " else "") +
                                                    if (!person.connected) "Reconnecting" else social?.presence?.get(person.memberId) ?: "Online", fontSize = 12.sp)
                                                if (canChat) {
                                                    val count = direct.entries.count { it.by == person.memberId && it.id in direct.unreadIds }
                                                    TextButton(onClick = openThread) {
                                                        Text("Chat")
                                                        if (count > 0) Badge(Modifier.padding(start = 5.dp)) { Text(count.toString()) }
                                                    }
                                                }
                                            }
                                            if (person.memberId != me) TextButton(onClick = {
                                                room.toggleMute(person.memberId)
                                                if (reply?.by == person.memberId) reply = null
                                                typing = null
                                                notice = null
                                            }) { Text(if (person.memberId in muted) "Unmute" else "Mute") }
                                        }
                                    }
                                    Text("Muting hides their messages and reactions for you in this room.", fontSize = 12.sp)
                                } else {
                                    directory?.let { keys ->
                                        Text("Room safety code · ${keys.keys.size} chat devices")
                                        Text(keys.safetyCode, fontSize = 14.sp)
                                        Text("Compare this code with everyone outside Sonora before sharing sensitive messages. Check again when the group changes.", fontSize = 12.sp)
                                    }
                                    social?.let { PartyOptions(room, it, state.you?.isHost == true, live) }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Ambient motion", Modifier.weight(1f))
                                        Switch(ambient && !reduced, enabled = !reduced, onCheckedChange = {
                                            ambient = it
                                            prefs.edit().putBoolean("ambient", it).apply()
                                        })
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Flying reactions", Modifier.weight(1f))
                                        Switch(animateReactions && !reduced, enabled = !reduced, onCheckedChange = {
                                            animateReactions = it
                                            prefs.edit().putBoolean("reactions", it).apply()
                                        })
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Vibrate on messages", Modifier.weight(1f))
                                        Switch(feedback, onCheckedChange = {
                                            feedback = it
                                            prefs.edit().putBoolean("feedback", it).apply()
                                        })
                                    }
                                    Text("Swipe right to reply. Hold a message for more actions. Tap the music note to share a moment.")
                                }
                            }
                        })
                }
                history.entries.find { it.id == social?.pin && it.by !in muted }?.let { pinned ->
                    Text("Pinned · " + pinned.text.ifBlank { pinned.title }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = accent, modifier = Modifier.clickable {
                            val index = history.entries.asReversed().filterNot { it.by in muted }.indexOf(pinned)
                            scope.launch { list.scrollToItem(index + pending.size) }
                        }.padding(vertical = 5.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    typing?.let { sender ->
                        Portrait(sender.name, state.members.find { it.memberId == sender.by }?.avatarUrl, accent, 26.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        when {
                            !live -> "Reconnecting chat…"
                            notice?.kind == "rejected" -> "Couldn’t send. Check the message or try again shortly."
                            notice != null -> "${notice?.name} reacted ${notice?.text}" +
                                (history.entries.find { it.id == notice?.target && it.by !in muted }?.let { " to " + it.text.ifBlank { it.title } } ?: "")
                            typing != null -> "${typing?.name} is typing" + ".".repeat(dots)
                            !social?.question.isNullOrBlank() -> "Vote · " + social?.question
                            track != null -> "♫  ${track.title}" + track.artist.takeIf { it.isNotBlank() }?.let { "  ·  $it" }.orEmpty()
                            else -> "Only people in this room can see the chat"
                        }, modifier = Modifier.fillMaxWidth().clickable(enabled = !social?.question.isNullOrBlank()) { panel = "Votes & polls" }.padding(vertical = 8.dp)
                            .background(accent.copy(alpha = .08f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        color = accent, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(), state = list, reverseLayout = true,
                        contentPadding = PaddingValues(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val entries = history.entries.asReversed().filterNot { it.by in muted }
                        itemsIndexed(pending.asReversed(), key = { _, item -> item.id }) { _, item ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.text.ifBlank { item.title }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(if (item.id in failed) "Unconfirmed" else "Sending…", fontSize = 12.sp, color = accent)
                                }
                                if (item.id in failed) {
                                    TextButton(enabled = live, onClick = {
                                        ListenTogether.whisper(room, item.kind, item.text, item.target, item.trackId,
                                            item.title, item.artist, retryId = item.id, recipient = item.recipient)
                                    }) { Text("Retry") }
                                    TextButton(onClick = { room.discard(item.id) }) { Text("Dismiss") }
                                }
                            }
                        }
                        if (entries.isEmpty() && pending.isEmpty()) item {
                            Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                ChatGlyph(accent)
                                Text("What’s on your mind?", Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
                                Text("Send a reaction or share a lyric.", color = Color.LightGray, fontSize = 13.sp)
                            }
                        }
                        itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                            if (entry.id == firstUnread) Text("New messages", color = accent, fontSize = 12.sp)
                            val previous = entries.getOrNull(index + 1)
                            if (entry.sentAt > 0) {
                                val day = remember(entry.sentAt, previous?.sentAt) {
                                    val format = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
                                    val label = format.format(java.util.Date(entry.sentAt))
                                    label.takeIf { previous == null || format.format(java.util.Date(previous.sentAt)) != label }
                                }
                                if (day != null) Text(day, color = Color.LightGray, fontSize = 11.sp,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                            }
                            val newSong = entry.playing.isNotBlank() && previous?.playing != entry.playing
                            val grouped = previous != null && !newSong && previous.by == entry.by &&
                                entry.sentAt - previous.sentAt in 0L..120000L
                            if (newSong) Text("♫  " + entry.song, color = accent, fontSize = 12.sp,
                                modifier = Modifier.padding(bottom = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            WhisperBubble(entry, entries.find { it.id == entry.target }, state, room, accent,
                                grouped, muted, social, { id -> peer = id }, !reduced && entry.id !in initialIds && index == 0) { reply = entry }
                        }
                        item { Text("Whispers are end-to-end encrypted. New listeners can only read messages sent after they join. Compare safety codes in Chat settings.", color = Color.Gray, fontSize = 12.sp) }
                    }
                    if (!atBottom) FilledTonalButton(modifier = Modifier.align(Alignment.BottomCenter),
                        onClick = { scope.launch { if (reduced) list.scrollToItem(0) else list.animateScrollToItem(0) } }) {
                        Text(if (history.unread > 0) "↓  ${history.unread} new" else "↓  Latest")
                    }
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
                            } else notice = Whisper("failed", "rejected")
                        },
                    ) { Icon(SfIcons.Upload, "Send", tint = if (live && draft.isNotBlank()) Color.Black else Color.Gray) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WhisperBubble(
    entry: Whisper, parent: Whisper?, state: ListenTogether.State, room: WhisperRoom, accent: Color,
    grouped: Boolean, muted: Set<String>, social: PartySocial?, openDirect: (String) -> Unit, animate: Boolean, reply: () -> Unit,
) {
    val mine = entry.by == state.you?.memberId
    val member = state.members.find { it.memberId == entry.by }
    val photo = member?.avatarUrl?.takeIf { it.isNotBlank() } ?: entry.avatarUrl
    val clipboard = LocalClipboardManager.current
    var actions by remember(entry.id) { mutableStateOf(false) }
    val live = state.canMessage
    val entrance = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { if (animate) entrance.animateTo(1f, tween(180)) }
    val reduced = rememberMixtapeReduceMotion()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var drag by remember { mutableFloatStateOf(0f) }
    val offset by animateFloatAsState(drag, if (drag > 0f || reduced) tween(0) else spring(dampingRatio = .78f), label = "reply")
    Row(
        Modifier.fillMaxWidth().graphicsLayer {
            alpha = entrance.value
            translationY = (1f - entrance.value) * 8.dp.toPx()
            translationX = if (reduced) 0f else offset
        }.pointerInput(entry.id, reduced) {
            val threshold = 52.dp.toPx()
            detectHorizontalDragGestures(
                onDragCancel = { drag = 0f },
                onDragEnd = {
                    if (drag >= threshold) {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        reply()
                    }
                    drag = 0f
                },
            ) { _, delta -> drag = (drag + delta).coerceIn(0f, threshold * 1.2f) }
        },
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
    ) {
        if (!mine) {
            if (!grouped) {
                Box(Modifier.combinedClickable(enabled = member != null && social?.privateChat == true,
                    onClick = { openDirect(entry.by) }, onLongClick = { openDirect(entry.by) })) {
                    Portrait(entry.name, photo, accent)
                }
            } else Spacer(Modifier.width(36.dp))
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f, fill = false).widthIn(max = 280.dp)
            .clip(RoundedCornerShape(18.dp, 18.dp, if (mine) 5.dp else 18.dp, if (mine) 18.dp else 5.dp))
            .background(if (mine) lerp(glass, accent, .22f) else Color.White.copy(alpha = .08f))
            .combinedClickable(onClick = { actions = !actions }, onLongClick = { actions = true },
                onDoubleClick = { if (live) ListenTogether.whisper(room, "reaction", "❤️", entry.id) })
            .padding(horizontal = 12.dp, vertical = 7.dp)) {
            if (!grouped) Text((if (member?.isHost ?: entry.host) "♛  " else "") + if (mine) "You" else entry.name,
                color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (entry.target.isNotBlank()) Text("↪ " + (parent?.let { it.name + " · " + it.text.ifBlank { it.title } } ?: "Earlier message"),
                color = Color.LightGray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (entry.dedicatee.isNotBlank()) Text("♥  Dedicated to " +
                if (entry.recipient == state.you?.memberId) "you" else entry.dedicatee, color = accent)
            if (entry.kind == "request" || entry.position >= 0) MusicCard(entry, accent)
            if (entry.kind == "request") {
                if (!state.controlsLocked) {
                    val queued = state.queue.items.any { it.videoId == entry.trackId }
                    TextButton(enabled = live && !queued, onClick = {
                        val latest = ListenTogether.state.value
                        if (latest.whispers === room && latest.canSyncPlayback && !latest.controlsLocked &&
                            latest.queue.items.none { it.videoId == entry.trackId }) {
                            ListenTogether.queueAdd(listOf(PartyTrack(entry.trackId, entry.title, entry.artist)))
                        }
                    }) { Text(if (queued) "In queue" else "+ Add to queue", color = accent) }
                }
            } else Text(if (entry.kind == "lyric") "“${entry.text}”" else entry.text, color = Color.White)
            val counts = entry.reactions.filterKeys { it !in muted }.values.groupingBy { it }.eachCount()
            if (counts.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState())) {
                counts.forEach { (symbol, count) ->
                    Text("$symbol $count", fontSize = 13.sp, modifier = Modifier.padding(end = 4.dp, top = 4.dp)
                        .background(if (entry.reactions[state.you?.memberId.orEmpty()] == symbol) accent.copy(alpha = .24f)
                            else Color.Black.copy(alpha = .2f), CircleShape)
                        .clickable(enabled = live) { ListenTogether.whisper(room, "reaction", symbol, entry.id) }
                        .padding(6.dp))
                }
            }
            MessageTime(entry, mine, animate)
            DropdownMenu(expanded = actions, onDismissRequest = { actions = false },
                modifier = Modifier.width(282.dp), shape = RoundedCornerShape(22.dp),
                containerColor = lerp(glass, accent, .1f)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    reactions.forEach { symbol ->
                        Text(symbol, Modifier.clickable(enabled = live) {
                            ListenTogether.whisper(room, "reaction", symbol, entry.id)
                            actions = false
                        }.padding(horizontal = 5.dp, vertical = 10.dp), fontSize = 18.sp)
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { reply(); actions = false }) { Text("Reply", color = accent) }
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(entry.text.ifBlank { entry.title }))
                        actions = false
                    }) { Text("Copy", color = accent) }
                    if (social != null && state.you?.isHost == true) TextButton(enabled = live, onClick = {
                        ListenTogether.social(room, "pin", if (social.pin == entry.id) "" else entry.id)
                        actions = false
                    }) { Text(if (social.pin == entry.id) "Unpin" else "Pin", color = accent) }
                    if (mine || state.you?.isHost == true) TextButton(
                        enabled = live, onClick = { ListenTogether.whisper(room, "delete", target = entry.id) },
                    ) { Text("Remove", color = Color(0xFFFFA69F)) }
                }
            }
        }
        if (mine) {
            Spacer(Modifier.width(8.dp))
            if (!grouped) Portrait(entry.name, photo, accent) else Spacer(Modifier.width(36.dp))
        }
    }
}

@Composable
internal fun ColumnScope.MessageTime(entry: Whisper, mine: Boolean, animate: Boolean) {
    if (entry.sentAt <= 0) return
    val time = remember(entry.sentAt) {
        java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(entry.sentAt))
    }
    Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        Text(time, fontSize = 10.sp, color = Color.LightGray)
        if (mine) {
            val tick = remember { Animatable(if (animate) 0f else 1f) }
            LaunchedEffect(Unit) { if (animate) tick.animateTo(1f, spring(dampingRatio = .76f)) }
            Text("  ✓ Sent", Modifier.graphicsLayer { alpha = tick.value; scaleX = tick.value; scaleY = tick.value },
                fontSize = 10.sp, color = Color.LightGray)
        }
    }
}
