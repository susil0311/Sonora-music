package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.haptics.Haptic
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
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
import moe.susil.sonora.ui.theme.rememberArtworkAccent
import moe.susil.sonora.ui.theme.MidnightTokens
import kotlin.math.sin

private val reactions = listOf("❤️", "🔥", "😭", "🫶", "✨", "🎶", "😂")
private val glass: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh

@Composable
internal fun WhispersEntry(
    state: ListenTogether.State,
    player: Boolean = false,
    invite: (() -> Unit)? = null,
    roomAccent: Color? = null,
) {
    val room = state.whispers ?: return
    val history by room.history.collectAsStateWithLifecycle()
    var open by remember(room) { mutableStateOf(false) }
    val direct by room.direct.collectAsStateWithLifecycle()
    val unread = history.unread + direct.unread
    val colors = MaterialTheme.colorScheme
    val art = roomAccent ?: rememberArtworkAccent(state.playback.track?.thumbnailUrl)
    val accent = lerp(colors.primary, art, .35f)
    val reduced = rememberMixtapeReduceMotion()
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
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp)
                .clip(RoundedCornerShape(MidnightTokens.cardRadius))
                .background(lerp(colors.surfaceContainer, accent, .06f))
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(MidnightTokens.cardRadius))
                .clickable(role = androidx.compose.ui.semantics.Role.Button) { open = true }
                .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Portrait(last.name, last.avatarUrl, accent, 32.dp)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(last.name, style = MaterialTheme.typography.labelMedium, color = colors.onSurface,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(last.text.ifBlank { last.title }, style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            color = accent, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
        if (url != null && url.startsWith("https://", true)) ListenTogetherAvatar(url, size)
    }
}

// Shared styling for room and private conversations; their protocol stays separate
// from the persistent Whispers inbox on Home.
@Composable
internal fun RoomChatSearch(query: String, change: (String) -> Unit, close: (() -> Unit)?, placeholder: String = "Search messages") {
    OutlinedTextField(value = query, onValueChange = change,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), singleLine = true,
        shape = RoundedCornerShape(MidnightTokens.chromeRadius), placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = {
            if (query.isNotEmpty() || close != null) IconButton(onClick = { if (query.isNotEmpty()) change("") else close?.invoke() }) {
                Icon(Icons.Rounded.Close, if (query.isNotEmpty()) "Clear search" else "Close search")
            }
        },
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant))
}

@Composable
internal fun RoomChatComposer(
    draft: String, change: (String) -> Unit, ready: Boolean, accent: Color, placeholder: String,
    toggleExtras: () -> Unit, extrasOpen: Boolean, send: () -> Unit,
    attachment: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val canSend = ready && draft.isNotBlank()
    val count = draft.codePointCount(0, draft.length)
    Column(Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 4.dp)) {
        if (count >= 240) Text("$count / 280", Modifier.align(Alignment.End).padding(end = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (count >= 280) colors.error else colors.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            IconButton(onClick = toggleExtras,
                modifier = Modifier.padding(bottom = 2.dp).size(48.dp).background(
                    if (extrasOpen) lerp(colors.surfaceContainerHigh, accent, .18f) else colors.surfaceContainerHigh, CircleShape)) {
                Icon(if (extrasOpen) Icons.Rounded.Close else Icons.Rounded.EmojiEmotions,
                    if (extrasOpen) "Hide emoji" else "Emoji and reactions",
                    tint = if (extrasOpen) accent else colors.onSurfaceVariant)
            }
            androidx.compose.foundation.text.BasicTextField(value = draft, onValueChange = change, maxLines = 4,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(MidnightTokens.cardRadius)).background(colors.surfaceContainerHigh)
                    .border(1.dp, colors.outlineVariant.copy(alpha = .6f), RoundedCornerShape(MidnightTokens.cardRadius)),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                decorationBox = { inner ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(start = 14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).padding(vertical = 11.dp)) {
                            if (draft.isEmpty()) Text(placeholder, color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            inner()
                        }
                        if (attachment != null) attachment() else Spacer(Modifier.width(12.dp))
                    }
                })
            IconButton(onClick = send, enabled = canSend,
                modifier = Modifier.padding(bottom = 2.dp).size(48.dp)
                    .background(if (canSend) colors.primary else colors.surfaceContainerHigh, CircleShape)) {
                Icon(Icons.Rounded.Send, "Send message", Modifier.size(21.dp),
                    tint = if (canSend) colors.onPrimary else colors.onSurfaceVariant.copy(alpha = .55f))
            }
        }
    }
}

@Composable
internal fun RoomChatLatest(unread: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp)) {
        Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(19.dp))
        Spacer(Modifier.width(4.dp))
        Text(if (unread > 0) "$unread new" else "Latest")
    }
}

@Composable
internal fun RoomChatEmpty(title: String, subtitle: String, accent: Color, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(60.dp).background(lerp(MaterialTheme.colorScheme.surfaceContainerHigh, accent, .10f), CircleShape),
            contentAlignment = Alignment.Center) { ChatGlyph(accent) }
        Text(title, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(subtitle, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

internal fun Whisper.matchesRoomQuery(query: String): Boolean =
    query.isBlank() || listOf(name, text, title, artist, song).any { it.contains(query.trim(), ignoreCase = true) }

@Composable
internal fun roomMessageTime(at: Long): String = remember(at) {
    if (at <= 0) "" else java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(at))
}

@Composable
private fun MusicCard(entry: Whisper, accent: Color, canPlay: Boolean, onPlay: () -> Unit, compact: Boolean = false) {
    val seconds = entry.position / 1000
    val cover = entry.cover?.takeIf { it.startsWith("https://", true) }
        ?: entry.trackId.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }?.let { "https://i.ytimg.com/vi/$it/mqdefault.jpg" }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)
        .background(Brush.horizontalGradient(listOf(accent.copy(alpha = .12f), MaterialTheme.colorScheme.surfaceContainer)),
            RoundedCornerShape(MidnightTokens.fieldRadius)).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (!compact) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(MidnightTokens.thumbnailRadius)).background(glass), contentAlignment = Alignment.Center) {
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
                color = accent, style = MaterialTheme.typography.labelSmall)
            if (!compact) Text(entry.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!compact && entry.artist.isNotBlank()) Text(entry.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (canPlay) IconButton(onClick = onPlay) {
            Icon(SfIcons.Play, "Play this moment for everyone",
                Modifier.size(34.dp).background(accent, CircleShape).padding(8.dp), tint = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun ReplyQuote(parent: Whisper?, accent: Color, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(modifier.clip(RoundedCornerShape(MidnightTokens.thumbnailRadius)).background(MaterialTheme.colorScheme.surface.copy(alpha = .7f))
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .height(IntrinsicSize.Min)) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(accent))
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(parent?.name ?: "Earlier message", color = accent, style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (parent != null) Text(parent.text.ifBlank { parent.title }, maxLines = 2,
                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun TimelineLabel(label: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = color.copy(alpha = .16f))
        Text(label, Modifier.widthIn(max = 216.dp).padding(horizontal = 10.dp), color = color,
            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    var searching by remember(room) { mutableStateOf(false) }
    var query by remember(room) { mutableStateOf("") }
    var jumpTo by remember(room) { mutableStateOf<String?>(null) }
    var highlighted by remember(room) { mutableStateOf<String?>(null) }
    var extras by remember(room) { mutableStateOf(false) }
    var reactionMode by remember(room) { mutableStateOf(true) }
    var headerMenu by remember(room) { mutableStateOf(false) }
    var inbox by remember(room) { mutableStateOf(false) }
    val failed by room.failed.collectAsStateWithLifecycle()
    var replay by remember(room) { mutableStateOf<Whisper?>(null) }
    var panel by remember { mutableStateOf("") }
    val online = state.members.filter { it.connected }
    val haptic = rememberHaptics()
    val directory by room.crypto.roster.collectAsStateWithLifecycle()
    val social by room.social.collectAsStateWithLifecycle()
    val direct by room.direct.collectAsStateWithLifecycle()
    var peer by remember(room) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val visibleHistory = remember(history.entries, muted) { history.entries.asReversed().filterNot { it.by in muted } }
    val entries = remember(visibleHistory, query, searching) {
        if (searching) visibleHistory.filter { it.matchesRoomQuery(query) } else visibleHistory
    }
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
                haptic.play(Haptic.Tick)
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
    LaunchedEffect(atBottom, history.unread, peer, panel, inbox, searching) {
        if (atBottom && peer == null && panel.isEmpty() && !inbox && !searching && jumpTo == null) room.markRead()
    }
    LaunchedEffect(social?.privateChat, state.members, muted) {
        if (social?.privateChat != true) inbox = false
        if (social?.privateChat != true || state.members.none { it.memberId == peer && it.memberId !in muted }) peer = null
    }
    LaunchedEffect(pending.lastOrNull()?.id, inbox, peer, searching) {
        if (pending.isNotEmpty() && !inbox && peer == null && !searching && jumpTo == null) {
            if (reduced) list.scrollToItem(0) else list.animateScrollToItem(0)
        }
    }
    LaunchedEffect(history.entries.lastOrNull()?.id, peer, inbox, searching) {
        if (inbox || peer != null || searching || jumpTo != null) return@LaunchedEffect
        if (history.entries.isNotEmpty() && (atBottom || history.entries.last().by == me)) {
            if (reduced) list.scrollToItem(0) else list.animateScrollToItem(0)
        }
    }
    LaunchedEffect(jumpTo, entries, pending.size, searching, inbox, peer) {
        val target = jumpTo ?: return@LaunchedEffect
        if (searching || inbox || peer != null) return@LaunchedEffect
        val index = entries.indexOfFirst { it.id == target }
        if (index >= 0) {
            if (reduced) list.scrollToItem(index + pending.size)
            else list.animateScrollToItem(index + pending.size)
            highlighted = target
        }
        jumpTo = null
    }
    LaunchedEffect(highlighted) {
        if (highlighted != null) { delay(1800); highlighted = null }
    }
    fun reveal(id: String) {
        if (visibleHistory.any { it.id == id }) {
            query = ""; searching = false; highlighted = null; jumpTo = id
        }
    }
    ModalBottomSheet(
        onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = MidnightTokens.sheetRadius, topEnd = MidnightTokens.sheetRadius), dragHandle = null,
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
        Box(Modifier.fillMaxWidth().fillMaxHeight(.96f)) thread@ {
            PartyBackdrop(accent, ambient, reduced)
            val other = state.members.find { it.memberId == peer }
            if (social?.privateChat == true && other != null && other.memberId !in muted) {
                key(other.memberId, social?.generation) { PrivateThread(room, state, other, accent) { peer = null } }
                return@thread
            }
            Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 14.dp)) chatContent@ {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 9.dp, bottom = 5.dp)
                    .size(34.dp, 4.dp).background(MaterialTheme.colorScheme.outlineVariant, CircleShape))
                Row(Modifier.fillMaxWidth().zIndex(1f).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(MidnightTokens.fieldRadius)).clickable { panel = "Listeners" }
                        .padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        val faces = state.members.take(2)
                        Box(Modifier.zIndex(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy((-12).dp)) {
                                faces.forEach { person -> ListenerFace(person, social, accent, 34.dp, reduced) }
                            }
                            if (live && !reduced && animateReactions && panel.isEmpty()) {
                                Box(Modifier.matchParentSize()) { ReactionFlight(room, faces.map { it.memberId }, accent) }
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Whispers", style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(6.dp).background(if (live) accent else MaterialTheme.colorScheme.outline, CircleShape))
                                Spacer(Modifier.width(5.dp))
                                Text(if (live) online.size.toString() + " online" else "Reconnecting…",
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (!inbox) IconButton(onClick = { searching = !searching; query = "" }) {
                        Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search,
                            if (searching) "Close search" else "Search room messages", Modifier.size(22.dp))
                    }
                    Box {
                        IconButton(onClick = { headerMenu = true }) { Icon(Icons.Rounded.MoreVert, "Chat options") }
                        DropdownMenu(expanded = headerMenu, onDismissRequest = { headerMenu = false }) {
                            DropdownMenuItem(text = { Text("Listeners") }, onClick = { headerMenu = false; panel = "Listeners" })
                            if (social != null) DropdownMenuItem(text = { Text("Votes & polls") },
                                onClick = { headerMenu = false; panel = "Votes & polls" })
                            DropdownMenuItem(text = { Text("Chat settings") }, onClick = { headerMenu = false; panel = "Chat settings" })
                        }
                    }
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
                                                    if (!person.connected) "Reconnecting" else social?.presence?.get(person.memberId) ?: "Online", style = MaterialTheme.typography.bodySmall)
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
                                    Text("Muting hides their messages and reactions for you in this room.", style = MaterialTheme.typography.bodySmall)
                                } else {
                                    directory?.let { keys ->
                                        Text("New listeners can only read messages sent after they join.", style = MaterialTheme.typography.bodySmall)
                                        Text("Room safety code · ${keys.keys.size} chat devices")
                                        Text(keys.safetyCode, style = MaterialTheme.typography.bodyMedium)
                                        Text("Compare this code with everyone outside Sonora before sharing sensitive messages. Check again when the group changes.", style = MaterialTheme.typography.bodySmall)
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
                    ChatTabs(inbox, history.unread, direct.unread, accent, reduced) { inbox = it; searching = false; query = "" }
                    if (inbox) {
                        androidx.activity.compose.BackHandler(enabled = panel.isEmpty()) { inbox = false }
                        ConversationList(state, room, direct, outbox, muted, accent, reduced) { peer = it }
                        return@chatContent
                    }
                }
                androidx.activity.compose.BackHandler(enabled = searching && panel.isEmpty()) {
                    searching = false; query = ""
                }
                if (searching) RoomChatSearch(query, { query = it }, { searching = false; query = "" })
                if (!typingFocus && !searching && track != null) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(MidnightTokens.artworkRadius))
                        .background(lerp(glass, accent, .10f)).padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        PartyCover(track, Modifier.size(42.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(if (state.playback.isPlaying) "Now playing together" else "Current track",
                                color = accent, style = MaterialTheme.typography.labelSmall)
                            Text(track.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconToggleButton(checked = stamp, onCheckedChange = { stamp = it }) {
                            Icon(SfIcons.MusicNote, if (stamp) "Remove shared moment from draft" else "Include this song with your next message",
                                tint = if (stamp) accent else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (!searching && !typingFocus) visibleHistory.find { it.id == social?.pin }?.let { pinned ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(MidnightTokens.fieldRadius))
                        .background(accent.copy(alpha = .08f)).clickable { reveal(pinned.id) }
                        .padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PushPin, null, Modifier.size(17.dp), tint = accent)
                        Column(Modifier.weight(1f).padding(start = 9.dp)) {
                            Text("Pinned message", style = MaterialTheme.typography.labelSmall, color = accent)
                            Text(pinned.text.ifBlank { pinned.title }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (!searching && !typingFocus && !social?.question.isNullOrBlank()) {
                    Text("Vote · " + social?.question, Modifier.fillMaxWidth().clip(RoundedCornerShape(MidnightTokens.thumbnailRadius))
                        .clickable { panel = "Votes & polls" }.padding(8.dp),
                        style = MaterialTheme.typography.labelMedium, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!typingFocus && !searching) Row(
                    Modifier.align(Alignment.CenterHorizontally).clip(CircleShape)
                        .clickable { panel = "Chat settings" }.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(SfIcons.Lock, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.chat_encrypted), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(), state = list, reverseLayout = true,
                        contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.Bottom),
                    ) {
                        itemsIndexed(if (searching) emptyList() else pending.asReversed(), key = { _, item -> item.id }) { _, item ->
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                                Surface(shape = RoundedCornerShape(MidnightTokens.chromeRadius, MidnightTokens.chromeRadius, 6.dp, MidnightTokens.chromeRadius),
                                    color = lerp(glass, accent, .20f), modifier = Modifier.widthIn(max = 300.dp)) {
                                    Text(item.text.ifBlank { item.title }, Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        style = MaterialTheme.typography.bodyLarge)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(stringResource(if (item.id in failed) R.string.chat_failed else R.string.chat_sending),
                                        style = MaterialTheme.typography.labelSmall, color = if (item.id in failed) MaterialTheme.colorScheme.error else accent)
                                    if (item.id in failed) {
                                        TextButton(enabled = live, onClick = {
                                            ListenTogether.whisper(room, item.kind, item.text, item.target, item.trackId,
                                                item.title, item.artist, retryId = item.id, recipient = item.recipient)
                                        }) { Text(stringResource(R.string.chat_retry)) }
                                        TextButton(onClick = { room.discard(item.id) }) { Text(stringResource(R.string.chat_dismiss)) }
                                    }
                                }
                            }
                        }
                        if (entries.isEmpty() && (searching || pending.isEmpty())) item {
                            RoomChatEmpty(if (searching) "No messages found" else "Start the conversation",
                                if (searching) "Search the messages still available in this room." else "Say hello, send a reaction or share a song moment.", accent)
                        }
                        itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                            val previous = if (searching) null else entries.getOrNull(index + 1)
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
                                WhisperBubble(entry, visibleHistory.find { it.id == entry.target }, state, room, accent,
                                    grouped, grouped && entry.kind == "lyric" && previous?.kind == "lyric" &&
                                        entry.trackId.isNotBlank() && previous.trackId == entry.trackId,
                                    muted, social, { id -> peer = id }, !reduced && entry.id !in initialIds && index == 0,
                                    onReplay = { replay = entry }, reply = { reply = entry; searching = false; query = "" },
                                    jumpTo = { reveal(it) }, highlighted = highlighted == entry.id)
                            }
                        }
                    }
                    if (!atBottom && !searching) RoomChatLatest(history.unread, Modifier.align(Alignment.BottomCenter)) {
                        scope.launch { if (reduced) list.scrollToItem(0) else list.animateScrollToItem(0) }
                    }
                }
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 6.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
                    val currentNotice = notice
                    val currentTyping = typing
                    if (!live || currentNotice != null || currentTyping != null) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (currentTyping != null && live && currentNotice == null) {
                                Portrait(currentTyping.name, state.members.find { it.memberId == currentTyping.by }?.avatarUrl, accent, 25.dp)
                                Spacer(Modifier.width(7.dp))
                            }
                            Text(when {
                                !live -> "Reconnecting… Draft kept for this room."
                                currentNotice?.kind == "rejected" -> "Couldn’t send. Try again shortly."
                                currentNotice != null -> currentNotice.name + " reacted " + currentNotice.text
                                else -> currentTyping?.name.orEmpty() + " is typing" + ".".repeat(dots)
                            }, style = MaterialTheme.typography.labelMedium,
                                color = if (currentNotice?.kind == "rejected") MaterialTheme.colorScheme.error else accent,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    reply?.let { selected ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ReplyQuote(selected, accent, Modifier.weight(1f).padding(top = 6.dp)) { reveal(selected.id) }
                            IconButton(onClick = { reply = null }) { Icon(SfIcons.Close, "Cancel reply", Modifier.size(16.dp)) }
                        }
                    }
                    if (stamp && track != null) Row(Modifier.fillMaxWidth().padding(top = 6.dp)
                        .clip(RoundedCornerShape(MidnightTokens.fieldRadius)).background(accent.copy(alpha = .08f)).padding(start = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(SfIcons.MusicNote, null, Modifier.size(16.dp), tint = accent)
                        Text("Sharing · " + track.title, Modifier.weight(1f).padding(start = 7.dp),
                            style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { stamp = false }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Close, "Remove shared moment", Modifier.size(16.dp))
                        }
                    }
                    if (extras) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = reactionMode, onClick = { reactionMode = true }, label = { Text("React") })
                            FilterChip(selected = !reactionMode, onClick = { reactionMode = false }, label = { Text("Emoji") })
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            reactions.forEach { symbol ->
                                fun react(burst: Boolean) {
                                    if (ListenTogether.whisper(room, "reaction", symbol, reply?.id.orEmpty(), burst = burst)) {
                                        haptic.play(Haptic.Tick)
                                        reply = null
                                    }
                                }
                                Box(Modifier.size(48.dp).clip(CircleShape).combinedClickable(
                                    enabled = !reactionMode || live,
                                    onClick = {
                                        if (reactionMode) react(false) else {
                                            val next = draft + symbol
                                            if (next.codePointCount(0, next.length) <= 280) { draft = next; room.saveDraft("", next) }
                                        }
                                    }, onLongClick = { if (reactionMode) react(true) },
                                ), contentAlignment = Alignment.Center) { Text(symbol, fontSize = 21.sp) }
                            }
                        }
                    }
                    val musicAttachment: (@Composable () -> Unit)? = if (track == null) null else ({
                        IconToggleButton(checked = stamp, onCheckedChange = { stamp = it }) {
                            Icon(SfIcons.MusicNote, "Include song and timestamp", Modifier.size(20.dp),
                                tint = if (stamp) accent else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    })
                    RoomChatComposer(draft, { value ->
                        if (value.codePointCount(0, value.length) <= 280) {
                            draft = value
                            room.saveDraft("", value)
                            val now = SystemClock.elapsedRealtime()
                            if (live && value.isNotBlank() && now - lastTyped > 2000) {
                                ListenTogether.whisper(room, "typing")
                                lastTyped = now
                            }
                        }
                    }, live, accent, if (stamp) "At this moment…" else stringResource(R.string.chat_message),
                        toggleExtras = { extras = !extras }, extrasOpen = extras,
                        send = {
                            if (ListenTogether.whisper(room, "message", draft.trim(), reply?.id.orEmpty(),
                                    if (stamp) track?.videoId.orEmpty() else "")) {
                                draft = ""; room.saveDraft("", ""); reply = null; stamp = false
                                extras = false; searching = false; query = ""
                                haptic.play(Haptic.Tick)
                            } else notice = Whisper("failed", "rejected")
                        }, attachment = musicAttachment)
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
    jumpTo: (String) -> Unit, highlighted: Boolean,
) {
    val mine = entry.by == state.you?.memberId
    val member = state.members.find { it.memberId == entry.by }
    val photo = member?.avatarUrl?.takeIf { it.isNotBlank() } ?: entry.avatarUrl
    val clipboard = LocalClipboardManager.current
    var actions by remember(entry.id) { mutableStateOf(false) }
    var confirmRemove by remember(entry.id) { mutableStateOf(false) }
    if (confirmRemove) AlertDialog(
        onDismissRequest = { confirmRemove = false },
        title = { Text("Remove this message?") },
        text = { Text("It will be removed from the room conversation.") },
        confirmButton = { TextButton(enabled = state.canMessage, onClick = {
            ListenTogether.whisper(room, "delete", target = entry.id); confirmRemove = false
        }) { Text("Remove", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } })
    val live = state.canMessage
    val latestReply by rememberUpdatedState(reply)
    val entrance = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { if (animate) entrance.animateTo(1f, tween(180)) }
    val reduced = rememberMixtapeReduceMotion()
    val haptic = rememberHaptics()
    fun reactToMessage(symbol: String) {
        if (live && ListenTogether.whisper(room, "reaction", symbol, entry.id)) {
            haptic.play(Haptic.Tick)
        }
    }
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
                        haptic.play(Haptic.Tick)
                        latestReply()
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
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val shape = RoundedCornerShape(
                topStart = if (!mine && grouped) 7.dp else 21.dp,
                topEnd = if (mine && grouped) 7.dp else 21.dp,
                bottomStart = if (mine) 21.dp else 6.dp,
                bottomEnd = if (mine) 6.dp else 21.dp)
            val fill by animateColorAsState(
                if (highlighted) lerp(glass, accent, .42f) else if (mine) lerp(glass, accent, .20f) else glass,
                tween(if (reduced) 0 else 180), label = "Message highlight")
            Column(Modifier.clip(shape).background(fill)
                .border(if (highlighted) 1.5.dp else .5.dp,
                    if (highlighted) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f), shape)
                .combinedClickable(onClick = { actions = !actions }, onLongClick = { actions = true },
                    onDoubleClick = { reactToMessage("❤️") })
                .padding(horizontal = 13.dp, vertical = 8.dp)) {
                if (!mine && !grouped) Text((if (member?.isHost ?: entry.host) "♛  " else "") + entry.name,
                    color = accent, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                if (entry.target.isNotBlank()) ReplyQuote(parent, accent, Modifier.padding(vertical = 4.dp),
                    onClick = if (parent != null) ({ jumpTo(entry.target) }) else null)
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
                } else Text(entry.text, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge, lineHeight = 22.sp)
                MessageTime(entry, mine, animate)
                DropdownMenu(expanded = actions, onDismissRequest = { actions = false },
                    modifier = Modifier.width(282.dp), shape = RoundedCornerShape(MidnightTokens.cardRadius),
                    containerColor = lerp(glass, accent, .1f)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        reactions.forEach { symbol ->
                            Text(symbol, Modifier.clickable(enabled = live) {
                                reactToMessage(symbol)
                                actions = false
                            }.padding(horizontal = 5.dp, vertical = 10.dp), fontSize = 18.sp)
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    DropdownMenuItem(text = { Text("Reply") }, onClick = { reply(); actions = false })
                    DropdownMenuItem(text = { Text("Copy") }, onClick = {
                        clipboard.setText(AnnotatedString(entry.text.ifBlank { entry.title })); actions = false
                    })
                    if (social != null && state.you?.isHost == true) DropdownMenuItem(
                        text = { Text(if (social.pin == entry.id) "Unpin" else "Pin message") },
                        enabled = live, onClick = {
                            ListenTogether.social(room, "pin", if (social.pin == entry.id) "" else entry.id)
                            actions = false
                        })
                    if (mine || state.you?.isHost == true) DropdownMenuItem(
                        text = { Text("Remove message", color = MaterialTheme.colorScheme.error) },
                        enabled = live, onClick = { actions = false; confirmRemove = true })

                }
            }
            if (counts.isNotEmpty()) Row(Modifier.padding(horizontal = 6.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                counts.forEach { (symbol, count) ->
                    val selected = entry.reactions[state.you?.memberId.orEmpty()] == symbol
                    Text(if (count == 1) symbol else "$symbol $count", style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.clip(CircleShape)
                            .background(if (selected) lerp(glass, accent, .28f) else glass)
                            .border(1.dp, if (selected) accent.copy(alpha = .6f) else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .clickable(enabled = live) { reactToMessage(symbol) }
                            .padding(horizontal = 7.dp, vertical = 3.dp))
                }
            }
        }
    }
}

@Composable
internal fun ColumnScope.MessageTime(entry: Whisper, mine: Boolean, animate: Boolean, delivered: Boolean = false) {
    if (entry.sentAt <= 0) return
    val time = roomMessageTime(entry.sentAt)
    Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (mine) {
            val tick = remember { Animatable(if (animate) 0f else 1f) }
            LaunchedEffect(Unit) { if (animate) tick.animateTo(1f, spring(dampingRatio = .76f)) }
            val status = stringResource(if (delivered) R.string.chat_delivered else R.string.chat_sent)
            Text(if (delivered) "  ✓✓" else "  ✓", Modifier.semantics { contentDescription = status }.graphicsLayer { alpha = tick.value; scaleX = tick.value; scaleY = tick.value },
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        }, shape = RoundedCornerShape(MidnightTokens.chromeRadius), color = MaterialTheme.colorScheme.surfaceContainerHigh,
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


