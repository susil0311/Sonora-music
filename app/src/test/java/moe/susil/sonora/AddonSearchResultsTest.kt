package moe.susil.sonora

import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.sources.mergeAddonSearchRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AddonSearchResultsTest {
    private fun song(id: String, quality: String? = null, isVideo: Boolean = false) =
        Song(
            videoId = id,
            title = "Example",
            artist = "Artist",
            thumbnailUrl = null,
            sourceQuality = quality,
            sourceHiRes = quality != null,
            isVideo = isVideo,
        )

    @Test
    fun `direct catalogues interleave by priority and lookup keeps exact original keys`() {
        val flac = song("src:manual::flac", "LOSSLESS")
        val qobuz = song("src:qobuz::track", "LOSSLESS")
        val second = song("src:manual::second", "HIGH")
        val original = song("original-id", "LOSSLESS")
        val rows = mergeAddonSearchRows(
            listOf(listOf(flac, second), listOf(qobuz)),
            listOf(original, original, song("video", isVideo = true), song("src:other::wrong")),
        )
        assertEquals(listOf(flac.videoId, qobuz.videoId, second.videoId, original.videoId), rows.map { it.videoId })
        assertEquals(flac, rows[0])
        assertEquals(qobuz, rows[1])
        assertNull(rows.last().sourceQuality)
        assertFalse(rows.last().sourceHiRes)
    }

    @Test
    fun `lookup only configuration still provides playable original catalogue tracks`() {
        val original = song("original-id")
        assertEquals(listOf(original), mergeAddonSearchRows(emptyList(), listOf(original)))
        assertEquals(emptyList<Song>(), mergeAddonSearchRows(emptyList(), emptyList()))
    }
}
