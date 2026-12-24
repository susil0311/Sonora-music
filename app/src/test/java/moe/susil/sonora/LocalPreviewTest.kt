package moe.susil.sonora

import moe.susil.sonora.data.model.Song
import moe.susil.sonora.ui.screens.isLocalPreviewUri
import moe.susil.sonora.ui.screens.orderLocalPreviews
import moe.susil.sonora.ui.screens.PREVIEW_LIMIT_MS
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class LocalPreviewTest {
    @Test fun previewIsRestrictedToDeviceUris() {
        assertTrue(isLocalPreviewUri("content://media/external/audio/media/1"))
        assertTrue(isLocalPreviewUri("file:///storage/emulated/0/Music/test.mp3"))
        assertFalse(isLocalPreviewUri("https://example.com/test.mp3"))
        assertFalse(isLocalPreviewUri("smb://example.com/test.mp3"))
        assertFalse(isLocalPreviewUri(null))
        assertEquals(30_000L, PREVIEW_LIMIT_MS)
    }

    @Test fun previewRemovesRemoteTracksAndDuplicates() {
        val first = Song(videoId = "1", title = "First", artist = "A", thumbnailUrl = null, localUri = "content://media/1")
        val other = Song(videoId = "2", title = "Second", artist = "B", thumbnailUrl = null, localUri = "content://media/2")
        val remote = Song(videoId = "3", title = "Remote", artist = "C", thumbnailUrl = null, localUri = "https://example.com/file")
        val ordered = orderLocalPreviews(listOf(first, first, other, remote)) { it == first }
        assertEquals(listOf(first, other), ordered)
    }
    @Test fun tastePrioritizesFamiliarArtistWithoutRepeatingAdjacentArtist() {
        val songs = (0 until 8).map { index ->
            val artist = if (index < 4) "Familiar" else "Artist ${index}"
            Song(videoId = index.toString(), title = "Song ${index}", artist = artist,
                thumbnailUrl = null, localUri = "content://media/${index}")
        }
        val ordered = orderLocalPreviews(songs, affinity = mapOf("familiar" to 16), random = Random(4)) { false }
        assertEquals("Familiar", ordered.first().artist)
        assertEquals(songs.toSet(), ordered.toSet())
        assertEquals(8, ordered.size)
        assertFalse(ordered.zipWithNext().any { (a, b) -> a.artist == b.artist })
    }
}
