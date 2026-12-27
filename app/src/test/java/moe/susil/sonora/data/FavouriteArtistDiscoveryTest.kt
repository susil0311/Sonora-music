package moe.susil.sonora.data

import kotlinx.coroutines.runBlocking
import moe.susil.sonora.data.model.ArtistRef
import moe.susil.sonora.data.model.BrowseItem
import moe.susil.sonora.data.model.BrowseType
import moe.susil.sonora.data.model.SearchFilter
import moe.susil.sonora.data.model.SearchResult
import moe.susil.sonora.data.model.Song
import org.junit.Assert.*
import org.junit.Test

class FavouriteArtistDiscoveryTest {
    @Test fun relatedCardsAreUniqueBoundedAndExcludeTheSeedAndVideos() {
        fun card(n: Int, video: String? = null) =
            moe.susil.sonora.data.model.ShelfItem("Artist $n", "", null, video, id(n))
        val cards = listOf(card(0), card(9, "video"), card(1)) + (1..8).map { card(it) }
        val page = moe.susil.sonora.data.model.ArtistPage(
            emptyList(), null, listOf(moe.susil.sonora.data.model.HomeShelf("Artists", cards)),
        )
        assertEquals((1..6).map { artist(it) }, relatedArtists(page, setOf(id(0))))
        assertTrue(relatedArtists(page.copy(sections = emptyList()), emptySet()).isEmpty())
    }

    private fun id(n: Int) = "UCartist_test_" + n.toString().padStart(10, '0')
    private fun artist(n: Int) = FavouriteArtist(id(n), "Artist $n")
    private fun browse(n: Int, type: BrowseType = BrowseType.ARTIST) = SearchResult.Browse(
        BrowseItem(id(n), "Artist $n", "", "https://example.test/$n", type),
    )
    private fun track(n: Int) = SearchResult.Track(Song(
        "track$n", "Track", "Artist $n", "https://example.test/album",
        artists = listOf(ArtistRef("Artist $n", id(n))),
    ))

    @Test fun selectedLanguagesHaveSeparateRealCatalogueQueries() = runBlocking {
        val queries = mutableListOf<Pair<String, SearchFilter>>()
        val tamil = findLanguageArtists(MusicLanguage.TAMIL) { query, filter ->
            queries += query to filter
            Result.success(if (filter == SearchFilter.SONGS) (1..12).map { track(it) } else (1..12).map { browse(it) })
        }.getOrThrow()
        val english = findLanguageArtists(MusicLanguage.ENGLISH) { query, filter ->
            queries += query to filter
            Result.success(if (filter == SearchFilter.SONGS) (21..32).map { track(it) } else (21..32).map { browse(it) })
        }.getOrThrow()
        assertEquals(listOf("Tamil popular songs", "Tamil music artists", "English popular songs", "English music artists"), queries.map { it.first })
        assertEquals(listOf(SearchFilter.SONGS, SearchFilter.ARTISTS, SearchFilter.SONGS, SearchFilter.ARTISTS), queries.map { it.second })
        assertEquals(listOf(id(1), id(21), id(2), id(22)),
            wovenArtists(listOf(tamil, english), 4).map { it.id })
    }

    @Test fun linkedSongCreditsArePrioritizedAndEnrichedWithMatchingPortraits() = runBlocking {
        val result = findLanguageArtists(MusicLanguage.TAMIL) { _, filter ->
            if (filter == SearchFilter.ARTISTS) Result.success(listOf(browse(1), browse(2, BrowseType.PLAYLIST)))
            else Result.success(listOf(track(1), track(3)))
        }.getOrThrow()
        assertEquals(listOf(id(1), id(3)), result.map { it.id })
        assertNotNull(result.first().artwork)
        assertNull(result.last().artwork) // A track cover is not an artist portrait.
    }

    @Test fun groupsAreFairAndDuplicatesAppearOnce() {
        assertEquals(listOf(id(1), id(3), id(2), id(4)),
            wovenArtists(listOf(listOf(artist(1), artist(2), artist(4)), listOf(artist(3), artist(2))), 4)
                .map { it.id })
        assertTrue(wovenArtists(listOf(listOf(artist(1))), 0).isEmpty())
    }

    @Test fun otherDoesNotInventLanguageOrSendLookup() = runBlocking {
        var calls = 0
        val result = findLanguageArtists(MusicLanguage.OTHER) { _, _ ->
            calls++
            Result.success(emptyList())
        }.getOrThrow()
        assertEquals(0, calls)
        assertTrue(result.isEmpty())
    }

    @Test fun oneUnavailableLanguageDoesNotHideOtherSuggestions() {
        val available = listOf(artist(1), artist(2))
        assertEquals(available, wovenArtists(listOf(emptyList(), available, emptyList())))
    }

    @Test fun trackCreditsSurviveAnUnavailableArtistPortraitLookup() = runBlocking {
        val result = findLanguageArtists(MusicLanguage.MALAYALAM) { _, filter ->
            if (filter == SearchFilter.SONGS) Result.success(listOf(track(5)))
            else Result.failure(IllegalStateException("Offline"))
        }.getOrThrow()
        assertEquals(listOf(id(5)), result.map { it.id })
        assertNull(result.single().artwork)
    }

    @Test fun networkFailureIsNotReportedAsSuccessfulEmptyArtists() = runBlocking {
        val result = findLanguageArtists(MusicLanguage.ENGLISH) { _, _ ->
            Result.failure(IllegalStateException("Offline"))
        }
        assertTrue(result.isFailure)
    }

    @Test fun artistRowsRejectNonArtistTypesAndMalformedIds() {
        val invalid = SearchResult.Browse(BrowseItem("PLfake", "Playlist", "", null, BrowseType.ARTIST))
        assertEquals(listOf(id(1)), catalogueArtists(listOf(browse(1), browse(1), browse(2, BrowseType.ALBUM), invalid))
            .map { it.id })
    }

    @Test fun tamilIncludesComposerEvenWhenPopularCreditsFillTheFirstPage() = runBlocking {
        val composer = SearchResult.Browse(BrowseItem(id(99), "Ilaiyaraaja", "", null, BrowseType.ARTIST))
        val page = discoverArtistPage(MusicLanguage.TAMIL, 0) { query, filter ->
            Result.success(when {
                query == "Ilaiyaraaja" -> listOf(composer)
                filter == SearchFilter.SONGS -> (1..20).map { track(it) }
                else -> emptyList()
            })
        }.getOrThrow()
        assertEquals(id(99), page.first().id)
        assertTrue(page.any { it.id == id(1) })
    }

    @Test fun tamilReusesExistingPortraitAndResolvesOnlyMissingComposers() = runBlocking {
        fun result(n: Int, name: String) =
            SearchResult.Browse(BrowseItem(id(n), name, "", null, BrowseType.ARTIST))
        val queries = mutableListOf<String>()
        val page = discoverArtistPage(MusicLanguage.TAMIL, 0) { query, _ ->
            queries += query
            Result.success(when (query) {
                "Tamil music artists" -> listOf(result(2, "A.R. Rahman"))
                "Ilaiyaraaja" -> listOf(result(1, "Ilaiyaraaja"))
                "Yuvan Shankar Raja" -> listOf(result(3, "Yuvan Shankar Raja"))
                else -> emptyList()
            })
        }.getOrThrow()
        assertFalse("A. R. Rahman" in queries)
        assertEquals(listOf(id(1), id(2), id(3)), page.map { it.id })
    }

    @Test fun discoveryPreservesOrderAndCapsUniqueArtistsPerLanguage() {
        val first = (1..16).map { artist(it) }
        val merged = mergeArtistPage(first, (10..140).map { artist(it) })
        assertEquals(first, merged.take(first.size))
        assertEquals((1..96).map { id(it) }, merged.map { it.id })
    }

    @Test fun expandedSearchesStayLanguageSpecificAndSeparateCreditsFromArtists() = runBlocking {
        MusicLanguage.entries.filter { it != MusicLanguage.OTHER }.forEach { language ->
            val queries = mutableMapOf<String, SearchFilter>()
            for (page in 1 until artistDiscoveryPages) {
                discoverArtistPage(language, page) { query, filter ->
                    queries[query] = filter
                    Result.success(emptyList())
                }.getOrThrow()
            }
            assertTrue(queries.keys.all { it.startsWith(language.label + " ") })
            assertEquals(SearchFilter.ARTISTS, queries["${language.label} composers"])
            assertEquals(SearchFilter.ARTISTS, queries["${language.label} playback singers"])
            assertEquals(SearchFilter.SONGS, queries["${language.label} 1980s hits"])
        }
    }

    @Test fun picksPreferFreshArtistsAndOnlyMoveUnseenUnselectedTiles() {
        val grid = (1..10).map { artist(it) }
        val candidates = listOf(1, 3, 8, 9, 10, 11, 11, 12).map { artist(it) }
        val result = recommendationsForPick(candidates, grid, setOf(id(1), id(8), id(10)), 4)
        assertEquals(listOf(artist(11), artist(12), artist(9)), result)
        assertEquals(6, recommendationsForPick((11..30).map { artist(it) }, grid, emptySet(), 4).size)
    }

    @Test fun fallbackUsesOnlyActualCollaboratorsOfTheSelectedArtist() {
        fun song(vararg artists: Int) = SearchResult.Track(Song(
            "song", "Song", "Artist", "https://example.test/album",
            artists = artists.map { ArtistRef("Artist $it", id(it)) },
        ))
        val rows = listOf(song(1, 2), song(3, 4), song(1, 5), song(5, 1))
        assertEquals(listOf(artist(5), artist(2)), artistCollaborators(id(1), rows))
        assertEquals(listOf(artist(4)), artistCollaborators(id(3), rows))
        assertTrue(artistCollaborators(id(6), rows).isEmpty())
    }
}
