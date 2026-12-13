package moe.susil.sonora.data.listentogether

import org.junit.Assert.assertEquals
import org.junit.Test

class WhispersTest {
    @Test fun historyAndUnreadFollowMessageIds() {
        val room = WhisperRoom()
        room.restore(listOf(Whisper("a", "message")))
        room.receive(Whisper("b", "message", "me"), "me")
        repeat(2) { room.receive(Whisper("c", "message", "other"), "me") }
        room.receive(Whisper("d", "reaction"), "me")
        assertEquals(3, room.history.value.entries.size)
        assertEquals(1, room.history.value.unread)
        room.receive(Whisper("e", "delete", target = "c"), "me")
        assertEquals(0, room.history.value.unread)
        repeat(45) { room.receive(Whisper(it.toString(), "message", "other"), "me") }
        assertEquals("5", room.history.value.entries.first().id)
        assertEquals(40, room.history.value.unread)
        room.markRead()
        assertEquals(0, room.history.value.unread)
    }
}
