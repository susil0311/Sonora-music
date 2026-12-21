package moe.susil.sonora.data.listentogether

import kotlinx.serialization.json.*
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.*
import org.junit.Test

class NearbyRoomTest {
    private var now = 1000L
    private val room = NearbyRoom("ABCDEF", "host", "Host", 3) { now }
    private class Client {
        val messages = mutableListOf<JsonObject>()
        val receive: (JsonObject) -> Unit = { messages.add(it); Unit }
        fun last(type: String) = messages.last { it["type"]?.jsonPrimitive?.content == type }
    }
    private val host = Client()
    private val guest = Client()
    init {
        assertTrue(room.attach("host", "Host", host.receive))
        assertTrue(room.attach("guest", "Guest", guest.receive))
    }
    private fun control(id: String, client: Client, action: String, extra: JsonObjectBuilder.() -> Unit = {}) {
        room.command(id, buildJsonObject { put("type", "control"); put("action", action); extra() }, client.receive)
    }
    private fun playback(c: Client) = Json.decodeFromJsonElement(PartyPlayback.serializer(), c.last("state").getValue("playback"))
    private fun track(id: String) = PartyTrack(id, durationMs = 120_000)
    private fun select(id: String = "host", client: Client = host, track: PartyTrack = track("video123")) =
        control(id, client, "setTrack") {
            put("track", Json.encodeToJsonElement(PartyTrack.serializer(), track))
            put("isPlaying", true)
            put("positionMs", 1000)
        }

    @Test fun sharedClockAndQueueDoNotRestartPlayback() {
        select()
        val playing = playback(host)
        assertEquals(1150L, playing.anchorMs)
        now = 2150
        control("host", host, "setQueue") {
            put("queue", Json.encodeToJsonElement(ListSerializer(PartyTrack.serializer()), listOf(track("video123"), track("video456"))))
            put("queueIndex", 0)
        }
        val queued = playback(guest)
        assertEquals(playing.anchorMs, queued.anchorMs)
        assertEquals(2000L, queued.effectivePositionMs)
        assertEquals(2, queued.queueLength)
        control("guest", guest, "next")
        assertEquals("video456", playback(host).track?.videoId)
    }

    @Test fun lockRejectsGuestControlsAndLocalPaths() {
        select()
        control("host", host, "setHostOnlyControl") { put("enabled", true) }
        control("guest", guest, "pause")
        assertEquals("Only the host can use this control.", guest.last("error")["message"]?.jsonPrimitive?.content)
        assertTrue(playback(host).isPlaying)
        select(track = track("content://private/music.mp3"))
        assertEquals("video123", playback(host).track?.videoId)
    }

    @Test fun reconnectRestoresSnapshotAndRejectsOldConnection() {
        select()
        room.disconnect("guest", guest.receive)
        val resumed = Client()
        assertTrue(room.attach("guest", "Guest", resumed.receive))
        val snap = Json.decodeFromJsonElement(PartySnapshot.serializer(), resumed.last("welcome").getValue("party"))
        assertEquals("video123", snap.playback.track?.videoId)
        control("guest", guest, "pause") // stale transport
        assertTrue(playback(host).isPlaying)
        control("guest", resumed, "pause")
        assertFalse(playback(host).isPlaying)
        room.disconnect("guest", resumed.receive)
        now += 76_000
        room.expire()
        assertFalse(room.contains("guest"))
    }

    @Test fun publicChatUsesAuthenticatedSender() {
        val event = Whisper("message-id", "message", by = "host", name = "Impostor", text = "Hi")
        room.command("guest", buildJsonObject {
            put("type", "nearbyChat"); put("event", Json.encodeToJsonElement(Whisper.serializer(), event))
        }, guest.receive)
        val received = Json.decodeFromJsonElement(Whisper.serializer(), host.last("nearbyChat").getValue("event"))
        assertEquals("guest", received.by)
        assertEquals("Guest", received.name)
    }

    @Test fun capacityAndKickAreEnforcedByHost() {
        val extra = Client()
        assertTrue(room.attach("extra", "Extra", extra.receive))
        assertFalse(room.attach("overflow", "Overflow", Client().receive))
        control("guest", guest, "kick") { put("memberId", "host") }
        assertTrue(room.contains("host"))
        control("host", host, "kick") { put("memberId", "guest") }
        assertEquals("kicked", guest.last("bye")["reason"]?.jsonPrimitive?.content)
        assertFalse(room.contains("guest"))
    }

    @Test fun lockedRoomAllowsExistingReconnectionOnly() {
        control("host", host, "setNearbyLocked") { put("enabled", true) }
        assertFalse(room.canJoin("new"))
        room.disconnect("guest", guest.receive)
        assertTrue(room.canJoin("guest"))
        assertTrue(room.attach("guest", "Guest", Client().receive))
    }

    @Test fun adaptiveLeadIsBounded() {
        room.command("guest", buildJsonObject {
            put("type", "ping"); put("clientMs", now); put("rttMs", 100000)
        }, guest.receive)
        select()
        assertEquals(now + 450L, playback(host).anchorMs)
    }

    @Test fun plannedHandoffKeepsTrackAndQueue() {
        select()
        control("host", host, "setQueue") {
            put("queue", Json.encodeToJsonElement(ListSerializer(PartyTrack.serializer()), listOf(track("video123"), track("video456"))))
            put("queueIndex", 0)
        }
        val snap = room.freezeForTransfer()
        val successor = NearbyRoom("ABCDEF", "guest", "Guest", 3) { now + 5000 }
        successor.restoreTransfer(snap, false, PartySocial())
        val promoted = Client()
        assertTrue(successor.attach("guest", "Guest", promoted.receive))
        val welcome = promoted.last("welcome")
        val restored = Json.decodeFromJsonElement(PartySnapshot.serializer(), welcome.getValue("party"))
        val you = Json.decodeFromJsonElement(PartyMember.serializer(), welcome.getValue("you"))
        assertTrue(you.isHost)
        assertEquals("video123", restored.playback.track?.videoId)
        assertEquals(snap.queue, restored.queue)
        assertFalse(successor.contains("host"))
    }

    @Test fun democracyRanksUpcomingWithoutInterruptingCurrentTrack() {
        select()
        control("host", host, "setQueue") {
            put("queue", Json.encodeToJsonElement(ListSerializer(PartyTrack.serializer()), listOf(track("video123"), track("video456"), track("video789"))))
            put("queueIndex", 0)
        }
        fun social(id: String, client: Client, action: String, value: String) = room.command(id, buildJsonObject {
            put("type", "social"); put("action", action); put("value", value)
        }, client.receive)
        social("host", host, "democracy", "true")
        social("guest", guest, "vote", "video789")
        val updated = Json.decodeFromJsonElement(PartyQueue.serializer(), host.last("queue").getValue("queue"))
        assertEquals(listOf("video123", "video789", "video456"), updated.items.map { it.videoId })
        assertEquals("video123", playback(host).track?.videoId)
    }
    @Test fun zeroDurationDoesNotStopThePlayhead() {
        select(track = PartyTrack("video123", durationMs = 0))
        now = 2150
        room.heartbeat()
        assertEquals(2000L, playback(host).effectivePositionMs)
    }

    @Test fun reconnectHistoryDoesNotRevealMessagesFromBeforeJoining() {
        fun chat(id: String, client: Client, event: Whisper) {
            now += 200
            room.command(id, buildJsonObject {
                put("type", "nearbyChat")
                put("event", Json.encodeToJsonElement(Whisper.serializer(), event))
            }, client.receive)
        }
        fun history(client: Client) = Json.decodeFromJsonElement(ListSerializer(Whisper.serializer()),
            client.last("nearbyChatHistory").getValue("entries"))

        val original = Whisper("first", "message", text = "Before the new listener")
        chat("host", host, original)
        val newcomer = Client()
        assertTrue(room.attach("new", "New", newcomer.receive))
        assertTrue(history(newcomer).isEmpty())
        room.disconnect("guest", guest.receive)
        chat("host", host, Whisper("second", "message", text = "While guest was away"))
        chat("host", host, Whisper("react", "reaction", text = "❤️", target = "second"))
        chat("host", host, Whisper("remove", "delete", target = "first"))
        val resumed = Client()
        assertTrue(room.attach("guest", "Guest", resumed.receive))
        assertEquals(listOf("second"), history(resumed).map { it.id })
        assertEquals("❤️", history(resumed).single().reactions["host"])
        val before = resumed.messages.count { it["type"]?.jsonPrimitive?.content == "nearbyChat" }
        chat("host", host, Whisper("second", "message", text = "Duplicate"))
        assertEquals(before, resumed.messages.count { it["type"]?.jsonPrimitive?.content == "nearbyChat" })
        assertEquals("While guest was away",
            Json.decodeFromJsonElement(Whisper.serializer(), host.last("nearbyChat").getValue("event")).text)
        room.disconnect("new", newcomer.receive)
        val lateResume = Client()
        assertTrue(room.attach("new", "New", lateResume.receive))
        assertEquals(listOf("second"), history(lateResume).map { it.id })
    }

    @Test fun disconnectedSlowMemberDoesNotDelayStart() {
        room.command("guest", buildJsonObject {
            put("type", "ping"); put("clientMs", now); put("rttMs", 600)
        }, guest.receive)
        room.disconnect("guest", guest.receive)
        select()
        assertEquals(now + 150L, playback(host).anchorMs)
    }

}

