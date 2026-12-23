package moe.susil.sonora.ui.screens

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import android.widget.Toast
import androidx.compose.ui.res.stringResource
import moe.susil.sonora.R
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.data.listentogether.*
import moe.susil.sonora.ui.icons.SfIcons
import kotlin.math.sin
import kotlinx.coroutines.launch
import moe.susil.sonora.data.settings.AppSettings

@Composable
internal fun ListenerFace(person: PartyMember, social: PartySocial?, accent: Color, size: Dp, reduced: Boolean) {
    val active = person.connected && social?.presence?.get(person.memberId) == "listening"
    Box(Modifier.size(size)) {
        if (active) Box(Modifier.fillMaxSize().background(
            Brush.radialGradient(listOf(accent, accent.copy(alpha = .15f))), CircleShape)
            .border(1.dp, accent, CircleShape))
        Box(Modifier.align(Alignment.Center)) {
            Portrait(person.displayName, person.avatarUrl, accent, size - 4.dp)
        }
        if (active) {
            val phase = if (!reduced) rememberInfiniteTransition(label = "presence")
                .animateFloat(0f, 6.283f, infiniteRepeatable(tween(950, easing = LinearEasing)), label = "bars") else null
            Canvas(Modifier.align(Alignment.BottomEnd).size(15.dp).background(Color.Black, CircleShape)) {
                repeat(3) { i ->
                    val x = (4 + 3.5f * i).dp.toPx()
                    val half = (3f + 1.6f * sin((phase?.value ?: 0f) + i * 2f)).dp.toPx()
                    drawLine(accent, androidx.compose.ui.geometry.Offset(x, center.y - half),
                        androidx.compose.ui.geometry.Offset(x, center.y + half), 2.dp.toPx())
                }
            }
        }
    }
}

@Composable
internal fun PartyBackdrop(accent: Color, ambient: Boolean, reduced: Boolean) {
    val lightEffects by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val phase = if (ambient && !reduced && !lightEffects) rememberInfiniteTransition(label = "ambient")
        .animateFloat(.2f, .8f, infiniteRepeatable(tween(9000), RepeatMode.Reverse), label = "drift") else null
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.radialGradient(listOf(accent.copy(alpha = .15f), Color.Transparent),
            center = androidx.compose.ui.geometry.Offset(size.width * (phase?.value ?: .5f), 0f), radius = size.width))
    }
}

@Composable
internal fun PartyOptions(room: WhisperRoom, social: PartySocial, host: Boolean, live: Boolean, nearby: Boolean = false) {
    if (host) {
        if (!nearby) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Allow private chat", Modifier.weight(1f))
            Switch(social.privateChat, { ListenTogether.social(room, "privateChat", it.toString()) }, enabled = live)
        }
        Text("Members can message each other. Turning this off clears private threads on connected devices.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Democratic queue", Modifier.weight(1f))
            Switch(social.democracy, { ListenTogether.social(room, "democracy", it.toString()) }, enabled = live)
        }
        Text("Upvotes reorder upcoming songs. The current song keeps playing.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
    } else if (!nearby) {
        Text(if (social.privateChat) "Open the Private tab to message a listener." else "Private chat is off. Only the host can enable it.")
    }
}

@Composable
internal fun VotePanel(state: ListenTogether.State, room: WhisperRoom, social: PartySocial, reduced: Boolean) {
    val me = state.you?.memberId
    val host = state.you?.isHost == true
    val live = state.canMessage
    val index = state.playback.queueIndex
    val upcoming = if (index >= 0 && state.queue.items.getOrNull(index)?.videoId == state.playback.track?.videoId)
        state.queue.items.drop(index + 1).distinctBy { it.videoId } else emptyList()
    if (social.question.isNotEmpty()) {
        Text(social.question, fontWeight = FontWeight.Bold)
        social.options.forEach { option ->
            val votes = social.ballots.values.count { it == option }
            val ratio = votes.toFloat() / social.ballots.size.coerceAtLeast(1)
            val progress by animateFloatAsState(ratio, tween(if (reduced) 0 else 280), label = "poll")
            OutlinedButton(enabled = live, modifier = Modifier.fillMaxWidth(), onClick = {
                ListenTogether.social(room, "ballot", option, social.pollId)
            }) {
                Text((if (social.ballots[me.orEmpty()] == option) "✓ " else "") + option,
                    Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(votes.toString())
            }
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
        Text("Advisory poll · The host decides what plays.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        if (host) TextButton(enabled = live, onClick = { ListenTogether.social(room, "poll", "close") }) { Text("End poll") }
    } else if (host) {
        Text("Start a poll", fontWeight = FontWeight.Bold)
        TextButton(enabled = live && state.playback.track != null,
            onClick = { ListenTogether.social(room, "poll", "skip") }) { Text("Skip this song?") }
        TextButton(enabled = live && upcoming.map { it.title }.distinct().size >= 2,
            onClick = { ListenTogether.social(room, "poll", "next") }) { Text("What should we play next?") }
    }
    HorizontalDivider()
    Text(if (social.democracy) "Up next · Ranked by votes" else "Up next · Suggestions", fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(vertical = 10.dp))
    if (upcoming.isEmpty()) Text("Add songs to the queue to start voting.")
    upcoming.forEach { track ->
        val votes = social.votes[track.videoId].orEmpty()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(track.addedByName?.takeIf { it.isNotBlank() }?.let { "Added by $it" } ?: track.artist, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            }
            TextButton(enabled = live, onClick = { ListenTogether.social(room, "vote", track.videoId) }) {
                Text((if (me.orEmpty() in votes) "✓ " else "↑ ") + votes.size)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PrivateThread(room: WhisperRoom, state: ListenTogether.State, peer: PartyMember, accent: Color, close: () -> Unit) {
    val direct by room.direct.collectAsStateWithLifecycle()
    val allRows = remember(direct.entries, peer.memberId) {
        direct.entries.filter { it.by == peer.memberId || it.recipient == peer.memberId }
    }
    var searching by remember(peer.memberId) { mutableStateOf(false) }
    var query by remember(peer.memberId) { mutableStateOf("") }
    val rows = remember(allRows, searching, query) {
        if (searching) allRows.filter { it.matchesRoomQuery(query) } else allRows
    }
    val clipboard = LocalClipboardManager.current
    var options by remember(peer.memberId) { mutableStateOf(false) }
    val directory by room.crypto.roster.collectAsStateWithLifecycle()
    val supported = directory?.keys?.containsKey(peer.memberId) == true
    val ready = peer.connected && state.canMessage && supported
    val scope = rememberCoroutineScope()
    val outbox by room.pending.collectAsStateWithLifecycle()
    val failed by room.failed.collectAsStateWithLifecycle()
    val delivered by room.delivered.collectAsStateWithLifecycle()
    val pending = outbox.filter { it.kind == "direct" && it.recipient == peer.memberId }
    val colors = MaterialTheme.colorScheme
    var draft by remember(peer.memberId) { mutableStateOf(room.draft(peer.memberId)) }
    var error by remember { mutableStateOf(false) }
    var emojis by remember { mutableStateOf(false) }
    val social by room.social.collectAsStateWithLifecycle()
    val reduced = rememberMixtapeReduceMotion()
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val latest by remember { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0 } }
    var travel by remember { mutableFloatStateOf(0f) }
    val slide = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) slide.animateTo(1f, tween(210)) }
    LaunchedEffect(latest, allRows.lastOrNull()?.id, searching) {
        if (searching) return@LaunchedEffect
        if (latest) room.readDirect(peer.memberId)
        if (rows.isNotEmpty() && (latest || rows.last().by == state.you?.memberId)) list.scrollToItem(0)
    }
    LaunchedEffect(pending.lastOrNull()?.id, searching) {
        if (!searching && pending.isNotEmpty()) {
            if (reduced) list.scrollToItem(0) else list.animateScrollToItem(0)
        }
    }
    androidx.activity.compose.BackHandler {
        if (searching) { searching = false; query = "" } else close()
    }
    Column(Modifier.fillMaxSize().imePadding().graphicsLayer {
        alpha = slide.value
        translationX = (1f - slide.value) * 48.dp.toPx() + if (reduced) 0f else travel * .4f
    }.pointerInput(peer.memberId, searching) {
        val distance = 76.dp.toPx()
        detectHorizontalDragGestures(
            onDragCancel = { travel = 0f },
            onDragEnd = {
                if (travel >= distance) { if (searching) { searching = false; query = "" } else close() }
                travel = 0f
            },
        ) { _, dx -> travel = (travel + dx).coerceIn(0f, distance * 1.5f) }
    }.padding(horizontal = 14.dp, vertical = 10.dp).navigationBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) { Icon(SfIcons.ArrowBack, "Back to Whispers") }
            ListenerFace(peer, social, accent, 42.dp, reduced)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(peer.displayName, style = androidx.compose.material3.MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val status = when {
                    !state.canMessage -> "Reconnecting chat…"
                    !peer.connected -> "Offline"
                    !supported -> "Encrypted chat unavailable"
                    social?.presence?.get(peer.memberId) == "listening" -> "Listening · " + state.playback.track?.title.orEmpty()
                    else -> social?.presence?.get(peer.memberId) ?: "Online"
                }
                Text(status, color = accent, style = androidx.compose.material3.MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { searching = !searching; query = "" }) {
                Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, if (searching) "Close search" else "Search private messages")
            }
            Box {
                IconButton(onClick = { options = true }) { Icon(Icons.Rounded.MoreVert, "Conversation options") }
                DropdownMenu(expanded = options, onDismissRequest = { options = false }) {
                    DropdownMenuItem(text = { Text("Mute listener") }, onClick = {
                        options = false
                        room.toggleMute(peer.memberId)
                        close()
                    })
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = colors.outlineVariant)
        if (searching) RoomChatSearch(query, { query = it }, { searching = false; query = "" })
        else Row(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(SfIcons.Lock, null, Modifier.size(12.dp), tint = colors.onSurfaceVariant)
            Spacer(Modifier.width(5.dp))
            Text("End-to-end encrypted · No offline delivery", color = colors.onSurfaceVariant, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (rows.isEmpty() && (searching || pending.isEmpty())) {
                if (searching) RoomChatEmpty("No messages found", "Search the available private messages.", accent,
                    Modifier.align(Alignment.Center))
                else RoomChatEmpty("Say hello to " + peer.displayName,
                    "Only the two of you can read this room conversation.", accent, Modifier.align(Alignment.Center))
            } else LazyColumn(Modifier.fillMaxSize(), state = list, reverseLayout = true,
                contentPadding = PaddingValues(vertical = 12.dp)) {
                itemsIndexed(if (searching) emptyList() else pending.asReversed(), key = { _, item -> item.id }) { _, item ->
                    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalAlignment = Alignment.End) {
                        Text(item.text, Modifier.widthIn(max = 290.dp)
                            .background(lerp(colors.surfaceContainerHigh, accent, .20f), RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.chromeRadius, moe.susil.sonora.ui.theme.MidnightTokens.chromeRadius, 6.dp, moe.susil.sonora.ui.theme.MidnightTokens.chromeRadius)).padding(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (item.id in failed) {
                                Text(stringResource(R.string.chat_failed), color = colors.error,
                                    style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f, false))
                                TextButton(enabled = ready, onClick = {
                                    error = !ListenTogether.whisper(room, "direct", item.text,
                                        recipient = peer.memberId, retryId = item.id)
                                }) { Text(stringResource(R.string.chat_retry)) }
                                TextButton(onClick = { room.discard(item.id) }) { Text(stringResource(R.string.chat_dismiss)) }
                            } else Text(stringResource(R.string.chat_sending), color = accent,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                itemsIndexed(rows.asReversed(), key = { _, row -> row.id }) { reversedIndex, message ->
                    val mine = message.by != peer.memberId
                    val index = rows.lastIndex - reversedIndex
                    val next = rows.getOrNull(index + 1)
                    val grouped = !searching && next != null && next.by == message.by &&
                        next.sentAt - message.sentAt in 0L..120000L
                    val previous = rows.getOrNull(index - 1)
                    val day = remember(message.sentAt, previous?.sentAt) {
                        if (message.sentAt <= 0) null else {
                            val format = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
                            val label = format.format(java.util.Date(message.sentAt))
                            label.takeIf { previous == null || format.format(java.util.Date(previous.sentAt)) != label }
                        }
                    }
                    Column {
                        if (day != null) TimelineLabel(day, colors.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth().padding(bottom = if (grouped) 3.dp else 12.dp),
                            horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                            verticalAlignment = Alignment.Bottom) {
                            if (!mine) {
                                if (grouped) Spacer(Modifier.width(28.dp))
                                else Portrait(peer.displayName, peer.avatarUrl, accent, 28.dp)
                                Spacer(Modifier.width(7.dp))
                            }
                            val shape = RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.chromeRadius, moe.susil.sonora.ui.theme.MidnightTokens.chromeRadius,
                                if (mine && !grouped) 6.dp else moe.susil.sonora.ui.theme.MidnightTokens.chromeRadius, if (!mine && !grouped) 6.dp else moe.susil.sonora.ui.theme.MidnightTokens.chromeRadius)
                            var menu by remember(message.id) { mutableStateOf(false) }
                            Column(Modifier.widthIn(max = 290.dp).clip(shape).background(
                                if (mine) lerp(colors.surfaceContainerHigh, accent, .20f) else colors.surfaceContainerHigh)
                                .border(.5.dp, colors.outlineVariant.copy(alpha = .45f), shape)
                                .combinedClickable(onClick = { menu = true }, onLongClick = { menu = true })
                                .padding(horizontal = 13.dp, vertical = 9.dp)) {
                                Text(message.text, color = colors.onSurface, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)
                                if (!grouped) MessageTime(message, mine, !reduced && reversedIndex == 0, message.id in delivered)
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("Copy text") }, onClick = {
                                        clipboard.setText(AnnotatedString(message.text)); menu = false
                                    })
                                }
                            }
                        }
                    }
                }
            }
            if (!latest && rows.isNotEmpty() && !searching) {
                val unread = rows.count { it.id in direct.unreadIds }
                RoomChatLatest(unread, Modifier.align(Alignment.BottomCenter)) {
                    scope.launch { if (reduced) list.scrollToItem(0) else list.animateScrollToItem(0) }
                }
            }
        }
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = .45f))
        if (error) Text("Message couldn’t be sent.", color = colors.error,
            style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 5.dp))
        else if (!ready) Text("Private chat is unavailable. Your draft is kept for this room.",
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(vertical = 5.dp))
        if (emojis) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                listOf("❤️", "🫶", "🎶", "🔥", "🥹", "😂", "✨", "🎧", "💃", "🕺").forEach { symbol ->
                    IconButton(onClick = {
                        val next = draft + symbol
                        if (next.codePointCount(0, next.length) <= 280) {
                            draft = next
                            room.saveDraft(peer.memberId, next)
                        }
                    }) { Text(symbol, fontSize = 22.sp) }
                }
            }
        }
        RoomChatComposer(draft, { value ->
            if (value.codePointCount(0, value.length) <= 280) {
                draft = value
                room.saveDraft(peer.memberId, value)
                error = false
            }
        }, ready, accent, stringResource(if (ready) R.string.chat_dm else R.string.chat_offline),
            toggleExtras = { emojis = !emojis }, extrasOpen = emojis,
            send = {
                error = !ListenTogether.whisper(room, "direct", draft.trim(), recipient = peer.memberId)
                if (!error) {
                    draft = ""; room.saveDraft(peer.memberId, ""); emojis = false; searching = false; query = ""
                }
            })

    }
}

@Composable
internal fun DedicateLyric(state: ListenTogether.State, videoId: String, text: String) {
    val room = state.whispers ?: return
    val social by room.social.collectAsStateWithLifecycle()
    var open by remember(videoId) { mutableStateOf(false) }
    val context = LocalContext.current
    fun share(to: String) {
        val ok = ListenTogether.whisper(room, "lyric", text, trackId = videoId, recipient = to)
        Toast.makeText(context, if (ok) "Sending to Whispers…" else "Chat unavailable", Toast.LENGTH_SHORT).show()
        open = false
    }
    val canDedicate = text.isNotBlank() && text.length <= 280
    IconButton(enabled = canDedicate, onClick = { open = true }) {
        Icon(SfIcons.Heart, "Share or dedicate lyrics", tint = Color.White.copy(alpha = if (canDedicate) 1f else .5f))
    }
    if (open) PartySheetFrame(accent = moe.susil.sonora.ui.theme.rememberArtworkPalette(state.playback.track?.thumbnailUrl).accent, onDismissRequest = { open = false }, title = { Text("Share in Whispers") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Everyone in the room can see this lyric and dedication.")
                Text("“$text”", Modifier.padding(vertical = 12.dp), maxLines = 4, overflow = TextOverflow.Ellipsis)
                if (social != null) state.members.filter { it.memberId != state.you?.memberId }.forEach { person ->
                    TextButton(onClick = { share(person.memberId) }) { Text("♡  Dedicate to " + person.displayName) }
                }
            }
        }, confirmButton = { TextButton(onClick = { share("") }) { Text("Share with everyone") } },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } })
}

