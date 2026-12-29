package moe.susil.sonora

import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.spotify.LocalPlaylistStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A playlist imported onto the device (signed out, or YouTube refused it) is
 * edited through [LocalPlaylistStore.removeSong]: one row out, the rest kept.
 */
class LocalPlaylistRemoveSongTest {

    private val made = mutableListOf<String>()

    @After
    fun tearDown() = made.forEach(LocalPlaylistStore::deletePlaylist)

    private fun song(id: String) = Song(videoId = id, title = id, artist = "A", thumbnailUrl = null)

    private fun save(vararg ids: String) =
        LocalPlaylistStore.savePlaylist("Imported", ids.map(::song)).also { made += it.browseId }

    private fun idsOf(browseId: String) =
        LocalPlaylistStore.getPlaylist(browseId)!!.songs.map { it.videoId }

    @Test
    fun `removes the picked song and keeps the rest in order`() {
        val playlist = save("a", "b", "c")
        LocalPlaylistStore.removeSong(playlist.browseId, song("b"))
        assertEquals(listOf("a", "c"), idsOf(playlist.browseId))
    }

    @Test
    fun `a song held twice loses one copy`() {
        val playlist = save("a", "b", "a")
        // An ID alone cannot identify which duplicate the listener selected.
        LocalPlaylistStore.removeSong(playlist.browseId, song("a"))
        assertEquals(listOf("a", "b", "a"), idsOf(playlist.browseId))
        val target = LocalPlaylistStore.Occurrence(playlist.browseId, 0, playlist.songs)
        val removed = requireNotNull(LocalPlaylistStore.removeOccurrence(target))
        assertEquals(listOf("b", "a"), idsOf(playlist.browseId))
        assertTrue(LocalPlaylistStore.removeOccurrence(target) == null)
        assertTrue(LocalPlaylistStore.undoRemoval(removed))
        assertEquals(listOf("a", "b", "a"), idsOf(playlist.browseId))
        assertTrue(LocalPlaylistStore.removeOccurrence(target) != null)
        assertEquals(listOf("b", "a"), idsOf(playlist.browseId))
    }

    @Test
    fun `a song not on the playlist changes nothing`() {
        val playlist = save("a", "b")
        LocalPlaylistStore.removeSong(playlist.browseId, song("z"))
        assertEquals(listOf("a", "b"), idsOf(playlist.browseId))
    }

    @Test
    fun `saving a draft removes one duplicate and keeps the requested order`() {
        val playlist = save("a", "b", "a", "c")
        val (first, second, _, last) = playlist.songs
        assertTrue(LocalPlaylistStore.replaceTracks(playlist.browseId, playlist.songs, listOf(last, first, second)))
        assertEquals(listOf("c", "a", "b"), idsOf(playlist.browseId))
        assertFalse(LocalPlaylistStore.replaceTracks(playlist.browseId, playlist.songs, listOf(second)))
        assertEquals(listOf("c", "a", "b"), idsOf(playlist.browseId))
    }
}
