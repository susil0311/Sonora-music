package moe.susil.sonora.ui.screens

import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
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
    val phase = if (ambient && !reduced) rememberInfiniteTransition(label = "ambient")
        .animateFloat(.2f, .8f, infiniteRepeatable(tween(9000), RepeatMode.Reverse), label = "drift") else null
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.radialGradient(listOf(accent.copy(alpha = .15f), Color.Transparent),
            center = androidx.compose.ui.geometry.Offset(size.width * (phase?.value ?: .5f), 0f), radius = size.width))
    }
}

@Composable
internal fun PartyOptions(room: WhisperRoom, social: PartySocial, host: Boolean, live: Boolean) {
    if (host) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Allow private chat", Modifier.weight(1f))
            Switch(social.privateChat, { ListenTogether.social(room, "privateChat", it.toString()) }, enabled = live)
        }
        Text("Members can message each other. Turning this off clears private threads on connected devices.", fontSize = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Democratic queue", Modifier.weight(1f))
            Switch(social.democracy, { ListenTogether.social(room, "democracy", it.toString()) }, enabled = live)
        }
        Text("Upvotes reorder upcoming songs. The current song keeps playing.", fontSize = 12.sp)
    } else {
        Text(if (social.privateChat) "Private chat is available in Listeners." else "Private chat is off. Only the host can enable it.")
    }
}

@Composable
internal fun VotePanel(state: ListenTogether.State, room: WhisperRoom, social: PartySocial, reduced: Boolean) {
    val me = state.you?.memberId
    val host = state.you?.isHost == true
    val live = state.canSyncPlayback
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
        Text("Advisory poll · The host decides what plays.", fontSize = 12.sp)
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
                Text(track.addedByName?.takeIf { it.isNotBlank() }?.let { "Added by $it" } ?: track.artist, fontSize = 12.sp)
            }
            TextButton(enabled = live, onClick = { ListenTogether.social(room, "vote", track.videoId) }) {
                Text((if (me.orEmpty() in votes) "✓ " else "↑ ") + votes.size)
            }
        }
    }
}

@Composable
internal fun PrivateThread(room: WhisperRoom, state: ListenTogether.State, peer: PartyMember, accent: Color, close: () -> Unit) {
    val direct by room.direct.collectAsStateWithLifecycle()
    val rows = direct.entries.filter { it.by == peer.memberId || it.recipient == peer.memberId }
    var draft by remember(peer.memberId) { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    LaunchedEffect(rows.lastOrNull()?.id, peer.memberId) { room.readDirect(peer.memberId) }
    LaunchedEffect(room) { room.events.collect { if (it.kind == "rejected") error = true } }
    AlertDialog(onDismissRequest = close, title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Portrait(peer.displayName, peer.avatarUrl, accent)
            Spacer(Modifier.width(8.dp))
            Text("Private · " + peer.displayName, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    },
        text = {
            Column {
                Text("Only you and this listener receive these messages. Live only, no reconnect history.", fontSize = 12.sp)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp), reverseLayout = true) {
                    items(rows.asReversed(), key = { it.id }) { message ->
                        val mine = message.by != peer.memberId
                        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                            Text(message.text, Modifier.background(
                                if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(14.dp)).padding(10.dp),
                                color = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (error) Text("Message couldn’t be sent.", color = MaterialTheme.colorScheme.error)
                OutlinedTextField(value = draft, onValueChange = { if (it.length <= 280) draft = it },
                    maxLines = 3, placeholder = { Text(if (peer.connected) "Private message" else "Listener offline") })
            }
        },
        dismissButton = { TextButton(onClick = close) { Text("Back") } },
        confirmButton = {
            Button(enabled = peer.connected && state.canSyncPlayback && draft.isNotBlank(), onClick = {
                error = !ListenTogether.whisper(room, "direct", draft.trim(), recipient = peer.memberId)
                if (!error) draft = ""
            }) { Text("Send privately") }
        })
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
    IconButton(enabled = text.isNotBlank() && text.length <= 280, onClick = { open = true }) {
        Icon(SfIcons.Heart, "Share or dedicate lyrics")
    }
    if (open) AlertDialog(onDismissRequest = { open = false }, title = { Text("Share in Whispers") },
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
