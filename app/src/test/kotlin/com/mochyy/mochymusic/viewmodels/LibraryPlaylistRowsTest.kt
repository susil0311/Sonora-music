package com.mochyy.mochymusic.viewmodels

import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.db.entities.PlaylistEntity
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryPlaylistRowsTest {
    private fun local(id: String, linked: String? = null, count: Int = 2) =
        Playlist(PlaylistEntity(id = id, name = "Local title", browseId = linked, remoteSongCount = 5), count, emptyList())

    @Test fun preservesLocalAndMergesByIdEvenWhenNamesMatch() {
        val saved = local("device")
        val linked = local("edited", "PL1")
        val remote = listOf("PL1", "PL2", "PL2").map { PlaylistItem(it, "Local title") }
        val rows = mergeLibraryPlaylists(listOf(saved, linked), remote, emptySet(), false)
        assertEquals(listOf(saved, linked, null), rows.map { it.local })
        assertEquals(listOf(null, "PL1", "PL2"), rows.map { it.remote?.id })
        assertFalse(rows[1].onlineOnly)
        assertTrue(rows[2].onlineOnly)
    }

    @Test fun hidesSpecialListsPendingDeletesAndOptionalShorts() {
        val remote = listOf("", "LM", "SE", "SS1", "PL1", "PL2").map { PlaylistItem(it, it) }
        val rows = mergeLibraryPlaylists(emptyList(), remote, setOf("PL1"), true)
        assertEquals(listOf("PL2"), rows.map { it.remote?.id })
    }

    @Test fun opensUnpopulatedLinkedListOnlineAndKeepsOfflineRows() {
        val saved = local("device", "PL1", 0)
        assertTrue(mergeLibraryPlaylists(listOf(saved), listOf(PlaylistItem("PL1", "Title")), emptySet(), false).single().onlineOnly)
        assertFalse(mergeLibraryPlaylists(listOf(saved), emptyList(), emptySet(), false).single().onlineOnly)
    }
}
