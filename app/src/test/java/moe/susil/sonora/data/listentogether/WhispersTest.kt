package moe.susil.sonora.data.listentogether

import org.junit.Assert.assertEquals
import org.junit.Test

class WhispersTest {
    @Test fun chatDisconnectKeepsPlaybackAuthority() {
        val playing = ListenTogether.State(code = "ABC123", connection = ListenTogether.Connection.LIVE)
        assertEquals(true, playing.canSyncPlayback)
        assertEquals(false, playing.canMessage)
        val restored = playing.copy(chatConnected = true)
        assertEquals(true, restored.canMessage)
        assertEquals(false, restored.copy(connection = ListenTogether.Connection.CONNECTING).canMessage)
    }

    @Test fun compactUpdatesAreAbsoluteAndScopedToCurrentPoll() {
        val room = WhisperRoom()
        room.configure(PartySocial(question = "Next?", pollId = "new"))
        room.applyPatch("presence", "a", "paused", false, null)
        repeat(2) { room.applyPatch("vote", "a", "song", true, null) }
        assertEquals(mapOf("a" to true), room.social.value?.votes?.get("song"))
        room.applyPatch("vote", "a", "song", false, null)
        room.applyPatch("ballot", "a", "yes", false, "new")
        room.applyPatch("ballot", "a", "no", false, "old")
        assertEquals("yes", room.social.value?.ballots?.get("a"))
        assertEquals("paused", room.social.value?.presence?.get("a"))
        assertEquals(0, room.social.value?.votes?.size)
    }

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

    @Test fun reconnectRestoresMissedMessagesAndConfirmsPendingSend() {
        val room = WhisperRoom()
        val outgoing = Whisper("client", "message", text = "hello")
        room.sending(outgoing)
        room.fail(outgoing)
        assertEquals(setOf("client"), room.failed.value)
        room.toggleMute("quiet")
        room.restore(listOf(
            Whisper("a", "message", "me", clientId = "client"),
            Whisper("b", "message", "quiet"),
            Whisper("c", "message", "other"),
        ), "me", reconnect = true)
        assertEquals(0, room.pending.value.size)
        assertEquals(0, room.failed.value.size)
        assertEquals(setOf("c"), room.history.value.unreadIds)
        room.receive(Whisper("d", "reaction", "other", target = "a", reactions = mapOf("other" to "🔥")), "me")
        assertEquals("🔥", room.history.value.entries.first().reactions["other"])
        room.toggleMute("other")
        assertEquals(0, room.history.value.unread)
    }

    @Test fun directMessagesStayOutOfHistoryAndExpireOnHostChange() {
        val room = WhisperRoom()
        val dm = Whisper("d", "direct", "peer", recipient = "me", text = "private")
        room.receive(dm, "me")
        assertEquals(0, room.direct.value.unread)
        room.configure(PartySocial(privateChat = true, generation = "1"))
        room.receive(dm, "stranger")
        assertEquals(0, room.direct.value.unread)
        room.receive(dm, "me")
        assertEquals(1, room.direct.value.unread)
        assertEquals(0, room.history.value.entries.size)
        room.configure(PartySocial(privateChat = true, generation = "2"))
        assertEquals(0, room.direct.value.entries.size)
        room.receive(dm, "me")
        room.configure(PartySocial())
        assertEquals(0, room.direct.value.entries.size)
    }

    @Test fun recapCountsTracksOncePerTransitionAndExcludesPrivateMessages() {
        val stats = SessionStats()
        val playback = PartyPlayback(track = PartyTrack("a", "First"), isPlaying = true)
        stats.observe(playback, emptyList())
        stats.observe(playback, emptyList())
        stats.record(Whisper("r", "reaction", text = "❤️"), emptyList())
        stats.record(Whisper("p", "direct", text = "secret", position = 1200), emptyList())
        stats.observe(playback.copy(track = PartyTrack("b", "Second")), emptyList())
        val summary = checkNotNull(stats.finish())
        assertEquals(2, summary.plays)
        assertEquals("First", summary.favourite)
        assertEquals(0, summary.moments.size)
    }

    @Test fun mostPlayedCountsReturnsButIgnoresPauseAndDuplicateState() {
        val stats = SessionStats()
        val first = PartyPlayback(track = PartyTrack("a", "First"), isPlaying = true)
        val second = first.copy(track = PartyTrack("b", "Second"))
        listOf(first, first.copy(isPlaying = false), first, second, first, first).forEach {
            stats.observe(it, emptyList())
        }
        val recap = checkNotNull(stats.finish())
        assertEquals(mapOf("a" to 2, "b" to 1), recap.playCounts)
        assertEquals(3, recap.plays)
        assertEquals(2, recap.tracks.size)
    }

    @Test fun receiptRecoversLostEchoWithoutExposingTextInRoom() {
        val room = WhisperRoom()
        room.configure(PartySocial(privateChat = true, generation = "one"))
        val item = Whisper("local", "direct", clientId = "local", recipient = "peer", text = "private")
        room.sending(item)
        room.receive(Whisper("local", "rejected"), "me")
        assertEquals(setOf("local"), room.failed.value)
        room.receipt("me", "other", "remote", "local", 12L, true)
        assertEquals(1, room.pending.value.size)
        repeat(2) { room.receipt("me", "peer", "remote", "local", 12L, true) }
        room.fail(item)
        assertEquals(0, room.pending.value.size)
        assertEquals(0, room.failed.value.size)
        assertEquals("private", room.direct.value.entries.single().text)
        assertEquals(setOf("remote"), room.delivered.value)
        assertEquals(0, room.history.value.entries.size)
    }

    @Test fun threadsHaveSeparateLimitsAndDraftsExpireWithMembership() {
        val room = WhisperRoom()
        room.configure(PartySocial(privateChat = true, generation = "one"))
        room.saveDraft("", "public")
        room.saveDraft("a", "secret")
        room.receive(Whisper("b1", "direct", "b", recipient = "me"), "me")
        repeat(50) { n ->
            repeat(2) { room.receive(Whisper("a$n", "direct", "a", recipient = "me"), "me") }
        }
        assertEquals(41, room.direct.value.unread)
        room.retainPeers(setOf("me", "b"))
        assertEquals(1, room.direct.value.unread)
        assertEquals("", room.draft("a"))
        room.saveDraft("b", "secret")
        room.sending(Whisper("pending", "direct", recipient = "b"))
        room.configure(PartySocial(privateChat = true, generation = "two"))
        assertEquals("", room.draft("b"))
        assertEquals(0, room.pending.value.size)
        assertEquals("public", room.draft())
    }
}
