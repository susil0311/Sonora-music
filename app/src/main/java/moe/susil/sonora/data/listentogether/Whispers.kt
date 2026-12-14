package moe.susil.sonora.data.listentogether

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

@Serializable
data class Whisper(
    val id: String,
    val kind: String,
    val by: String = "",
    val name: String = "",
    val text: String = "",
    val target: String = "",
    val trackId: String = "",
    val title: String = "",
    val artist: String = "",
    val position: Long = -1,
    val recipient: String = "",
    val dedicatee: String = "",
    val burst: Boolean = false,
    val avatarUrl: String? = null,
    val host: Boolean = false,
    val clientId: String = "",
    val sentAt: Long = 0,
    val cover: String? = null,
    val playing: String = "",
    val song: String = "",
    val reactions: Map<String, String> = emptyMap(),
)

data class WhisperLog(
    val entries: List<Whisper> = emptyList(),
    val unreadIds: Set<String> = emptySet(),
) {
    val unread: Int get() = unreadIds.size
}

// One instance per membership. Reactions and typing never invalidate the player state.
class WhisperRoom {
    internal lateinit var crypto: WhisperCrypto
    internal val stats = SessionStats()
    private val features = MutableStateFlow<PartySocial?>(null)
    val social = features.asStateFlow()
    private val directLog = MutableStateFlow(WhisperLog())
    val direct = directLog.asStateFlow()

    internal fun applyPatch(action: String, by: String, value: String, enabled: Boolean, pollId: String?) {
        features.update { old ->
            if (old == null) return@update null
            when (action) {
                "presence" -> old.copy(presence = old.presence + (by to value))
                "ballot" -> if (old.question.isNotEmpty() && old.pollId == pollId) {
                    old.copy(ballots = old.ballots + (by to value))
                } else old
                "vote" -> {
                    val voters = old.votes[value].orEmpty()
                    val next = if (enabled) voters + (by to true) else voters - by
                    old.copy(votes = if (next.isEmpty()) old.votes - value else old.votes + (value to next))
                }
                else -> old
            }
        }
    }

    // Drafts live only for this membership. An empty key denotes the room.
    private val drafts = MutableStateFlow<Map<String, String>>(emptyMap())
    fun draft(peer: String = "") = drafts.value[peer].orEmpty()
    fun saveDraft(peer: String, text: String) {
        drafts.update { if (text.isEmpty()) it - peer else it + (peer to text) }
    }

    private val confirmations = MutableStateFlow<Set<String>>(emptySet())
    val delivered = confirmations.asStateFlow()
    internal var receiptSupport = false

    internal fun receipt(me: String, peer: String, id: String, client: String, time: Long, delivered: Boolean) {
        val queued = pending.value.find { it.kind == "direct" && it.recipient == peer && it.id == client }
        if (queued != null) receive(queued.copy(id = id, by = me, sentAt = time), me)
        if (delivered && direct.value.entries.any { it.id == id && it.by == me && it.recipient == peer }) {
            confirmations.update { it + id }
        }
    }

    internal fun retainPeers(ids: Set<String>) {
        drafts.update { all -> all.filterKeys { it.isEmpty() || it in ids } }
        pending.value.filter { it.kind == "direct" && it.recipient !in ids }.forEach { discard(it.id) }
        directLog.update { old ->
            val kept = old.entries.filter { it.by in ids && it.recipient in ids }
            WhisperLog(kept, old.unreadIds.intersect(kept.map { it.id }.toSet()))
        }
        confirmations.update { it.intersect(direct.value.entries.map { row -> row.id }.toSet()) }
    }

    internal fun configure(value: PartySocial?) {
        if (value?.privateChat != true || value.generation != features.value?.generation) {
            retainPeers(emptySet())
        }
        features.value = value
    }

    fun readDirect(peer: String) {
        directLog.update { old ->
            old.copy(unreadIds = old.unreadIds - old.entries.filter { it.by == peer }.map { it.id }.toSet())
        }
    }

    private val log = MutableStateFlow(WhisperLog())
    val history = log.asStateFlow()
    private val live = MutableSharedFlow<Whisper>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events = live.asSharedFlow()

    private val hidden = MutableStateFlow<Set<String>>(emptySet())
    val muted = hidden.asStateFlow()
    private val outgoing = MutableStateFlow<List<Whisper>>(emptyList())
    val pending = outgoing.asStateFlow()
    private val failures = MutableStateFlow<Set<String>>(emptySet())
    val failed = failures.asStateFlow()
    internal var receivedSnapshot = false
    internal var acknowledgements = false

    fun toggleMute(id: String) {
        readDirect(id)
        hidden.update { if (id in it) it - id else it + id }
        log.update { old ->
            old.copy(unreadIds = old.unreadIds - old.entries.filter { it.by == id }.map { it.id }.toSet())
        }
    }

    internal fun sending(event: Whisper) {
        failures.update { it - event.id }
        outgoing.update { list -> list.filterNot { it.id == event.id } + event }
    }

    internal fun fail(event: Whisper) {
        if (pending.value.any { it === event }) failures.update { it + event.id }
    }

    fun discard(id: String) {
        outgoing.update { list -> list.filterNot { it.id == id } }
        failures.update { it - id }
    }

    internal fun restore(entries: List<Whisper>, me: String? = null, reconnect: Boolean = false) {
        entries.filter { it.by == me && it.clientId.isNotEmpty() }.forEach { discard(it.clientId) }
        log.update { old ->
            val recent = entries.takeLast(40)
            val missed = recent.filter { entry ->
                reconnect && entry.by != me && entry.by !in hidden.value && old.entries.none { it.id == entry.id }
            }
            WhisperLog(recent, old.unreadIds.intersect(recent.map { it.id }.toSet()) + missed.map { it.id })
        }
    }

    internal fun receive(event: Whisper, me: String?) {
        if (event.by == me && event.clientId.isNotEmpty()) discard(event.clientId)
        val mutedSender = event.by in hidden.value
        if (event.kind == "direct") {
            if (features.value?.privateChat != true || mutedSender || me == null ||
                (event.by != me && event.recipient != me)) return
            directLog.update { old ->
                if (old.entries.any { it.id == event.id || (event.clientId.isNotEmpty() &&
                        it.by == event.by && it.clientId == event.clientId) }) return@update old
                val peer = if (event.by == me) event.recipient else event.by
                val thread = old.entries.filter { it.by == peer || it.recipient == peer }
                val rows = (if (thread.size >= 40) old.entries - thread.first() else old.entries) + event
                val unread = old.unreadIds.intersect(rows.map { it.id }.toSet())
                WhisperLog(rows, if (event.by == me) unread else unread + event.id)
            }
            confirmations.update { it.intersect(direct.value.entries.map { row -> row.id }.toSet()) }
            return
        }
        if (event.kind == "rejected") {
            pending.value.find { it.id == event.id && it.kind == "direct" }?.let {
                fail(it)
                return
            }
        }
        if (!mutedSender) stats.record(event, history.value.entries)
        when (event.kind) {
            "rejected" -> pending.value.find { it.id == event.id }?.let { fail(it) }
            "reaction" -> if (event.target.isNotBlank()) log.update { old ->
                old.copy(entries = old.entries.map {
                    if (it.id == event.target) it.copy(reactions = when {
                        event.reactions.isNotEmpty() -> event.reactions
                        it.reactions[event.by] == event.text -> it.reactions - event.by
                        else -> it.reactions + (event.by to event.text)
                    }) else it
                })
            }
            "delete" -> log.update { old ->
                val kept = old.entries.filterNot { it.id == event.target }
                WhisperLog(kept, old.unreadIds - event.target)
            }
            "message", "lyric", "request" -> log.update { old ->
                if (old.entries.any { it.id == event.id }) return@update old
                val retained = if (old.entries.size == 40) old.unreadIds - old.entries.first().id else old.unreadIds
                WhisperLog((old.entries + event).takeLast(40), if (event.by == me || mutedSender) retained else retained + event.id)
            }
        }
        if (!mutedSender || event.kind == "delete") {
            val updated = if (event.kind == "reaction" && event.target.isNotEmpty()) {
                event.copy(reactions = log.value.entries.find { it.id == event.target }?.reactions.orEmpty())
            } else event
            live.tryEmit(updated)
        }
    }

    fun markRead() = log.update { it.copy(unreadIds = emptySet()) }
}
