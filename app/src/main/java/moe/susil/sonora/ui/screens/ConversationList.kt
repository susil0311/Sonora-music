package moe.susil.sonora.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.R
import moe.susil.sonora.data.listentogether.*

@Composable
internal fun ChatTabs(
    inbox: Boolean, publicUnread: Int, privateUnread: Int, accent: Color, reduced: Boolean,
    select: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).selectableGroup()
        .background(colors.surfaceContainer, RoundedCornerShape(20.dp)).padding(3.dp)) {
        listOf(false, true).forEach { isPrivate ->
            val active = inbox == isPrivate
            val count = if (isPrivate) privateUnread else publicUnread
            val tint by animateColorAsState(
                if (active) lerp(colors.surfaceContainerHigh, accent, .15f) else Color.Transparent,
                tween(if (reduced) 0 else 200), label = "Whispers tab",
            )
            Row(Modifier.weight(1f).clip(RoundedCornerShape(17.dp)).background(tint)
                .selectable(active, role = Role.Tab) { select(isPrivate) }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(stringResource(if (isPrivate) R.string.chat_private else R.string.chat_room),
                    color = if (active) colors.onSurface else colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                if (count > 0) Badge(Modifier.padding(start = 6.dp)) { Text(count.toString()) }
            }
        }
    }
}

@Composable
internal fun ColumnScope.ConversationList(
    state: ListenTogether.State, room: WhisperRoom, log: WhisperLog, outbox: List<Whisper>,
    muted: Set<String>, accent: Color, reduced: Boolean, open: (String) -> Unit,
) {
    val keys by room.crypto.roster.collectAsStateWithLifecycle()
    val social by room.social.collectAsStateWithLifecycle()
    val failed by room.failed.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var query by remember(state.code) { mutableStateOf("") }
    val allPeers = state.members.filter { it.memberId != state.you?.memberId && it.memberId !in muted }
        .sortedByDescending { person ->
            log.entries.indexOfLast { it.by == person.memberId || it.recipient == person.memberId }
        }
    val peers = allPeers.filter { query.isBlank() || it.displayName.contains(query.trim(), ignoreCase = true) }
    if (allPeers.isNotEmpty()) RoomChatSearch(query, { query = it }, null, "Find a listener")
    if (peers.isEmpty()) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            RoomChatEmpty(if (query.isNotBlank()) "No listeners found" else stringResource(R.string.chat_empty),
                if (query.isNotBlank()) "Try a different name." else "Private chats are available to listeners in this room.", accent)
        }
    } else LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        items(peers, key = { it.memberId }) { person ->
            val id = person.memberId
            val last = log.entries.lastOrNull { it.by == id || it.recipient == id }
            val unread = log.entries.count { it.by == id && it.id in log.unreadIds }
            val sending = outbox.filter { it.kind == "direct" && it.recipient == id }
            val available = keys?.keys?.containsKey(id) == true && person.connected
            val draft = room.draft(id)
            val preview = when {
                sending.any { it.id in failed } -> stringResource(R.string.chat_failed)
                sending.isNotEmpty() -> stringResource(R.string.chat_sending)
                draft.isNotBlank() -> stringResource(R.string.chat_draft, draft)
                last != null -> last.text
                !available -> stringResource(R.string.chat_offline)
                else -> stringResource(R.string.chat_start)
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(if (unread > 0) lerp(colors.surfaceContainer, accent, .08f) else colors.surfaceContainerLow)
                .border(.5.dp, colors.outlineVariant.copy(alpha = .40f), RoundedCornerShape(20.dp))
                .clickable { open(id) }.padding(horizontal = 10.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                ListenerFace(person, social, accent, 50.dp, reduced)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(person.displayName, style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (unread > 0) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(preview, style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                        color = if (unread > 0) accent else colors.onSurfaceVariant, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (last != null) Text(roomMessageTime(last.sentAt), style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant)
                    if (unread > 0) Badge { Text(unread.toString()) }
                }
            }
        }
    }
}

