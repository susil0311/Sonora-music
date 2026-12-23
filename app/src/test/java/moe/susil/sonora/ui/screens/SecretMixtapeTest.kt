package moe.susil.sonora.ui.screens

import kotlinx.coroutines.runBlocking
import moe.susil.sonora.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SecretMixtapeTest {
    @Test
    fun `stable sleeves are bounded for long remote collections`() {
        val entries = SecretMixtapeState().entries
        assertEquals(true, shouldReserveSleeveText(entries, null, null, null))
        assertEquals(false, shouldReserveSleeveText(List(9) { entries.first() }, null, null, null))
        assertEquals(false, shouldReserveSleeveText(listOf(entries.first().copy(message = "a".repeat(241))), null, null, null))
        assertEquals(false, shouldReserveSleeveText(entries, "a".repeat(241), null, null))
    }

    @Test
    fun `sleeve removes only trailing soundtrack credits`() {
        assertEquals("Song", sessionDisplayTitle("""Song (From "Bheema")"""))
        assertEquals("Song", sessionDisplayTitle("Song [from “Bheema”]"))
        assertEquals("Song (Live)", sessionDisplayTitle("Song (Live)"))
        assertEquals("(From Here)", sessionDisplayTitle("(From Here)"))
    }

    @Test
    fun `only a live published response may replace the built-in tape`() {
        assertTrue(isLiveMixtapeResponse(true, "stored"))
        for (source in listOf("stored-stale", "default", "fallback-error", "unconfigured", null)) {
            assertFalse(isLiveMixtapeResponse(true, source))
        }
        assertFalse(isLiveMixtapeResponse(false, "stored"))
    }

    private fun defaultSongs(metadata: Map<String, Song> = emptyMap()): List<Song> {
        val state = SecretMixtapeState(metadata = metadata)
        return state.entries.map { state.displaySong(it.song) }
    }

    @Test
    fun `the original opener and encores are playable without a metadata lookup`() {
        val queue = defaultSongs()
        assertEquals(listOf("_Z6wxp-WPjw", "CTQvEx3ajJA", "VuhgLQUE0aQ", "dEppEN9N11E", "lkMHudxfO0M", "-nBQFsq9UjQ"), queue.map { it.videoId })
        assertEquals(listOf("Munbe Vaa", "Ennamo Edho", "Hosanna", "Oru Paarvaiyil", "Naan Un", "Mudhal Mazhai"), queue.map { it.title })
    }

    @Test
    fun `metadata enriches an exact match and leaves other tracks intact`() {
        val opener = Song("_Z6wxp-WPjw", "Munbe Vaa", "A.R. Rahman", "cover")
        val mismatch = Song("different-id", "Different song", "Other artist", null)
        val queue = defaultSongs(mapOf(opener.videoId to opener, "lkMHudxfO0M" to mismatch))

        assertSame(opener, queue.first())
        assertEquals("dEppEN9N11E", queue[3].videoId)
        assertEquals("Oru Paarvaiyil", queue[3].title)
        assertEquals("lkMHudxfO0M", queue[4].videoId)
        assertEquals("Naan Un", queue[4].title)
        assertEquals("Mudhal Mazhai", queue[5].title)
    }

    @Test
    fun `stream check keeps the selected credits and rejects failed playback`() = runBlocking {
        val selected = defaultSongs().first()
        assertSame(selected, prepareMixtapeTrack(selected) { it == selected.videoId })
        assertNull(prepareMixtapeTrack(selected) { false })
        assertNull(prepareMixtapeTrack(selected) { throw java.io.IOException() })
    }

    @Test
    fun `parseRemoteMixtapeJson parses custom tracks and notes`() {
        val json = """
            {
              "title": "Late Night Mix",
              "subtitle": "Fresh pick",
              "intro": "Custom intro",
              "caption": "Custom caption",
              "tracks": [
                { "videoId": "abc123def45", "title": "Track One", "artist": "Artist A", "note": "Track note", "message": " A private message " },
                { "videoId": "   ", "title": "Skipped", "artist": "Nobody" },
                { "videoId": "xyz987uvw65", "title": "Track Two", "artist": "Artist B" }
              ]
            }
        """.trimIndent()

        val parsed = parseRemoteMixtapeJson(json)
        assertNotNull(parsed)
        assertEquals("Late Night Mix", parsed!!.title)
        assertEquals(2, parsed.entries.size)
        assertEquals("abc123def45", parsed.entries[0].song.videoId)
        assertEquals("Track note", parsed.entries[0].note)
        assertEquals("A private message", parsed.entries[0].message)
        assertNull(parsed.entries[1].note)
        assertNull(parsed.entries[1].message)
    }

    @Test
    fun `every built-in song has a unique long message and custom edits win`() {
        val tape = SecretMixtapeState()
        val resources = tape.entries.map { defaultTrackMessageResource(it.song.videoId) }
        assertEquals(6, resources.distinct().size)
        val first = tape.entries.first()
        val next = tape.entries[1]
        assertEquals("Collection introduction", trackMessageOverride(first, "Collection introduction", true))
        assertNull(trackMessageOverride(next, "Collection introduction", false))
        assertEquals("Private message", trackMessageOverride(next.copy(message = "Private message"), "Collection introduction", false))
        assertEquals("Private message", trackMessageOverride(first.copy(message = "Private message"), "Collection introduction", true))
        assertNull(trackMessageOverride(first, "I was supposed to keep these songs a secret. But I think I can trust you.", true))
    }

    @Test
    fun `artwork fetch skips cached tracks and resolves duplicate sleeves once`() = runBlocking {
        val (first, second) = defaultSongs()
        val session = SecretMixtapeState(
            entries = listOf(first, second, second).map { MixtapeEntry(it) },
            metadata = mapOf(first.videoId to first),
        )
        val requests = mutableListOf<String>()
        SecretMixtapeRepository.loadArtwork(session, { requests += it; second }) { batch ->
            assertEquals(mapOf(second.videoId to second), batch)
        }
        assertEquals(listOf(second.videoId), requests)
    }

    @Test
    fun `SecretMixtapeRepository preload fetches remote feed and metadata`() = runBlocking {
        SecretMixtapeRepository.preload(
            endpointUrl = "https://example.vercel.app/api/mixtape",
            fetchRemote = {
                """
                {
                  "title": "Remote Tape",
                  "tracks": [
                    { "videoId": "remote12345", "title": "Remote Song", "artist": "Dev Pick" }
                  ]
                }
                """.trimIndent()
            },
        )
        SecretMixtapeRepository.loadArtwork(SecretMixtapeRepository.state.value, { id ->
            Song(id, "Remote Song", "Dev Pick", "cover-url")
        }) { }

        val current = SecretMixtapeRepository.state.value
        assertEquals("Remote Tape", current.title)
        assertEquals(1, current.entries.size)
        assertEquals("cover-url", current.metadata["remote12345"]?.thumbnailUrl)
    }

    @Test
    fun `normalizeMixtapeEndpointUrl appends api mixtape for bare vercel origin`() {
        assertNull(normalizeMixtapeEndpointUrl("   "))
        assertEquals(
            "https://sonora-mixtape.vercel.app/api/mixtape",
            normalizeMixtapeEndpointUrl("https://sonora-mixtape.vercel.app"),
        )
        assertEquals(
            "https://sonora-mixtape.vercel.app/api/mixtape",
            normalizeMixtapeEndpointUrl("https://sonora-mixtape.vercel.app/"),
        )
        assertEquals(
            "https://sonora-mixtape.vercel.app/api/mixtape",
            normalizeMixtapeEndpointUrl("https://sonora-mixtape.vercel.app/api/mixtape"),
        )
    }

    @Test
    fun `the six default tracks play in sleeve order`() {
        val tape = SecretMixtapeState()
        val songs = tape.entries.map { it.song }
        val queue = playbackTape(tape, 0, songs.first())
        assertEquals(songs, queue)
        assertEquals(songs.drop(3), playbackTape(tape, 3, songs[3]))
        assertEquals(songs.takeLast(1), playbackTape(tape, songs.lastIndex, songs.last()))
    }

    @Test
    fun `remote playback starts at the selected occurrence and respects the editor order`() {
        val (a, b, c) = defaultSongs()
        val songs = listOf(a, b, a, c, b, a)
        val tape = SecretMixtapeState(entries = songs.map { MixtapeEntry(it) })
        assertEquals(songs.drop(2), playbackTape(tape, 2, a))
        assertEquals(emptyList<Song>(), playbackTape(tape, 2, b))
    }

    @Test
    fun `failed refresh returns defaults and new playlists prune old artwork`() = runBlocking {
        suspend fun refresh(json: String?) {
            SecretMixtapeRepository.preload(
                endpointUrl = "https://example.org",
                fetchRemote = { json },
            )
            SecretMixtapeRepository.loadArtwork(SecretMixtapeRepository.state.value, { id ->
                Song(id, id, "", "art")
            }) { }
        }
        refresh("""{"tracks":[{"videoId":"abc123def45"}]}""")
        refresh(null)
        assertEquals(defaultSongs().map { it.videoId }, SecretMixtapeRepository.state.value.entries.map { it.song.videoId })
        assertEquals("local", SecretMixtapeRepository.state.value.source)
        refresh("""{"tracks":[]}""")
        assertEquals(defaultSongs().map { it.videoId }, SecretMixtapeRepository.state.value.entries.map { it.song.videoId })
        refresh("""{"tracks":[{"videoId":"xyz987uvw65"}]}""")
        assertEquals(setOf("xyz987uvw65"), SecretMixtapeRepository.state.value.metadata.keys)
    }

    @Test
    fun `published labels ordering and credits survive enrichment`() {
        val tape = requireNotNull(parseRemoteMixtapeJson("""
            {"labels":{"sessions_confirmation_message":"See you soon"},"shuffleAfter":2,
             "tracks":[{"videoId":"abc123def45","title":"My title","artist":"My artist","note":"Listen"},
                       {"videoId":"xyz987uvw65","title":"Second"}]}
        """)).copy(metadata = mapOf("abc123def45" to Song("abc123def45", "Other", "Other", "art")))
        val selected = tape.displaySong(tape.entries.first().song)
        assertEquals("My title", selected.title)
        assertEquals("My artist", selected.artist)
        assertEquals("art", selected.thumbnailUrl)
        assertEquals("Listen", tape.entries.first().note)
        assertEquals("See you soon", tape.labels["sessions_confirmation_message"])
        assertEquals(2, tape.shuffleAfter)
        assertEquals(listOf("My title", "Second"), playbackTape(tape, 0, selected).map { it.title })
    }

    @Test
    fun `session identity follows duplicate sleeves and ignores an ordinary queue`() {
        val (a, b) = defaultSongs()
        val tape = SecretMixtapeState(entries = listOf(a, b, a).map { MixtapeEntry(it) })
        val queue = playbackTape(tape, 0, a, java.util.UUID.randomUUID())
        assertEquals(listOf(0, 1, 2), queue.map { tape.playingPage(it) })
        assertNull(tape.playingPage(a.copy(queueEntryId = java.util.UUID.randomUUID().toString())))
        assertNull(tape.playingPage(queue.first().copy(videoId = b.videoId)))
        assertNull(tape.copy(entries = tape.entries.dropLast(1)).playingPage(queue.first()))
    }

    @Test
    fun `unreachable and malformed backend return defaults once and a later opening can load live tracks`() = runBlocking {
        val endpoint = "https://fallback.example.org"
        val snapshots = mutableListOf<SecretMixtapeState>()
        var requests = 0
        suspend fun refresh(fetch: suspend () -> String?) {
            SecretMixtapeRepository.preload(
                endpointUrl = endpoint,
                fetchRemote = { requests++; fetch() },
                onReady = { snapshots += it },
            )
        }
        refresh { """{"title":"Custom tape","tracks":[{"videoId":"abc123def45"}]}""" }
        refresh { throw java.io.IOException("offline") }
        refresh { "not JSON" }
        assertEquals(3, requests)
        assertEquals("Custom tape", snapshots[0].title)
        for (fallback in snapshots.drop(1)) {
            assertEquals("local", fallback.source)
            assertNull(fallback.title)
            assertEquals(defaultSongs().map { it.videoId }, fallback.entries.map { it.song.videoId })
            assertTrue(fallback.labels.isEmpty())
        }
        refresh { """{"tracks":[{"videoId":"abc123def45"}]}""" }
        assertEquals(4, requests)
        assertEquals("server", snapshots.last().source)
    }

    @Test
    fun `profile refresh accepts display fields without fetching track metadata`() = runBlocking {
        SecretMixtapeRepository.preload(
            endpointUrl = "https://profile.example.org",
            fetchRemote = { """{"tracks":[{"videoId":"abc123def45"}],"labels":{"sessions_creator_name":"Susil"}}""" },
        )
        assertEquals(emptyMap<String, Song>(), SecretMixtapeRepository.state.value.metadata)
        assertEquals("Susil", SecretMixtapeRepository.state.value.labels["sessions_creator_name"])
    }

    @Test
    fun `profile photos require HTTPS and social links must match their service`() {
        assertEquals("https://t.me/sonora", profileUrl("https://t.me/sonora", "t.me"))
        assertNull(profileUrl("http://example.com/portrait.jpg"))
        assertNull(profileUrl("https://example.org/sonora", "t.me"))
        assertNull(profileUrl("https://instagram.com/music/a", "instagram.com"))
    }

    @Test
    fun `reopening reuses artwork but still fetches current remote text`() = runBlocking {
        val endpoint = "https://warm-mixtape.example.org"
        var reads = 0
        var artworkReads = 0
        val id = "abc123def45"
        suspend fun refresh(title: String) {
            SecretMixtapeRepository.preload(endpointUrl = endpoint, fetchRemote = {
                reads++
                """{"title":"$title","tracks":[{"videoId":"$id"}]}"""
            })
        }
        refresh("First")
        val snapshot = SecretMixtapeRepository.state.value
        val cover = Song(id, "Song", "Artist", "cover")
        SecretMixtapeRepository.loadArtwork(snapshot, { artworkReads++; cover }) { }
        val batches = mutableListOf<Map<String, Song>>()
        SecretMixtapeRepository.loadArtwork(snapshot, { artworkReads++; cover }) { batches += it }
        assertEquals(1, artworkReads)
        assertEquals(mapOf(id to cover), batches.single())
        refresh("New text")
        assertEquals(2, reads)
        assertEquals("New text", SecretMixtapeRepository.state.value.title)
        assertEquals(cover, SecretMixtapeRepository.state.value.metadata[id])
    }
}
