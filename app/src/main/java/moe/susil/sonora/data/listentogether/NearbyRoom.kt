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
    private var locked = false
    private var frozen = false
    private var sharedAudio: PartyTrack? = null
    private var social = PartySocial()
    private val rtts = mutableMapOf<String, Long>()
    private var playback = PartyPlayback(anchorMs = created)
    private var queue = PartyQueue()
    private val members = linkedMapOf(hostId to member(hostId, hostName, true))
    private val peers = linkedMapOf<String, (JsonObject) -> Unit>()
    private val host = hostId
    private val messageOwners = linkedMapOf<String, String>()
    // Keep only the last 40 durable messages. Per-member floors prevent a new
    // guest from receiving chat sent before that guest joined.
    private var chatSequence = 0L
    private val chatFloor = mutableMapOf<String, Long>()
    private val chatHistory = linkedMapOf<String, Pair<Long, Whisper>>()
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
        (now() - playback.anchorMs).coerceAtLeast(0) else 0).coerceIn(0, playback.track?.durationMs?.takeIf { it > 0 } ?: Long.MAX_VALUE)
    private fun currentPlayback() = playback.copy(effectivePositionMs = position())
    private fun snapshot() = PartySnapshot(code, created, maxMembers, hostOnly, members.values.toList(),
        currentPlayback(), queue, now())
    private fun socialFrame() = emit("social") { put("social", json.encodeToJsonElement(PartySocial.serializer(), social)) }
    private fun sendSocial() = broadcast(socialFrame())
    private fun sendMembers() = broadcast(emit("members") {
        put("members", json.encodeToJsonElement(ListSerializer(PartyMember.serializer()), members.values.toList()))
        put("maxMembers", maxMembers); put("hostOnlyControl", hostOnly); put("nearbyLocked", locked)
    })
    private fun sendQueue() = emit("queue") { put("queue", json.encodeToJsonElement(PartyQueue.serializer(), queue)) }
    private fun sendState() = broadcast(emit("state") { put("playback", json.encodeToJsonElement(PartyPlayback.serializer(), currentPlayback())) })
    @Synchronized fun heartbeat() = sendState()
    @Synchronized fun attach(id: String, name: String, receive: (JsonObject) -> Unit): Boolean {
        if (id !in members && (frozen || locked || members.size >= maxMembers)) return false
        chatFloor.getOrPut(id) { chatSequence + 1 }
        members[id] = members[id]?.copy(connected = true, lastSeenMs = now()) ?: member(id, name)
        peers[id] = receive
        receive(emit("welcome") {
            put("party", json.encodeToJsonElement(PartySnapshot.serializer(), snapshot()))
            put("you", json.encodeToJsonElement(PartyMember.serializer(), members.getValue(id)))
            put("nearbyHistory", 1)
            put("nearbyLocked", locked)
        })
        // A reconnect restores what this membership could originally see, not
        // conversations from before admission or from a previous room.
        receive(emit("nearbyChatHistory") {
            val floor = chatFloor.getValue(id)
            var retained = chatHistory.values.filter { it.first >= floor }.map { it.second }
            val serializer = ListSerializer(Whisper.serializer())
            var encoded = json.encodeToJsonElement(serializer, retained)
            // Keep enough headroom for encryption and framing even for unusual
            // Unicode-heavy messages or long artwork URLs.
            while (retained.isNotEmpty() && encoded.toString().toByteArray().size > 384 * 1024) {
                retained = retained.drop(1)
                encoded = json.encodeToJsonElement(serializer, retained)
            }
            put("entries", encoded)
        })
        sendMembers(); receive(socialFrame())
        return true
    }
    @Synchronized fun disconnect(id: String, receive: (JsonObject) -> Unit) {
        if (peers[id] !== receive || id == host) return
        peers.remove(id)
        rtts.remove(id)
        members[id]?.let { members[id] = it.copy(connected = false, lastSeenMs = now()) }
        sendMembers()
    }
    @Synchronized fun expire() {
        val stale = members.values.filter { !it.isHost && !it.connected && now() - it.lastSeenMs > 75_000 }
        stale.forEach { member -> members.remove(member.memberId); chatFloor.remove(member.memberId); budgets.remove(member.memberId); lastMessage.keys.removeAll { it.first == member.memberId } }
        if (stale.isNotEmpty()) { pruneSocial(); sendMembers(); sendSocial() }
    }
    @Synchronized fun end() {
        broadcast(emit("bye") { put("reason", "room_ended") })
        peers.clear(); members.clear(); chatFloor.clear(); chatHistory.clear(); messageOwners.clear()
    }
    @Synchronized fun audioStatus(type: String, id: String) = broadcast(emit(type) { put("id", id) })
    @Synchronized fun publishSharedAudio(track: PartyTrack) {
        sharedAudio = track
        audioStatus("audioCommit", track.videoId)
        val upcoming = queue.items.drop(queue.index + 1).filterNot { NearbyAudio.isShared(it.videoId) }
        list((listOf(track) + upcoming).take(100), 0)
        update(host, track, 0, true, true)
        broadcast(sendQueue()); sendState()
    }
    @Synchronized fun contains(id: String): Boolean = id in members
    @Synchronized fun canJoin(id: String): Boolean = id in members || (!frozen && !locked && members.size < maxMembers)
    @Synchronized fun freezeForTransfer(): PartySnapshot {
        frozen = true
        val snap = snapshot()
        return snap.copy(members = snap.members.filter { it.connected && !it.isHost })
    }
    @Synchronized fun cancelTransfer() { frozen = false }
    @Synchronized fun transferLocked(): Boolean = locked
    @Synchronized fun transferSocial(): PartySocial = social
    @Synchronized fun restoreTransfer(snap: PartySnapshot, hostLocked: Boolean, sharedSocial: PartySocial) {
        require(snap.code == code && snap.members.any { it.memberId == host } && snap.members.size <= 10)
        require(snap.queue.items.size <= 100 && snap.queue.items.all(::safe) && snap.playback.track?.let(::safe) != false)
        members.clear()
        snap.members.forEach {
            members[it.memberId] = it.copy(isHost = it.memberId == host, connected = it.memberId == host,
                joinedAtMs = now(), lastSeenMs = now())
        }
        maxMembers = snap.maxMembers.coerceIn(members.size.coerceAtLeast(2), 10)
        hostOnly = snap.hostOnlyControl
        locked = hostLocked
        queue = snap.queue
        playback = snap.playback.copy(seq = snap.playback.seq + 1, positionMs = snap.playback.effectivePositionMs,
            anchorMs = now(), updatedAtMs = now())
        social = sharedSocial.copy(privateChat = false)
    }
    private fun leadMs(): Long = (150 + (rtts.filterKeys { members[it]?.connected == true }.values.maxOrNull() ?: 0) / 2).coerceIn(150, 450)
    private fun pruneSocial() {
        rtts.keys.retainAll(members.keys)
        social = social.copy(presence = social.presence.filterKeys { it in members },
            ballots = social.ballots.filterKeys { it in members },
            votes = social.votes.mapValues { (_, voters) -> voters.filterKeys { it in members } })
    }
    private fun spendBudget(id: String): Boolean {
        if (id == host) return true
        val stamp = now()
        val old = budgets[id]
        val count = if (old == null || stamp - old.first >= 1000) 0 else old.second
        if (count >= 40) return false
        budgets[id] = (if (count == 0) stamp else requireNotNull(old).first) to (count + 1)
        return true
    }
    private fun rankQueue(id: String) {
        if (!social.democracy) return
        val prefix = queue.items.take(queue.index + 1)
        val sorted = queue.items.drop(queue.index + 1).sortedWith(
            compareBy<PartyTrack> { it.fromAutoplay }.thenByDescending { social.votes[it.videoId]?.size ?: 0 })
        val ranked = prefix + sorted
        if (ranked != queue.items) { list(ranked, queue.index); updateQueue(id); broadcast(sendQueue()); sendState() }
    }
    private fun socialAction(id: String, frame: JsonObject) {
        val value = frame.str("value").orEmpty()
        val action = frame.str("action").orEmpty()
        when (action) {
            "presence" -> {
                if (value !in setOf("listening", "buffering", "paused") || social.presence[id] == value) return
                social = social.copy(presence = social.presence + (id to value))
            }
            "vote" -> {
                if (queue.items.drop(queue.index + 1).none { it.videoId == value }) return
                val voters = social.votes[value].orEmpty()
                val changed = if (id in voters) voters - id else voters + (id to true)
                social = social.copy(votes = social.votes + (value to changed))
                rankQueue(id)
            }
            "ballot" -> {
                if (frame.str("pollId") != social.pollId || value !in social.options) return
                social = social.copy(ballots = social.ballots + (id to value))
            }
            "democracy" -> {
                if (id != host) return
                social = social.copy(democracy = value == "true")
                rankQueue(id)
            }
            "pin" -> {
                if (id != host || (value.isNotEmpty() && value !in messageOwners)) return
                social = social.copy(pin = value)
            }
            "poll" -> {
                if (id != host) return
                if (value == "close") social = social.copy(question = "", options = emptyList(), ballots = emptyMap(), pollId = "")
                else {
                    val options = when (value) {
                        "skip" -> listOf("Skip", "Keep playing")
                        "next" -> queue.items.drop(queue.index + 1).map { it.title.ifBlank { it.videoId } }.distinct().take(4)
                        else -> return
                    }
                    if (options.size < 2) return
                    social = social.copy(question = if (value == "skip") "Skip this song?" else "What should we play next?",
                        options = options, ballots = emptyMap(), pollId = java.util.UUID.randomUUID().toString())
                }
            }
            else -> return
        }
        sendSocial()
    }
    private fun update(id: String, track: PartyTrack? = playback.track, pos: Long = position(),
        playing: Boolean = playback.isPlaying, newTrack: Boolean = false) {
        val timestamp = now()
        playback = playback.copy(seq = playback.seq + 1, track = track, positionMs = pos.coerceIn(0, track?.durationMs?.takeIf { it > 0 } ?: Long.MAX_VALUE),
            isPlaying = playing && track != null, anchorMs = timestamp + if (playing && track != null) leadMs() else 0,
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
    private fun safe(track: PartyTrack): Boolean = (!NearbyAudio.isShared(track.videoId) || track.videoId == sharedAudio?.videoId) && track.videoId.matches(Regex("[A-Za-z0-9_-]{1,128}")) &&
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
            frame.num("rttMs")?.takeIf { it > 0 }?.let { raw ->
                val sample = raw.coerceAtMost(600L)
                rtts[id] = rtts[id]?.let { (it * 3 + sample) / 4 } ?: sample
            }
            receive(emit("pong") { put("clientMs", frame.num("clientMs") ?: 0); put("serverMs", now()) }); return
        }
        if (frame.str("type") == "social") { if (!frozen && spendBudget(id)) socialAction(id, frame); return }
        if (frame.str("type") == "syncQueue") { receive(sendQueue()); return }
        if (frame.str("type") == "leave" && id != host) {
            peers.remove(id); members.remove(id); chatFloor.remove(id); budgets.remove(id); lastMessage.keys.removeAll { it.first == id }; pruneSocial(); sendMembers(); sendSocial(); return
        }
        if (frame.str("type") == "nearbyChat") {
            val input = runCatching { json.decodeFromJsonElement(Whisper.serializer(), frame.getValue("event")) }.getOrNull() ?: return
            val durable = input.kind in setOf("message", "request", "lyric")
            fun reject() { if (durable) receive(emit("nearbyChatRejected") { put("id", input.id.take(80)) }) }
            if (input.kind !in setOf("message", "reaction", "typing", "delete", "request", "lyric")) return
            if (input.id.length !in 1..80 || input.text.length > 2000 || input.target.length > 80 ||
                input.title.length > 512 || input.artist.length > 512 ||
                (input.trackId.isNotBlank() && !input.trackId.matches(Regex("[A-Za-z0-9_-]{1,128}")))) { reject(); return }
            if (durable) {
                val old = chatHistory[input.id]?.second
                if (old != null) {
                    // Retries echo only to the authenticated original sender.
                    if (old.by == id) receive(emit("nearbyChat") { put("event", json.encodeToJsonElement(Whisper.serializer(), old)) })
                    else reject()
                    return
                }
                if (input.id in messageOwners) { reject(); return }
            }
            if (input.kind == "reaction" && input.text !in setOf("❤️", "🔥", "😭", "🫶", "✨", "🎶", "😂")) return
            if (input.kind == "delete" && messageOwners[input.target] != id && id != host) return
            val stamp = now()
            val rateKey = id to if (input.kind == "typing") "typing" else "chat"
            if (stamp - (lastMessage[rateKey] ?: -1000) < 100) { reject(); return }
            lastMessage[rateKey] = stamp
            val sharedTrack = playback.track?.takeIf { input.trackId.isNotBlank() && it.videoId == input.trackId }
            var event = Whisper(input.id, input.kind, by = id, name = members[id]?.displayName.orEmpty(),
                text = input.text, target = input.target,
                title = input.title.ifBlank { sharedTrack?.title.orEmpty() },
                artist = input.artist.ifBlank { sharedTrack?.artist.orEmpty() },
                trackId = input.trackId, burst = input.burst, host = id == host, clientId = input.id,
                dedicatee = members.values.firstOrNull { it.displayName == input.dedicatee }?.displayName.orEmpty(),
                playing = playback.track?.videoId.orEmpty(), song = playback.track?.title.orEmpty(),
                cover = sharedTrack?.thumbnailUrl,
                position = if (sharedTrack != null) position() else -1,
                sentAt = System.currentTimeMillis())
            if (durable) {
                messageOwners[input.id] = id
                if (messageOwners.size > 100) messageOwners.remove(messageOwners.keys.first())
                chatHistory[input.id] = (++chatSequence) to event
                if (chatHistory.size > 40) chatHistory.remove(chatHistory.keys.first())
            }
            if (input.kind == "reaction" && input.target.isNotBlank()) {
                val old = chatHistory[input.target] ?: return
                // No member can react to an entry from before admission.
                if (old.first < (chatFloor[id] ?: Long.MAX_VALUE)) return
                val next = if (old.second.reactions[id] == input.text) old.second.reactions - id
                    else old.second.reactions + (id to input.text)
                chatHistory[input.target] = old.first to old.second.copy(reactions = next)
                event = event.copy(reactions = next)
            }
            if (input.kind == "delete") {
                // Retain the ID as a bounded tombstone to avoid resurrecting a
                // deleted message through a late retry.
                chatHistory.remove(input.target)
            }
            broadcast(emit("nearbyChat") { put("event", json.encodeToJsonElement(Whisper.serializer(), event)) })
            return
        }
        if (frame.str("type") != "control" || frozen) return
        val action = frame.str("action") ?: return
        if (!spendBudget(id)) return
        if ((hostOnly || action in setOf("kick", "setMaxMembers", "setHostOnlyControl", "setNearbyLocked")) && id != host) {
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
                "setNearbyLocked" -> { locked = frame.flag("enabled"); sendMembers() }
                "kick" -> {
                    val target = frame.str("memberId") ?: return
                    if (target == host) return
                    peers.remove(target)?.invoke(emit("bye") { put("reason", "kicked") })
                    members.remove(target); chatFloor.remove(target); budgets.remove(target); lastMessage.keys.removeAll { it.first == target }; pruneSocial(); sendMembers(); sendSocial()
                }
                else -> return
            }
        } catch (_: Exception) { error("Invalid or unsupported nearby room control."); return }
        if (oldQueue != queue.seq) {
            val upcomingIds = queue.items.drop(queue.index + 1).map { it.videoId }.toSet()
            val pruned = social.votes.filterKeys { it in upcomingIds }
            if (pruned != social.votes) { social = social.copy(votes = pruned); sendSocial() }
            broadcast(sendQueue())
        }
        if (oldPlayback != playback) sendState()
        broadcast(emit("activity") {
            put("action", action); put("by", members[id]?.displayName ?: "Listener"); put("atMs", System.currentTimeMillis()); put("detail", "")
        })
    }
}

