package moe.susil.sonora.data.listentogether

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.*

/** Authoritative, in-memory room. All commands and membership changes are serialized. */
internal class NearbyRoom(
    private val code: String,
    hostId: String,
    hostName: String,
    capacity: Int,
    private val now: () -> Long,
) {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val created = now()
    private var maxMembers = capacity.coerceIn(2, 10)
    private var hostOnly = false
    private var playback = PartyPlayback(anchorMs = created)
    private var queue = PartyQueue()
    private val members = linkedMapOf(hostId to member(hostId, hostName, true))
    private val peers = linkedMapOf<String, (JsonObject) -> Unit>()
    private val host = hostId
    private val messageOwners = linkedMapOf<String, String>()
    private val lastMessage = mutableMapOf<Pair<String, String>, Long>()
    private val budgets = mutableMapOf<String, Pair<Long, Int>>()
    private fun member(id: String, name: String, host: Boolean = false) =
        PartyMember(id, id, name.trim().take(80).ifBlank { "Listener" }, isHost = host,
            connected = true, joinedAtMs = now(), lastSeenMs = now())
    private fun emit(type: String, body: JsonObjectBuilder.() -> Unit = {}) = buildJsonObject {
        put("type", type); body()
    }
    private fun broadcast(frame: JsonObject) = peers.values.toList().forEach { it(frame) }
    private fun position(): Long = (playback.positionMs + if (playback.isPlaying)
        (now() - playback.anchorMs).coerceAtLeast(0) else 0).coerceIn(0, playback.track?.durationMs?.coerceAtLeast(0) ?: Long.MAX_VALUE)
    private fun currentPlayback() = playback.copy(effectivePositionMs = position())
    private fun snapshot() = PartySnapshot(code, created, maxMembers, hostOnly, members.values.toList(),
        currentPlayback(), queue, now())
    private fun sendMembers() = broadcast(emit("members") {
        put("members", json.encodeToJsonElement(ListSerializer(PartyMember.serializer()), members.values.toList()))
        put("maxMembers", maxMembers); put("hostOnlyControl", hostOnly)
    })
    private fun sendQueue() = emit("queue") { put("queue", json.encodeToJsonElement(PartyQueue.serializer(), queue)) }
    private fun sendState() = broadcast(emit("state") { put("playback", json.encodeToJsonElement(PartyPlayback.serializer(), currentPlayback())) })
    @Synchronized fun heartbeat() = sendState()
    @Synchronized fun attach(id: String, name: String, receive: (JsonObject) -> Unit): Boolean {
        if (id !in members && members.size >= maxMembers) return false
        members[id] = members[id]?.copy(connected = true, lastSeenMs = now()) ?: member(id, name)
        peers[id] = receive
        receive(emit("welcome") {
            put("party", json.encodeToJsonElement(PartySnapshot.serializer(), snapshot()))
            put("you", json.encodeToJsonElement(PartyMember.serializer(), members.getValue(id)))
        })
        sendMembers()
        return true
    }
    @Synchronized fun disconnect(id: String, receive: (JsonObject) -> Unit) {
        if (peers[id] !== receive || id == host) return
        peers.remove(id)
        members[id]?.let { members[id] = it.copy(connected = false, lastSeenMs = now()) }
        sendMembers()
    }
    @Synchronized fun expire() {
        val stale = members.values.filter { !it.isHost && !it.connected && now() - it.lastSeenMs > 45_000 }
        stale.forEach { member -> members.remove(member.memberId); budgets.remove(member.memberId); lastMessage.keys.removeAll { it.first == member.memberId } }
        if (stale.isNotEmpty()) sendMembers()
    }
    @Synchronized fun end() {
        broadcast(emit("bye") { put("reason", "room_ended") })
        peers.clear(); members.clear()
    }
    @Synchronized fun contains(id: String): Boolean = id in members
    private fun update(id: String, track: PartyTrack? = playback.track, pos: Long = position(),
        playing: Boolean = playback.isPlaying, newTrack: Boolean = false) {
        val timestamp = now()
        playback = playback.copy(seq = playback.seq + 1, track = track, positionMs = pos.coerceIn(0, track?.durationMs?.coerceAtLeast(0) ?: Long.MAX_VALUE),
            isPlaying = playing && track != null, anchorMs = timestamp + if (playing && track != null) 150 else 0,
            updatedAtMs = timestamp, updatedBy = id, queueSeq = queue.seq, queueLength = queue.items.size, queueIndex = queue.index,
            startedBy = if (newTrack) id else playback.startedBy, startedByName = if (newTrack) members[id]?.displayName else playback.startedByName)
    }
    private fun updateQueue(id: String) {
        playback = playback.copy(queueSeq = queue.seq, queueLength = queue.items.size,
            queueIndex = queue.index, updatedBy = id, updatedAtMs = now())
    }
    private fun nearest(items: List<PartyTrack>, videoId: String, around: Int): Int =
        items.indices.filter { items[it].videoId == videoId }.minByOrNull { kotlin.math.abs(it.toLong() - around) } ?: -1
    // Only transferable catalog IDs, never device paths or local content URIs.
    private fun safe(track: PartyTrack): Boolean = track.videoId.matches(Regex("[A-Za-z0-9_-]{1,128}")) &&
        track.title.toByteArray().size <= 512 && track.artist.toByteArray().size <= 512 &&
        (track.thumbnailUrl?.toByteArray()?.size ?: 0) <= 2048 && (track.addedByName?.toByteArray()?.size ?: 0) <= 80 &&
        (track.thumbnailUrl?.startsWith("https://") != false) &&
        (track.durationMs ?: 0) in 0..604_800_000L
    private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.num(key: String) = (get(key) as? JsonPrimitive)?.longOrNull
    private fun JsonObject.flag(key: String) = (get(key) as? JsonPrimitive)?.booleanOrNull == true
    private fun tracks(frame: JsonObject, key: String) = json.decodeFromJsonElement(ListSerializer(PartyTrack.serializer()), frame.getValue(key))
        .also { require(it.size <= 100 && it.all(::safe)) }
    private fun list(items: List<PartyTrack>, index: Int) {
        require(items.size <= 100)
        queue = PartyQueue(queue.seq + 1, if (index in items.indices) index else -1, items)
    }
    @Synchronized fun command(id: String, frame: JsonObject, receive: (JsonObject) -> Unit) {
        if (peers[id] !== receive) return
        fun error(message: String) = receive(emit("error") { put("message", message) })
        if (frame.str("type") == "ping") {
            receive(emit("pong") { put("clientMs", frame.num("clientMs") ?: 0); put("serverMs", now()) }); return
        }
        if (frame.str("type") == "syncQueue") { receive(sendQueue()); return }
        if (frame.str("type") == "leave" && id != host) {
            peers.remove(id); members.remove(id); budgets.remove(id); lastMessage.keys.removeAll { it.first == id }; sendMembers(); return
        }
        if (frame.str("type") == "nearbyChat") {
            val input = runCatching { json.decodeFromJsonElement(Whisper.serializer(), frame.getValue("event")) }.getOrNull() ?: return
            if (input.kind !in setOf("message", "reaction", "typing", "delete", "request", "lyric")) return
            if (input.id.length !in 1..80 || input.text.length > 2000 || input.target.length > 80 ||
                input.title.length > 512 || input.artist.length > 512 ||
                (input.trackId.isNotBlank() && !input.trackId.matches(Regex("[A-Za-z0-9_-]{1,128}")))) return
            if (input.kind == "delete" && messageOwners[input.target] != id && id != host) return
            val stamp = now()
            val rateKey = id to if (input.kind == "typing") "typing" else "chat"
            if (stamp - (lastMessage[rateKey] ?: -1000) < 100) return
            lastMessage[rateKey] = stamp
            val event = Whisper(input.id, input.kind, by = id, name = members[id]?.displayName.orEmpty(),
                text = input.text, target = input.target, title = input.title, artist = input.artist,
                trackId = input.trackId, burst = input.burst, host = id == host, clientId = input.id,
                sentAt = System.currentTimeMillis())
            if (input.kind in setOf("message", "request", "lyric")) {
                if (input.id in messageOwners) return
                messageOwners[input.id] = id
                if (messageOwners.size > 100) messageOwners.remove(messageOwners.keys.first())
            }
            if (input.kind == "delete") messageOwners.remove(input.target)
            broadcast(emit("nearbyChat") { put("event", json.encodeToJsonElement(Whisper.serializer(), event)) })
            return
        }
        if (frame.str("type") != "control") return
        val action = frame.str("action") ?: return
        if (id != host) {
            val stamp = now()
            val old = budgets[id]
            val count = if (old == null || stamp - old.first >= 1_000) 0 else old.second
            if (count >= 40) return
            budgets[id] = (if (count == 0) stamp else requireNotNull(old).first) to (count + 1)
        }
        if ((hostOnly || action in setOf("kick", "setMaxMembers", "setHostOnlyControl")) && id != host) {
            error("Only the host can use this control."); return
        }
        val oldQueue = queue.seq
        val oldPlayback = playback
        try {
            when (action) {
                "play", "pause", "seek" -> update(id, pos = frame.num("positionMs") ?: position(),
                    playing = if (action == "seek") playback.isPlaying else action == "play")
                "setTrack" -> {
                    val track = json.decodeFromJsonElement(PartyTrack.serializer(), frame.getValue("track"))
                    require(safe(track))
                    val index = nearest(queue.items, track.videoId, queue.index + 1)
                    if (index != queue.index) list(queue.items, index)
                    update(id, track, frame.num("positionMs") ?: 0, frame.flag("isPlaying"), true)
                }
                "setQueue" -> {
                    val items = tracks(frame, "queue")
                    val requested = (frame.num("queueIndex") ?: 0).coerceIn(-1, 100).toInt()
                    val current = playback.track?.videoId
                    val index = if (current == null || items.getOrNull(requested)?.videoId == current) requested
                        else nearest(items, current, requested)
                    list(items, index); updateQueue(id)
                }
                "queueAdd" -> {
                    val waiting = queue.items.drop(queue.index + 1).map { it.videoId }.toMutableSet()
                    val items = tracks(frame, "tracks").filter { !it.fromAutoplay || waiting.add(it.videoId) }
                    val at = if (frame.flag("playNext")) (queue.index + 1).coerceIn(0, queue.items.size) else queue.items.size
                    list(queue.items.toMutableList().apply { addAll(at, items) }.take(100), queue.index); updateQueue(id)
                }
                "queueRemove" -> {
                    val index = ((queue.index + 1) until queue.items.size).firstOrNull { queue.items[it].videoId == frame.str("videoId") } ?: return
                    list(queue.items.toMutableList().apply { removeAt(index) }, queue.index); updateQueue(id)
                }
                "queueClear" -> { list(queue.items.take(queue.index + 1), queue.index); updateQueue(id) }
                "queueMove" -> {
                    val from = frame.num("fromIndex")?.toInt() ?: return
                    val to = frame.num("toIndex")?.toInt() ?: return
                    require(from in queue.items.indices && to in queue.items.indices && from > queue.index && to > queue.index)
                    require(frame.str("videoId")?.let { queue.items[from].videoId == it } != false)
                    val index = when {
                        queue.index == from -> to
                        from < queue.index && to >= queue.index -> queue.index - 1
                        from > queue.index && to <= queue.index -> queue.index + 1
                        else -> queue.index
                    }
                    list(queue.items.toMutableList().apply { add(to, removeAt(from)) }, index); updateQueue(id)
                }
                "next", "previous" -> {
                    val index = queue.index + if (action == "next") 1 else -1
                    if (index !in queue.items.indices) return
                    list(queue.items, index); update(id, queue.items[index], 0, true, true)
                }
                "setAutoplay" -> { playback = playback.copy(seq = playback.seq + 1, updatedBy = id, updatedAtMs = now(), autoplayEnabled = frame.flag("enabled")) }
                "setMaxMembers" -> {
                    maxMembers = (frame.num("maxMembers") ?: return).coerceIn(members.size.toLong().coerceAtLeast(2), 10).toInt()
                    sendMembers()
                }
                "setHostOnlyControl" -> { hostOnly = frame.flag("enabled"); sendMembers() }
                "kick" -> {
                    val target = frame.str("memberId") ?: return
                    if (target == host) return
                    peers.remove(target)?.invoke(emit("bye") { put("reason", "kicked") })
                    members.remove(target); budgets.remove(target); lastMessage.keys.removeAll { it.first == target }; sendMembers()
                }
                else -> return
            }
        } catch (_: Exception) { error("Invalid or unsupported nearby room control."); return }
        if (oldQueue != queue.seq) broadcast(sendQueue())
        if (oldPlayback != playback) sendState()
        broadcast(emit("activity") {
            put("action", action); put("by", members[id]?.displayName ?: "Listener"); put("atMs", System.currentTimeMillis()); put("detail", "")
        })
    }
}
