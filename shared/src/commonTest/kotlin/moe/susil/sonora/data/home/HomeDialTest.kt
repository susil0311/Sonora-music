package moe.susil.sonora.data.home

import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.ShelfItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HomeDialTest {

    @Test
    fun ranksPinsFirstAndExcludesHiddenItems() {
        val shelves = listOf(
            HomeShelf(
                title = "Speed Dial",
                items = listOf(
                    ShelfItem("Track A", "Artist A", null, "vidA", null),
                    ShelfItem("Track B", "Artist B", null, "vidB", null),
                    ShelfItem("Track C", "Artist C", null, "vidC", null),
                ),
            ),
        )
        val entries = SpeedDial.entries(
            shelves = shelves,
            pins = setOf("vidC"),
            hidden = setOf("vidB"),
            limit = 9,
        )
        assertEquals(listOf("vidC", "vidA"), entries.map { it.item.dialId })
        assertTrue(entries.first().pinned)
    }

    @Test
    fun marksNewReleaseShelfItems() {
        val shelves = listOf(
            HomeShelf(
                title = "New Releases",
                items = listOf(ShelfItem("Fresh Track", "Artist", null, "vidNew", null)),
            ),
        )
        val entries = SpeedDial.entries(shelves)
        assertEquals(1, entries.size)
        assertTrue(entries.first().isNewRelease)
    }

    @Test
    fun normalizesLibraryArtistIdsToChannelIds() {
        val shelves = listOf(
            HomeShelf(
                title = "Artists",
                items = listOf(ShelfItem("Artist X", "", null, null, "MPLAUC12345")),
            ),
        )
        val tiles = ArtistDial.tiles(shelves)
        assertEquals(listOf("UC12345"), tiles.map { it.browseId })
    }
}
