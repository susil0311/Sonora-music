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
        now += 46_000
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
}
