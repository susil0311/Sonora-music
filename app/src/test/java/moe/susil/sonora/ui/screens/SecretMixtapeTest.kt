package moe.susil.sonora.ui.screens

import kotlinx.coroutines.runBlocking
import moe.susil.sonora.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SecretMixtapeTest {
    @Test
    fun `the original opener and encores are playable without a metadata lookup`() {
        val queue = mixtapeQueue(emptyMap())
        assertEquals(listOf("_Z6wxp-WPjw", "CTQvEx3ajJA", "VuhgLQUE0aQ", "lkMHudxfO0M", "-nBQFsq9UjQ"), queue.map { it.videoId })
        assertEquals(listOf("Munbe Vaa", "Ennamo Edho", "Hosanna", "Naan Un", "Mudhal Mazhai"), queue.map { it.title })
    }

    @Test
    fun `metadata enriches an exact match and leaves other tracks intact`() {
        val opener = Song("_Z6wxp-WPjw", "Munbe Vaa", "A.R. Rahman", "cover")
        val mismatch = Song("different-id", "Different song", "Other artist", null)
        val queue = mixtapeQueue(mapOf(opener.videoId to opener, "lkMHudxfO0M" to mismatch))

        assertSame(opener, queue.first())
        assertEquals("lkMHudxfO0M", queue[3].videoId)
        assertEquals("Naan Un", queue[3].title)
        assertEquals("Mudhal Mazhai", queue[4].title)
    }

    @Test
    fun `prepareMixtapeQueue resolves missing metadata and verifies opener stream`() = runBlocking {
        val enrichedOpener = Song("_Z6wxp-WPjw", "Munbe Vaa", "A.R. Rahman", "art")
        val queue = prepareMixtapeQueue(
            metadata = emptyMap(),
            fetchSong = { id -> if (id == "_Z6wxp-WPjw") enrichedOpener else null },
            verifyStream = { id -> id == "_Z6wxp-WPjw" },
        )

        assertNotNull(queue)
        assertSame(enrichedOpener, queue!!.first())
        assertEquals(listOf("_Z6wxp-WPjw", "CTQvEx3ajJA", "VuhgLQUE0aQ", "lkMHudxfO0M", "-nBQFsq9UjQ"), queue.map { it.videoId })
    }

    @Test
    fun `prepareMixtapeQueue returns null when opener stream is unavailable`() = runBlocking {
        val queue = prepareMixtapeQueue(
            metadata = emptyMap(),
            fetchSong = { null },
            verifyStream = { false },
        )

        assertNull(queue)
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
                { "videoId": "abc123def45", "title": "Track One", "artist": "Artist A", "note": "Track note" },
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
        assertNull(parsed.entries[1].note)
    }

    @Test
    fun `prepareMixtapeTrack enriches missing art and verifies stream`() = runBlocking {
        val seed = Song("lkMHudxfO0M", "Naan Un", "A.R. Rahman", null)
        val enriched = Song("lkMHudxfO0M", "Naan Un", "A.R. Rahman, Arijit Singh", "art-url")

        val resolved = prepareMixtapeTrack(
            song = seed,
            metadata = emptyMap(),
            fetchSong = { id -> if (id == "lkMHudxfO0M") enriched else null },
            verifyStream = { id -> id == "lkMHudxfO0M" },
        )

        assertSame(enriched, resolved)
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
            fetchSong = { id -> Song(id, "Remote Song", "Dev Pick", "cover-url") },
        )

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
    fun `the first three tracks stay fixed and encores appear once`() {
        val tape = SecretMixtapeState()
        val songs = tape.entries.map { it.song }
        val queue = playbackTape(tape, 0, songs.first())
        assertEquals(songs.take(3), queue.take(3))
        assertEquals(songs.size, queue.size)
        assertEquals(songs.drop(3).toSet(), queue.drop(3).toSet())
        assertEquals(songs.takeLast(1), playbackTape(tape, songs.lastIndex, songs.last()))
    }

    @Test
    fun `remote playback starts at the selected occurrence and respects the editor order`() {
        val (a, b, c) = mixtapeQueue(emptyMap())
        val songs = listOf(a, b, a, c, b, a)
        val tape = SecretMixtapeState(entries = songs.map { MixtapeEntry(it) })
        assertEquals(songs.drop(2), playbackTape(tape, 2, a))
        assertEquals(emptyList<Song>(), playbackTape(tape, 2, b))
    }

    @Test
    fun `failed refresh retains good data and new playlists prune old artwork`() = runBlocking {
        suspend fun refresh(json: String?) {
            SecretMixtapeRepository.preload(
                endpointUrl = "https://example.org",
                fetchRemote = { json },
                fetchSong = { id -> Song(id, id, "", "art") },
            )
        }
        refresh("""{"tracks":[{"videoId":"abc123def45"}]}""")
        refresh(null)
        refresh("""{"tracks":[]}""")
        assertEquals("abc123def45", SecretMixtapeRepository.state.value.entries.single().song.videoId)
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
        val (a, b) = mixtapeQueue(emptyMap())
        val tape = SecretMixtapeState(entries = listOf(a, b, a).map { MixtapeEntry(it) })
        val queue = playbackTape(tape, 0, a, java.util.UUID.randomUUID())
        assertEquals(listOf(0, 1, 2), queue.map { tape.playingPage(it) })
        assertNull(tape.playingPage(a.copy(queueEntryId = java.util.UUID.randomUUID().toString())))
        assertNull(tape.playingPage(queue.first().copy(videoId = b.videoId)))
        assertNull(tape.copy(entries = tape.entries.dropLast(1)).playingPage(queue.first()))
    }

    @Test
    fun `failed refresh signals retry and success clears it before artwork loads`() = runBlocking {
        val events = mutableListOf<String>()
        suspend fun refresh(raw: String?) {
            SecretMixtapeRepository.preload(
                endpointUrl = "https://retry.example.org",
                fetchRemote = { raw },
                onReady = { events += if (it.refreshFailed) "retry" else "ready" },
                fetchSong = { events += "art"; null },
            )
        }
        refresh(null)
        assertEquals("retry", events.first())
        events.clear()
        refresh("""{"tracks":[{"videoId":"abc123def45"}]}""")
        assertEquals(listOf("ready", "art"), events)
    }

    @Test
    fun `profile refresh accepts display fields without fetching track metadata`() = runBlocking {
        var requests = 0
        SecretMixtapeRepository.preload(
            endpointUrl = "https://profile.example.org",
            loadMetadata = false,
            fetchRemote = { """{"tracks":[{"videoId":"abc123def45"}],"labels":{"sessions_creator_name":"Susil"}}""" },
            fetchSong = { requests++; null },
        )
        assertEquals(0, requests)
        assertEquals("Susil", SecretMixtapeRepository.state.value.labels["sessions_creator_name"])
    }

    @Test
    fun `profile photos require HTTPS and social links must match their service`() {
        assertEquals("https://t.me/sonora", profileUrl("https://t.me/sonora", "t.me"))
        assertNull(profileUrl("http://example.com/portrait.jpg"))
        assertNull(profileUrl("https://example.org/sonora", "t.me"))
        assertNull(profileUrl("https://instagram.com/music/a", "instagram.com"))
    }
}
