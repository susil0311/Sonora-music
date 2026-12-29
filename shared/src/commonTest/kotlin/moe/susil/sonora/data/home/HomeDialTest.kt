package moe.susil.sonora.data.home

import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.ShelfItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HomeDialTest {
    @Test fun listeningDecaysAndRepeatsKeepTheirRelativeOrder() {
        val fresh = SpeedDial.listeningScore(5, 600000, 0.0)
        assertEquals(fresh / 2, SpeedDial.listeningScore(5, 600000, 30.0))
        assertTrue(fresh > SpeedDial.listeningScore(5, 5000, 0.0))
        val items = listOf("A", "A", "B").mapIndexed { i, artist -> ShelfItem("$i", artist, null, "$i", null) }
        assertEquals(listOf("0", "2", "1"), SpeedDial.diversify(items).map { it.title })
    }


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
    fun historyModeDoesNotFillWithUnrelatedDiscovery() {
        val suggested = ShelfItem("Suggested", "", null, "feed", null)
        val recent = ShelfItem("Recent", "", null, "recent", null)
        val played = ShelfItem("Played", "", null, "played", null)
        val feed = listOf(HomeShelf("Speed Dial", listOf(suggested)))
        assertEquals(emptyList(), SpeedDial.pool(feed, source = HomeDialSource.HISTORY))
        assertEquals(listOf("recent", "played"), SpeedDial.pool(
            feed, recents = listOf(recent), source = HomeDialSource.HISTORY,
            mostPlayed = listOf(recent, played),
        ).map { it.dialId })
    }

    @Test
    fun moodPicksRoundRobinTracksAndRespectHidden() {
        fun card(id: String) = ShelfItem(id, "", null, id, null)
        val a = HomeShelf("A", listOf(card("a"), card("c")))
        val b = HomeShelf("B", listOf(card("b"), card("d")))
        assertEquals(listOf("a", "b", "d"), SpeedDial.moodPool(listOf(a, b), setOf("c")).map { it.dialId })
    }

    @Test
    fun stableDealDoesNotJumpAndRefreshRetainsPins() {
        fun card(id: String) = ShelfItem(id, "", null, id, null)
        val prev = listOf(card("a"), card("b"), card("c"))
        val live = listOf(card("c"), card("d"), card("a"))
        assertEquals(listOf("a", "b", "c", "d"), SpeedDial.stableDeal(prev, live, emptySet(), false).map { it.dialId })
        assertEquals(listOf("b", "c", "d", "a"), SpeedDial.stableDeal(prev, live, setOf("b"), true).map { it.dialId })
        val entries = SpeedDial.entriesFromPool(prev + live, setOf("c"), setOf("b"), setOf("d"))
        assertEquals(listOf("c", "a", "d"), entries.map { it.item.dialId })
        assertTrue(entries.first().pinned)
        assertTrue(entries.last().isNewRelease)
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

    @Test fun retainsFavouriteOrderButUsesLaterPortrait() {
        val first = ShelfItem("Favourite", "", null, null, "UC12345")
        val later = first.copy(browseId = "MPLAUC12345", thumbnailUrl = "https://example.org/portrait")
        val cards = ArtistDial.tiles(listOf(HomeShelf("Artists", listOf(first, later))))
        assertEquals(listOf(first.copy(thumbnailUrl = later.thumbnailUrl)), cards)
    }
}
