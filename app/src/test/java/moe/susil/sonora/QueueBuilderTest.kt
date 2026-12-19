package moe.susil.sonora

import moe.susil.sonora.data.model.Song
import moe.susil.sonora.playback.QueueBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueBuilderTest {

    private fun song(id: String, title: String, artist: String = "Arijit Singh") =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null)

    private fun video(id: String, title: String, artist: String = "Arijit Singh") =
        song(id, title, artist).copy(isVideo = true)

    @Test
    fun `the music video cut of a mix is left out`() {
        val extra = QueueBuilder.extend(
            existing = emptyList(),
            candidates = listOf(
                song("aaa", "Dildaara (Stand By Me)", "Vishal-Shekhar"),
                video("bbb", "Lyrical Video: Dildara Song", "Shafqat Amanat Ali"),
                song("ccc", "Sajni"),
            ),
            limit = 10,
        )
        assertEquals(listOf("aaa", "ccc"), extra.map { it.videoId })
    }

    @Test
    fun `a mix of nothing but videos still plays`() {
        val extra = QueueBuilder.extend(
            existing = emptyList(),
            candidates = listOf(video("aaa", "One", "A"), video("bbb", "Two", "B")),
            limit = 10,
        )
        assertEquals(listOf("aaa", "bbb"), extra.map { it.videoId })
    }

    @Test
    fun `the video cut of a track is the same recording as its audio`() {
        assertTrue(
            QueueBuilder.isSameRecording(
                song("aaa", "Kesariya"),
                song("bbb", "Kesariya (Official Video)"),
            ),
        )
    }

    @Test
    fun `matches across a longer billing of the same credit`() {
        assertTrue(
            QueueBuilder.isSameRecording(
                song("aaa", "Kesariya", "Arijit Singh"),
                song("bbb", "Kesariya | Official Video", "Arijit Singh, Pritam"),
            ),
        )
    }

    @Test
    fun `a remix is not the original`() {
        assertFalse(
            QueueBuilder.isSameRecording(
                song("aaa", "Kesariya"),
                song("bbb", "Kesariya (Remix)"),
            ),
        )
    }

    @Test
    fun `same title from a different artist is a different song`() {
        assertFalse(
            QueueBuilder.isSameRecording(
                song("aaa", "Perfect", "Ed Sheeran"),
                song("bbb", "Perfect", "One Direction"),
            ),
        )
    }

    @Test
    fun `a reordered credit is the same recording`() {
        assertTrue(
            QueueBuilder.isSameRecording(
                song("aaa", "Kalank (Duet)", "Pritam, Arijit Singh & Shilpa Rao"),
                song("bbb", "Kalank (Duet)", "Shilpa Rao, Arijit Singh, & Pritam"),
            ),
        )
    }

    @Test
    fun `topic channels and casing do not affect the credit`() {
        assertEquals(setOf("arijit singh"), QueueBuilder.artistSet("Arijit Singh - Topic"))
        assertEquals(
            setOf("pritam", "arijit singh"),
            QueueBuilder.artistSet("Pritam feat. Arijit Singh"),
        )
    }

    @Test
    fun `extend drops the seed and anything already queued`() {
        val seed = song("aaa", "Kesariya")
        val extra = QueueBuilder.extend(
            existing = listOf(seed),
            candidates = listOf(seed, song("bbb", "Tum Hi Ho"), song("aaa", "Kesariya")),
            limit = 10,
        )
        assertEquals(listOf("bbb"), extra.map { it.videoId })
    }

    @Test
    fun `extend drops a duplicate that only differs by video cut`() {
        val extra = QueueBuilder.extend(
            existing = emptyList(),
            candidates = listOf(
                song("aaa", "Channa Mereya"),
                song("bbb", "Channa Mereya (Official Video)"),
                song("ccc", "Ae Dil Hai Mushkil"),
            ),
            limit = 10,
        )
        assertEquals(listOf("aaa", "ccc"), extra.map { it.videoId })
    }

    @Test
    fun `extend honours the limit`() {
        val candidates = (1..10).map { song("v$it", "Song $it", "Artist $it") }
        assertEquals(3, QueueBuilder.extend(emptyList(), candidates, limit = 3).size)
    }

    @Test
    fun `one artist cannot take over the station`() {
        val candidates = (1..6).map { song("v$it", "Song $it", "Badshah") }
        val extra = QueueBuilder.extend(
            existing = listOf(song("seed", "Seed", "Diljit Dosanjh")),
            candidates = candidates,
            limit = 10,
        )
        assertEquals(2, extra.size)
    }

    @Test
    fun `the seed's own artist gets more room than the rest`() {
        val seed = song("seed", "Seed", "Diljit Dosanjh")
        val candidates = (1..8).map { song("v$it", "Song $it", "Diljit Dosanjh") }
        val extra = QueueBuilder.extend(listOf(seed), candidates, limit = 10)
        assertEquals(4, extra.size)
    }

    @Test
    fun `the cap counts a reordered credit as one artist`() {
        val seed = song("seed", "Seed", "Nucleya")
        val candidates = listOf(
            song("v1", "One", "Pritam, Arijit Singh"),
            song("v2", "Two", "Arijit Singh, Pritam"),
            song("v3", "Three", "Pritam & Arijit Singh"),
        )
        val extra = QueueBuilder.extend(listOf(seed), candidates, limit = 10)
        assertEquals(listOf("v1", "v2"), extra.map { it.videoId })
    }

    @Test
    fun collaboratorRotationDoesNotBypassArtistCap() {
        val candidates = listOf(
            song("a", "One", "A, Z"),
            song("b", "Two", "B, Z"),
            song("c", "Three", "C, Z"),
            song("d", "Four", "D"),
        )
        assertEquals(setOf("a", "b", "d"), QueueBuilder.extend(emptyList(), candidates, 10).map { it.videoId }.toSet())
    }

    @Test
    fun seedArtistIsNotTheLastQueuedArtist() {
        val seed = song("seed", "Seed", "Actual")
        val existing = listOf(seed, song("queued", "Queued", "Other"))
        val candidates = (1..5).map { song("a$it", "Song $it", "Actual") } +
            (1..5).map { song("b$it", "Other $it", "Other") }
        val result = QueueBuilder.extend(existing, candidates, 10, seed = seed)
        assertEquals(4, result.count { it.artist == "Actual" })
        assertEquals(2, result.count { it.artist == "Other" })
    }

    @Test
    fun interleavingMaintainsAllTracksAndAvoidsAdjacentArtistWherePossible() {
        val tracks = listOf(song("a", "One", "A"), song("b", "Two", "A"), song("c", "Three", "B"))
        assertEquals(listOf("a", "c", "b"), QueueBuilder.spreadArtists(tracks).map { it.videoId })
    }

    @Test
    fun bracketedRemixIsNotCollapsedButOfficialVideoIs() {
        val original = song("a", "Kesariya")
        val index = QueueBuilder.RecordingIndex(listOf(original))
        assertFalse(index.contains(song("b", "Kesariya [Remix]")))
        assertTrue(index.contains(song("c", "Kesariya [Official Video]")))
        assertTrue(index.contains(original.copy(title = "Different title")))
    }

    @Test
    fun tamilVowelsDistinguishRecordings() {
        assertFalse(QueueBuilder.isSameRecording(song("a", "கால்"), song("b", "கில்")))
        assertTrue(QueueBuilder.isSameRecording(song("a", "கால்"), song("b", "கால் (Official Audio)")))
    }
}
