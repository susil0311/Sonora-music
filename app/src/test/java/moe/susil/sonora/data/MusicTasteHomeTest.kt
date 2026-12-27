package moe.susil.sonora.data

import moe.susil.sonora.data.model.*
import org.junit.Assert.*
import org.junit.Test

class MusicTasteHomeTest {
    private fun song(id: String, video: Boolean = false) = Song(id, id, "Artist", null, isVideo = video)
    private val taste = MusicTaste(languages = setOf(MusicLanguage.TAMIL))
    private val base = UiState.Success(listOf(
        preferredShelf(listOf(song("generic")), "Listen again"),
        preferredShelf(listOf(song("discover")), "Discovery"),
    ))
    private fun merge(seed: TasteHome?, signedIn: Boolean = false, selected: MusicTaste = taste,
                      state: UiState<List<HomeShelf>> = base) =
        mergeTasteHome(state, seed, selected, signedIn, "Taste") { it == "Listen again" || it == "Speed dial" }

    @Test fun seedsAreInterleavedDeduplicatedAndBounded() {
        val groups = listOf(
            listOf(song("a"), song("b"), song("c")),
            listOf(song("d"), song("b"), song("video", true)),
        )
        assertEquals(listOf("a", "d", "b", "c"), wovenTasteSongs(groups).map { it.videoId })
        assertEquals(listOf("a", "d"), wovenTasteSongs(groups, 2).map { it.videoId })
        assertTrue(wovenTasteSongs(groups, 0).isEmpty())
    }

    @Test fun guestGetsPersonalisedSpeedDialAndKeepsDiscovery() {
        val result = merge(TasteHome(taste, listOf(song("personal")))) as UiState.Success
        assertEquals(listOf("Speed dial", "Discovery"), result.data.map { it.title })
        assertEquals("personal", result.data.first().items.single().videoId)
    }

    @Test fun signedInKeepsTheirOwnSpeedDial() {
        val result = merge(TasteHome(taste, listOf(song("personal"))), signedIn = true) as UiState.Success
        assertEquals(listOf("Taste", "Listen again", "Discovery"), result.data.map { it.title })
    }

    @Test fun partialResultsCanRenderBeforeNetworkHome() {
        val result = merge(TasteHome(taste, listOf(song("personal"))), state = UiState.Loading) as UiState.Success
        assertEquals("personal", result.data.single().items.single().videoId)
    }

    @Test fun pendingOrStaleTasteDoesNotFlashGenericSpeedDial() {
        val stale = TasteHome(MusicTaste(setOf(MusicLanguage.ENGLISH)), listOf(song("stale")))
        assertEquals(listOf("Discovery"), (merge(stale) as UiState.Success).data.map { it.title })
        assertEquals(listOf("Discovery"), (merge(null) as UiState.Success).data.map { it.title })
    }

    @Test fun noPreferencesOrFailedSeedKeepsRegularFeed() {
        assertEquals(base, merge(null, selected = MusicTaste()))
        assertEquals(base, merge(TasteHome(taste, emptyList())))
        assertEquals(base, merge(null, selected = MusicTaste(setOf(MusicLanguage.OTHER))))
    }

    @Test fun cacheKeyDependsOnExplicitPreferencesNotSetOrder() {
        val a = MusicTaste(linkedSetOf(MusicLanguage.TAMIL, MusicLanguage.ENGLISH),
            listOf(FavouriteArtist("UCabcdefghijklmno", "Artist")))
        val b = a.copy(languages = linkedSetOf(MusicLanguage.ENGLISH, MusicLanguage.TAMIL))
        assertEquals(a.cacheKey, b.cacheKey)
        assertNotEquals(a.cacheKey, a.copy(artists = emptyList()).cacheKey)
        assertNotEquals(a.cacheKey, a.copy(languages = setOf(MusicLanguage.ENGLISH)).cacheKey)
    }

    @Test fun startupPlanBalancesEverySmallSelectionAndExcludesOther() {
        val selected = MusicTaste(
            languages = setOf(MusicLanguage.TAMIL, MusicLanguage.ENGLISH, MusicLanguage.MALAYALAM, MusicLanguage.OTHER),
            artists = listOf(FavouriteArtist("UCabcdefghijklmno", "First"), FavouriteArtist("UCabcdefghijklmnp", "Second")),
        )
        val plan = tasteSeedPlan(selected, rotation = 0)
        assertEquals(listOf(MusicLanguage.TAMIL, MusicLanguage.ENGLISH, MusicLanguage.MALAYALAM),
            plan.filterIsInstance<TasteSeedTarget.Language>().map { it.language })
        assertEquals(selected.artists, plan.filterIsInstance<TasteSeedTarget.Artist>().map { it.artist })
    }

    @Test fun startupPlanIsBoundedAndRotatesLargeSelections() {
        val selected = MusicTaste(languages = MusicLanguage.entries.toSet())
        val first = tasteSeedPlan(selected, rotation = 0)
        val later = tasteSeedPlan(selected, rotation = 8)
        assertEquals(8, first.size)
        assertEquals(8, later.size)
        assertNotEquals(first, later)
        assertTrue(tasteSeedPlan(selected, rotation = 0, limit = 0).isEmpty())
    }

    @Test fun artistIdentityIsValidated() {
        assertTrue(MusicTastePreferences.valid(FavouriteArtist("UCabcdefghijklmno", "Artist")))
        assertFalse(MusicTastePreferences.valid(FavouriteArtist("PLabcdefghijklmno", "Playlist")))
        assertFalse(MusicTastePreferences.valid(FavouriteArtist("UCabcdefghijklmno", " ")))
    }
}
