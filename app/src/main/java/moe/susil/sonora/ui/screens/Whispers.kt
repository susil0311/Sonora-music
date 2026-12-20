package moe.susil.sonora.ui.screens

import androidx.compose.ui.res.stringResource
import moe.susil.sonora.R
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
import androidx.compose.ui.graphics.Brush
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
private val glass: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh

@Composable
internal fun WhispersEntry(state: ListenTogether.State, player: Boolean = false, invite: (() -> Unit)? = null) {
    val room = state.whispers ?: return
    val history by room.history.collectAsStateWithLifecycle()
    var open by remember(room) { mutableStateOf(false) }
    val direct by room.direct.collectAsStateWithLifecycle()
    val unread = history.unread + direct.unread
    val colors = MaterialTheme.colorScheme
    val art = rememberArtworkPalette(state.playback.track?.thumbnailUrl).accent
    val target = lerp(colors.primary, art, .22f)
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
            if (!open) RoomPeek(room, state.you?.memberId, accent, reduced) { open = true }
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
        val muted by room.muted.collectAsStateWithLifecycle()
        val last = history.entries.lastOrNull { it.by !in muted }
        if (last != null) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(lerp(colors.surfaceContainer, accent, .06f))
                .clickable { open = true }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Portrait(last.name, last.avatarUrl, accent, 32.dp)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(last.name, style = MaterialTheme.typography.labelMedium, color = accent, maxLines = 1)
                    Text(last.text.ifBlank { last.title }, style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (history.unread > 0) Badge { Text(history.unread.toString()) }
            }
        }
    }
    if (open) {
        WhisperSheet(state, room, history, accent) { open = false }
    }
}

@Composable
internal fun Portrait(name: String, url: String?, accent: Color, size: Dp = 36.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(lerp(glass, accent, .18f))
        .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape), contentAlignment = Alignment.Center) {
        Text(name.trim().split(' ').filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.take(1) }.uppercase().ifBlank { "?" },
            color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
        if (url != null && url.startsWith("https://", true)) ListenTogetherAvatar(url, size)
    }
}

@Composable
private fun MusicCard(entry: Whisper, accent: Color, canPlay: Boolean, onPlay: () -> Unit, compact: Boolean = false) {
    val seconds = entry.position / 1000
    val cover = entry.cover?.takeIf { it.startsWith("https://", true) }
        ?: entry.trackId.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }?.let { "https://i.ytimg.com/vi/$it/mqdefault.jpg" }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)
        .background(Brush.horizontalGradient(listOf(accent.copy(alpha = .12f), MaterialTheme.colorScheme.surfaceContainer)),
            RoundedCornerShape(14.dp)).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (!compact) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(9.dp)).background(glass), contentAlignment = Alignment.Center) {
                Icon(SfIcons.MusicNote, null, tint = accent)
                if (cover != null) AsyncImage(model = cover, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(when (entry.kind) {
                "request" -> "Song request"
                "lyric" -> "Shared lyric"
                else -> "Shared moment"
            } + if (entry.position >= 0) " · ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}" else "",
                color = accent, fontSize = 11.sp)
            if (!compact) Text(entry.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!compact && entry.artist.isNotBlank()) Text(entry.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (canPlay) IconButton(onClick = onPlay) {
            Icon(SfIcons.Play, "Play this moment for everyone",
                Modifier.size(34.dp).background(accent, CircleShape).padding(8.dp), tint = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun ReplyQuote(parent: Whisper?, accent: Color, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = .6f))
        .height(IntrinsicSize.Min)) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(accent))
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(parent?.name ?: "Earlier message", color = accent, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (parent != null) Text(parent.text.ifBlank { parent.title }, maxLines = 2,
                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TimelineLabel(label: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = color.copy(alpha = .16f))
        Text(label, Modifier.widthIn(max = 216.dp).padding(horizontal = 10.dp), color = color,
            fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        HorizontalDivider(Modifier.weight(1f), color = color.copy(alpha = .16f))
    }
}

@Composable
internal fun ChatGlyph(color: Color) {
    val cutout = glass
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
            drawLine(cutout, Offset(x, (10 - height) * unit), Offset(x, (10 + height) * unit),
                1.6f * unit, androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

@Composable
internal fun ArtworkReactions(room: WhisperRoom) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("whispers", 0) }
    var enabled by remember(prefs) { mutableStateOf(prefs.getBoolean("reactions", true)) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == "reactions") enabled = p.getBoolean("reactions", true)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    if (enabled && !rememberMixtapeReduceMotion()) {
        ReactionFlight(room, emptyList(), MaterialTheme.colorScheme.primary, artwork = true)
    }
}

@Composable
private fun ReactionFlight(room: WhisperRoom, faces: List<String>, accent: Color, artwork: Boolean = false) {
    val visible = remember(room) { mutableStateListOf<Whisper>() }
    LaunchedEffect(room, artwork) {
        room.events.collect { event ->
            if (event.by in room.muted.value || visible.any { it.id == event.id }) return@collect
            if (artwork && (event.target.isNotBlank() || event.text !in reactions)) return@collect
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
                if (!artwork && slot < 0) Box(Modifier.graphicsLayer {
                    alpha = ((1f - progress.value) * 4f).coerceAtMost(1f)
                }) { Portrait(item.name, item.avatarUrl, accent, 28.dp) }
                repeat(if (item.burst) 3 else 1) { n ->
                    Text(item.text, fontSize = 21.sp, maxLines = 1, modifier = Modifier.graphicsLayer {
                        val t = progress.value
                        val spread = if (item.burst) n - 1 else 0
                        translationY = if (artwork) (-115f * t).dp.toPx()
                            else (t * 95f - sin(t * 3.14159f) * 12f).dp.toPx()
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
    val outbox by room.pending.collectAsStateWithLifecycle()
    val pending = outbox.filterNot { it.kind == "direct" }
    var inbox by remember(room) { mutableStateOf(false) }
    val failed by room.failed.collectAsStateWithLifecycle()
    var replay by remember(room) { mutableStateOf<Whisper?>(null) }
    var panel by remember { mutableStateOf("") }
    val online = state.members.filter { it.connected }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val directory by room.crypto.roster.collectAsStateWithLifecycle()
    val social by room.social.collectAsStateWithLifecycle()
    val direct by room.direct.collectAsStateWithLifecycle()
    var peer by remember(room) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val typingFocus = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    val atBottom by remember { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0 } }
    val firstUnread = remember(room) { history.entries.firstOrNull { it.id in history.unreadIds }?.id }
    val initialIds = remember(room) { history.entries.map { it.id }.toSet() }
    var draft by remember(room) { mutableStateOf(room.draft()) }
    var reply by remember(room) { mutableStateOf<Whisper?>(null) }
    var stamp by remember(track?.videoId) { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("whispers", 0) }
    var previews by remember { mutableStateOf(prefs.getBoolean("previews", false)) }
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
    LaunchedEffect(atBottom, history.unread, peer, panel, inbox) {
        if (atBottom && peer == null && panel.isEmpty() && !inbox) room.markRead()
    }
    LaunchedEffect(social?.privateChat, state.members) {
        if (social?.privateChat != true) inbox = false
        if (social?.privateChat != true || state.members.none { it.memberId == peer }) peer = null
    }
    LaunchedEffect(history.entries.lastOrNull()?.id, peer, inbox) {
        if (inbox || peer != null) return@LaunchedEffect
        if (history.entries.isNotEmpty() && (atBottom || history.entries.last().by == me)) {
            if (reduced) list.scrollToItem(0) else list.animateScrollToItem(0)
        }
    }
    ModalBottomSheet(
        onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = null,
    ) {
        replay?.let { moment ->
            AlertDialog(
                onDismissRequest = { replay = null },
                title = { Text("Play for everyone?") },
                text = { Text("This will move the room to the shared moment in “${moment.title}”.") },
                confirmButton = {
                    TextButton(enabled = state.canSyncPlayback && !state.controlsLocked, onClick = {
                        val current = ListenTogether.state.value
                        if (current.whispers === room && current.canSyncPlayback && !current.controlsLocked) {
                            val trackId = moment.trackId
                            if (current.playback.track?.videoId == trackId) {
                                ListenTogether.play(moment.position)
                            } else {
                                val song = current.queue.items.firstOrNull { it.videoId == trackId }
                                    ?: PartyTrack(trackId, moment.title, moment.artist, moment.cover)
                                ListenTogether.setTrack(song, moment.position)
                            }
                        }
                        replay = null
                    }) { Text("Play for room") }
                },
                dismissButton = { TextButton(onClick = { replay = null }) { Text("Cancel") } },
            )
        }
        Box(Modifier.fillMaxWidth().fillMaxHeight(.88f)) thread@ {
            PartyBackdrop(accent, ambient, reduced)
            val other = state.members.find { it.memberId == peer }
            if (social?.privateChat == true && other != null) {
                key(other.memberId, social?.generation) { PrivateThread(room, state, other, accent) { peer = null } }
                return@thread
            }
            Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 12.dp)) chatContent@ {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(34.dp, 4.dp).background(MaterialTheme.colorScheme.outlineVariant, CircleShape))
                Row(Modifier.fillMaxWidth().zIndex(1f).padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
                            Text("Whispers", fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (live) {
                                    Box(Modifier.size(6.dp).background(Color(0xFFA0E8C4), CircleShape))
                                    Spacer(Modifier.width(5.dp))
                                }
                                Text(if (direct.unread > 0) "${direct.unread} private" else if (live) "${online.size} online" else "Reconnecting chat…",
                                    fontSize = 11.sp, color = if (live) accent else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                    if (social != null) IconButton(onClick = { panel = "Votes & polls" }) {
                        Icon(SfIcons.GraphicEq, "Votes and polls", Modifier.size(20.dp),
                            tint = if (social?.question.isNullOrBlank()) MaterialTheme.colorScheme.onSurface else accent)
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
                                        Text("New listeners can only read messages sent after they join.", fontSize = 13.sp)
                                        Text("Room safety code · ${keys.keys.size} chat devices")
                                        Text(keys.safetyCode, fontSize = 14.sp)
                                        Text("Compare this code with everyone outside Sonora before sharing sensitive messages. Check again when the group changes.", fontSize = 12.sp)
                                    }
                                    social?.let { PartyOptions(room, it, state.you?.isHost == true, live, state.local) }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.chat_preview), Modifier.weight(1f))
                                        Switch(previews, onCheckedChange = {
                                            previews = it
                                            prefs.edit().putBoolean("previews", it).apply()
                                        })
                                    }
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
                if (social?.privateChat == true && (!typingFocus || inbox)) {
                    ChatTabs(inbox, history.unread, direct.unread, accent, reduced) { inbox = it }
                    if (inbox) {
                        androidx.activity.compose.BackHandler(enabled = panel.isEmpty()) { inbox = false }
                        ConversationList(state, room, direct, outbox, muted, accent, reduced) { peer = it }
                        return@chatContent
                    }
                }
                history.entries.find { it.id == social?.pin && it.by !in muted }?.let { pinned ->
                    Text("Pinned · " + pinned.text.ifBlank { pinned.title }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = accent, modifier = Modifier.clickable {
                            val index = history.entries.asReversed().filterNot { it.by in muted }.indexOf(pinned)
                            scope.launch { list.scrollToItem(index + pending.size) }
                        }.padding(vertical = 5.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (track != null && typing == null && notice == null && live && social?.question.isNullOrBlank()) {
                        PartyCover(track, Modifier.size(34.dp))
                        Spacer(Modifier.width(6.dp))
                    }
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
                        }, modifier = Modifier.fillMaxWidth().clickable(enabled = !social?.question.isNullOrBlank()) { panel = "Votes & polls" }.padding(vertical = 4.dp)
                            .background(accent.copy(alpha = .08f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        color = accent, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!typingFocus) Row(
                    Modifier.align(Alignment.CenterHorizontally).clip(CircleShape)
                        .clickable { panel = "Chat settings" }.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(SfIcons.Lock, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.chat_encrypted), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(), state = list, reverseLayout = true,
                        contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.Bottom),
                    ) {
                        val entries = history.entries.asReversed().filterNot { it.by in muted }
                        itemsIndexed(pending.asReversed(), key = { _, item -> item.id }) { _, item ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.text.ifBlank { item.title }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(stringResource(if (item.id in failed) R.string.chat_failed else R.string.chat_sending), fontSize = 12.sp, color = accent)
                                }
                                if (item.id in failed) {
                                    TextButton(enabled = live, onClick = {
                                        ListenTogether.whisper(room, item.kind, item.text, item.target, item.trackId,
                                            item.title, item.artist, retryId = item.id, recipient = item.recipient)
                                    }) { Text(stringResource(R.string.chat_retry)) }
                                    TextButton(onClick = { room.discard(item.id) }) { Text(stringResource(R.string.chat_dismiss)) }
                                }
                            }
                        }
                        if (entries.isEmpty() && pending.isEmpty()) item {
                            Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                ChatGlyph(accent)
                                Text("What’s on your mind?", Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
                                Text("Send a reaction or share a lyric.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                            }
                        }
                        itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                            val previous = entries.getOrNull(index + 1)
                            val day = remember(entry.sentAt, previous?.sentAt) {
                                if (entry.sentAt <= 0) null else {
                                    val format = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
                                    val label = format.format(java.util.Date(entry.sentAt))
                                    label.takeIf { previous == null || format.format(java.util.Date(previous.sentAt)) != label }
                                }
                            }
                            val newSong = entry.playing.isNotBlank() && previous?.playing != entry.playing
                            val grouped = previous != null && !newSong && day == null && previous.by == entry.by &&
                                entry.id != firstUnread && entry.sentAt - previous.sentAt in 0L..120000L
                            // Reverse the message list, keeping labels above their message.
                            Column(Modifier.fillMaxWidth().padding(top = if (grouped) 0.dp else 5.dp)) {
                                if (day != null) TimelineLabel(day, MaterialTheme.colorScheme.onSurfaceVariant)
                                if (newSong && entry.song.isNotBlank()) TimelineLabel("♫  " + entry.song, accent)
                                if (entry.id == firstUnread) TimelineLabel("New messages", accent)
                                WhisperBubble(entry, entries.find { it.id == entry.target }, state, room, accent,
                                    grouped, grouped && entry.kind == "lyric" && previous?.kind == "lyric" &&
                                        entry.trackId.isNotBlank() && previous.trackId == entry.trackId,
                                    muted, social, { id -> peer = id }, !reduced && entry.id !in initialIds && index == 0,
                                    onReplay = { replay = entry }, reply = { reply = entry })
                            }
                        }
                    }
                    if (!atBottom) FilledTonalButton(modifier = Modifier.align(Alignment.BottomCenter),
                        onClick = { scope.launch { if (reduced) list.scrollToItem(0) else list.animateScrollToItem(0) } }) {
                        Text(if (history.unread > 0) "↓  ${history.unread} new" else "↓  Latest")
                    }
                }
                Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(
                    listOf(Color.Transparent, accent.copy(alpha = .055f))), RoundedCornerShape(22.dp))) {
                    HorizontalDivider(color = accent.copy(alpha = .12f))
                    reply?.let { selected ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ReplyQuote(selected, accent, Modifier.weight(1f).padding(top = 6.dp))
                            IconButton(onClick = { reply = null }) { Icon(SfIcons.Close, "Cancel reply", Modifier.size(16.dp)) }
                        }
                    }
                    if (!typingFocus) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.SpaceEvenly) {
                        reactions.forEach { symbol ->
                            fun react(burst: Boolean) {
                                if (ListenTogether.whisper(room, "reaction", symbol, reply?.id.orEmpty(), burst = burst)) reply = null
                            }
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).combinedClickable(
                                    enabled = live, onClick = { react(false) }, onLongClick = { react(true) },
                                ), contentAlignment = Alignment.Center,
                            ) {
                                if (symbol == "🎶") Icon(SfIcons.MusicNote, "Music notes", Modifier.size(22.dp), tint = accent)
                                else Text(symbol, fontSize = 19.sp)
                            }
                        }
                    }
                    val count = draft.codePointCount(0, draft.length)
                    if (count >= 240) Text("$count / 280", Modifier.align(Alignment.End),
                        style = MaterialTheme.typography.labelSmall, color = accent)
                    val canSend = live && draft.isNotBlank()
                    val sendTint by animateColorAsState(if (canSend) accent else lerp(glass, accent, .13f),
                        tween(if (reduced) 0 else 160), label = "sendTint")
                    Row(Modifier.navigationBarsPadding().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.text.BasicTextField(
                            value = draft,
                            onValueChange = { value ->
                                if (value.codePointCount(0, value.length) <= 280) {
                                    draft = value
                                    room.saveDraft("", value)
                                }
                                val now = SystemClock.elapsedRealtime()
                                if (value.isNotBlank() && now - lastTyped > 2000) {
                                    ListenTogether.whisper(room, "typing")
                                    lastTyped = now
                                }
                            },
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(glass),
                            maxLines = 3,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                            decorationBox = { inner ->
                                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                        if (draft.isEmpty()) Text(if (stamp) "At this moment…" else stringResource(R.string.chat_message),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                                        inner()
                                    }
                                    if (track != null) IconToggleButton(checked = stamp, onCheckedChange = { stamp = it }) {
                                        Icon(SfIcons.MusicNote, "Include song and timestamp", Modifier.size(19.dp),
                                            tint = if (stamp) accent else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            enabled = canSend,
                            modifier = Modifier.background(sendTint, CircleShape),
                            onClick = {
                                if (ListenTogether.whisper(room, "message", draft.trim(), reply?.id.orEmpty(), if (stamp) track?.videoId.orEmpty() else "")) {
                                    draft = ""
                                    room.saveDraft("", "")
                                    reply = null
                                } else notice = Whisper("failed", "rejected")
                            },
                        ) { Icon(SfIcons.Upload, "Send", tint = if (canSend) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WhisperBubble(
    entry: Whisper, parent: Whisper?, state: ListenTogether.State, room: WhisperRoom, accent: Color,
    grouped: Boolean, repeatLyric: Boolean, muted: Set<String>, social: PartySocial?, openDirect: (String) -> Unit, animate: Boolean, onReplay: () -> Unit, reply: () -> Unit,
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
        val counts = remember(entry.reactions, muted) {
            entry.reactions.filterKeys { it !in muted }.values.groupingBy { it }.eachCount()
        }
        Column(Modifier.weight(1f, fill = false).widthIn(max = 300.dp),
            horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy((-6).dp)) {
            Column(Modifier.clip(RoundedCornerShape(19.dp, 19.dp, if (mine) 6.dp else 19.dp, if (mine) 19.dp else 6.dp))
                .background(if (mine) lerp(glass, accent, .30f) else glass)
                .combinedClickable(onClick = { actions = !actions }, onLongClick = { actions = true },
                    onDoubleClick = { if (live) ListenTogether.whisper(room, "reaction", "❤️", entry.id) })
                .padding(horizontal = 13.dp, vertical = 8.dp)) {
                if (!mine && !grouped) Text((if (member?.isHost ?: entry.host) "♛  " else "") + entry.name,
                    color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (entry.target.isNotBlank()) ReplyQuote(parent, accent, Modifier.padding(vertical = 4.dp))
                if (entry.dedicatee.isNotBlank()) Text("♥  Dedicated to " +
                    if (entry.recipient == state.you?.memberId) "you" else entry.dedicatee, color = accent)
                if (entry.kind == "request" || entry.position >= 0) MusicCard(entry, accent,
                    entry.position >= 0 && entry.trackId.isNotBlank() && state.canSyncPlayback && !state.controlsLocked,
                    onReplay, compact = repeatLyric)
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
                } else if (entry.kind == "lyric") {
                    val quote = remember(entry.text) { entry.text.replace(" / ", "\n") }
                    Box(Modifier.padding(vertical = 4.dp)) {
                        Box(Modifier.matchParentSize()) {
                            Spacer(Modifier.width(2.dp).fillMaxHeight().background(accent.copy(alpha = .7f), CircleShape))
                        }
                        Text(quote, Modifier.padding(start = 10.dp), color = MaterialTheme.colorScheme.onSurface, lineHeight = 23.sp)
                    }
                } else Text(entry.text, color = MaterialTheme.colorScheme.onSurface)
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
            if (counts.isNotEmpty()) Row(Modifier.padding(horizontal = 6.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                counts.forEach { (symbol, count) ->
                    val selected = entry.reactions[state.you?.memberId.orEmpty()] == symbol
                    Text(if (count == 1) symbol else "$symbol $count", fontSize = 12.sp,
                        modifier = Modifier.clip(CircleShape)
                            .background(if (selected) lerp(glass, accent, .28f) else glass)
                            .border(1.dp, if (selected) accent.copy(alpha = .6f) else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .clickable(enabled = live) { ListenTogether.whisper(room, "reaction", symbol, entry.id) }
                            .padding(horizontal = 7.dp, vertical = 3.dp))
                }
            }
        }
    }
}

@Composable
internal fun ColumnScope.MessageTime(entry: Whisper, mine: Boolean, animate: Boolean, delivered: Boolean = false) {
    if (entry.sentAt <= 0) return
    val time = remember(entry.sentAt) {
        java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(entry.sentAt))
    }
    Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        Text(time, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (mine) {
            val tick = remember { Animatable(if (animate) 0f else 1f) }
            LaunchedEffect(Unit) { if (animate) tick.animateTo(1f, spring(dampingRatio = .76f)) }
            val status = stringResource(if (delivered) R.string.chat_delivered else R.string.chat_sent)
            Text(if (delivered) "  ✓✓" else "  ✓", Modifier.semantics { contentDescription = status }.graphicsLayer { alpha = tick.value; scaleX = tick.value; scaleY = tick.value },
                fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// Only live public messages reach this flow. Never preview a DM or replayed history.
@Composable
private fun RoomPeek(room: WhisperRoom, me: String?, accent: Color, reduced: Boolean, open: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("whispers", 0) }
    var preview by remember(room) { mutableStateOf<Whisper?>(null) }
    val muted by room.muted.collectAsStateWithLifecycle()
    LaunchedEffect(room, me) {
        room.events.collect { event ->
            if (event.kind == "message" && event.by != me && prefs.getBoolean("previews", false)) {
                preview = event
            }
            if (event.kind == "delete" && event.target == preview?.id) preview = null
        }
    }
    val message = preview ?: return
    LaunchedEffect(message.id) {
        delay(3200)
        preview = null
    }
    if (message.by in muted) return
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.ui.window.Popup(
        alignment = Alignment.BottomCenter,
        offset = androidx.compose.ui.unit.IntOffset(0, with(density) { (-60).dp.roundToPx() }),
        onDismissRequest = { preview = null },
    ) {
        val entrance = remember { Animatable(if (reduced) 1f else 0f) }
        LaunchedEffect(Unit) { if (!reduced) entrance.animateTo(1f, tween(180)) }
        Surface(Modifier.widthIn(max = 280.dp).graphicsLayer {
            alpha = entrance.value
            translationY = (1f - entrance.value) * 8.dp.toPx()
        }, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 5.dp) {
            Row(Modifier.clickable(onClick = open).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Portrait(message.name, message.avatarUrl, accent, 32.dp)
                Column(Modifier.padding(start = 10.dp)) {
                    Text(message.name, color = accent, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    Text(message.text, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
