package moe.susil.sonora.data

import moe.susil.sonora.data.model.ArtistRef
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.TopPick
import moe.susil.sonora.data.model.TopPickKind
import moe.susil.sonora.data.model.TopPickTrack
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TopPicksTest {
    @Test
    fun rediscoveryKeepsStrongMatchesInLargePools() {
        val favourite = song("Old favourite", ArtistRef("Known", "UCknown"), "abcdefghijk")
        val others = (1..75).map {
            song("Track $it", ArtistRef("Other $it", "UCartist$it"), it.toString().padStart(11, '0'))
        }
        val taste = TopPicks.LocalTaste(olderSongs = others + favourite, artistPlays = mapOf("UCknown" to 80))
        repeat(8) { seed ->
            val pick = TopPicks.familiarPicks(taste, emptyList(), Random(seed))
                .first { it.kind == TopPickKind.REDISCOVER }
            assertTrue(pick.tracks.any { it.videoId == favourite.videoId })
        }
    }


    private fun song(title: String, artist: ArtistRef, id: String = "v-$title") = Song(
        videoId = id,
        title = title,
        artist = artist.name,
        thumbnailUrl = null,
        artists = listOf(artist),
    )

    @Test
    fun releaseCreditMustNameTheArtistRatherThanTheLandingPage() {
        assertTrue(TopPicks.releaseCreditsMatch("K.S. Chithra", "Single • K.S. Chithra • 2026"))
        assertTrue(!TopPicks.releaseCreditsMatch("K.S. Chithra", "Single • Teanna Bianca • 2026"))
        assertTrue(!TopPicks.releaseCreditsMatch("Artist", "Single • Another Artist • 2026"))
        assertTrue(TopPicks.releaseCreditsMatch("Artist", "Single • Artist & Collaborator • 2026"))
        assertTrue(!TopPicks.releaseCreditsMatch("Artist", null))
    }

    @Test
    fun rankingBlendsHistoryLocalChartAndLearnedAffinity() {
        val ranked = TopPicks.rankArtists(
            history = listOf(
                song("one", ArtistRef("Recent", "UC_recent")),
                song("two", ArtistRef("Older", "UC_older")),
            ),
            local = listOf(ArtistRef("Favourite", "UC_favourite")),
            affinity = mapOf("UC_older" to 100.0),
        )
        val names = ranked.map { it.name }
        // The long memory lifts an artist that only just missed the history.
        assertEquals("Older", names.first())
        assertTrue("Recent" in names)
        assertTrue("Favourite" in names)
    }

    @Test
    fun rankingIgnoresChannelsThatAreNotArtistsAndVariousArtists() {
        val ranked = TopPicks.rankArtists(
            history = listOf(
                song("one", ArtistRef("Various Artists", "UC_various")),
                song("two", ArtistRef("Real", "UC_real")),
                song("three", ArtistRef("No channel", "playlist:123")),
            ),
            local = emptyList(),
        )
        assertEquals(listOf("Real"), ranked.map { it.name })
    }

    @Test
    fun rotationPrefersArtistsTheLastRowDidNotShow() {
        val ranked = (1..6).map { ArtistRef("Artist $it", "UC_$it") }
        val recent = setOf("UC_1", "UC_2", "UC_3")
        val picked = TopPicks.selectArtists(ranked, 3, recent, Random(7))
        assertEquals(3, picked.size)
        assertEquals(3, picked.distinctBy { it.browseId }.size)
        assertTrue(picked.none { it.browseId in recent })
    }

    @Test
    fun rotationFallsBackToFamiliarNamesWhenThereAreTooFewFreshOnes() {
        val ranked = listOf(
            ArtistRef("Fresh", "UC_fresh"),
            ArtistRef("Shown", "UC_shown"),
            ArtistRef("Also shown", "UC_also"),
        )
        val picked = TopPicks.selectArtists(ranked, 3, setOf("UC_shown", "UC_also"), Random(2))
        assertEquals(3, picked.size)
        assertEquals("Fresh", picked.first().name)
        assertEquals(3, picked.distinctBy { it.browseId }.size)
    }

    @Test
    fun affinityDecaysAndLearnsFromHistoryAndPlayCounts() {
        val local = TopPicks.LocalTaste(
            artists = listOf(ArtistRef("Local", "UC_local"), ArtistRef("Small", "UC_small")),
            artistPlays = mapOf("UC_local" to 20, "UC_small" to 1),
        )
        val next = TopPicks.updateAffinity(
            previous = mapOf("UC_old" to 10.0),
            history = listOf(song("played", ArtistRef("Played", "UC_played"))),
            local = local,
        )
        // Yesterday decays but survives a build where the artist isn't heard.
        assertEquals(6.0, next.getValue("UC_old"), 0.001)
        // Today's history and chart both add.
        assertTrue(next.getValue("UC_played") >= 1.0)
        assertTrue(next.getValue("UC_local") > next.getValue("UC_small"))
    }

    @Test
    fun twoBuildsInARowDoNotRepeatArtistsWhileThePoolHasFreshOnes() {
        val ranked = (1..8).map { ArtistRef("Artist $it", "UC_$it") }
        val first = TopPicks.selectArtists(ranked, 3, emptySet(), Random(1))
        val shown = first.mapNotNull { it.browseId }.toSet()
        val second = TopPicks.selectArtists(ranked, 3, shown, Random(1))
        assertTrue(second.none { it.browseId in shown })
    }

    @Test
    fun oneCardPerArtistKeepsTheFirstAndDropsLaterNamesBothCapitalisations() {
        fun pick(kind: TopPickKind, artist: String?) = TopPick(kind = kind, artistName = artist)
        val cards = listOf(
            pick(TopPickKind.ARTIST_AND_SIMILAR, "Adele"),
            pick(TopPickKind.NEW_RELEASE_MIX, null),
            pick(TopPickKind.FEATURED_ARTIST, " adele "),
            pick(TopPickKind.MOOD, null),
            pick(TopPickKind.ARTIST_AND_SIMILAR, "Coldplay"),
        )
        val kept = TopPicks.onePerArtist(cards)
        assertEquals(listOf("Adele", null, null, "Coldplay"), kept.map { it.artistName })
    }

    @Test
    fun theLeadArtistNeverComesBackAsAnotherCard() {
        fun pick(kind: TopPickKind, artist: String?) = TopPick(kind = kind, artistName = artist)
        val kept = TopPicks.onePerArtist(
            cards = listOf(
                pick(TopPickKind.ARTIST_AND_SIMILAR, "Adele"),
                pick(TopPickKind.MOOD, null),
                pick(TopPickKind.ARTIST_AND_SIMILAR, "Coldplay"),
            ),
            preUsed = setOf("adele"),
        )
        assertEquals(listOf(null, "Coldplay"), kept.map { it.artistName })
    }

    @Test
    fun shortDiscoveryStationNeverReintroducesHeardSongsOrTheirVideoCuts() {
        val artist = ArtistRef("Artist", "UC_artist")
        val played = song("Old", artist, "old")
        val new = song("Fresh", artist, "new")
        val pick = TopPick(kind = TopPickKind.DISCOVERY_STATION, exclude = listOf("excluded"))
        val result = TopPicks.assembleStation(
            pick, listOf(played, song("Old (Official Video)", artist, "video"), song("Other", artist, "excluded")),
            listOf(new, new.copy(videoId = "extra")), listOf(played), Random(1),
        )
        assertEquals(1, result.size)
        assertEquals("Fresh", result.single().title)
    }

    @Test
    fun discoveryReturnsEmptyRatherThanIgnoringSeedArtistExclusion() {
        val pick = TopPick(kind = TopPickKind.DISCOVERY_STATION, artistName = "Adele")
        val track = song("Song", ArtistRef("Adele & Other", null))
        assertTrue(TopPicks.assembleStation(pick, listOf(track), emptyList(), emptyList()).isEmpty())
        val distinct = song("Song", ArtistRef("Adelaide", null))
        assertEquals(listOf(distinct), TopPicks.assembleStation(pick, listOf(distinct), emptyList(), emptyList()))
    }

    @Test
    fun radioOnlyStationCanStartEvenWithoutCoreMix() {
        val fresh = song("Fresh", ArtistRef("Artist", null))
        assertEquals(listOf(fresh), TopPicks.assembleStation(
            TopPick(kind = TopPickKind.PERSONAL_STATION), emptyList(), listOf(fresh), emptyList(),
        ))
    }

    @Test
    fun familiarMixesUseLikesAndOldPlaysButNeverRecentOrDislikedRediscovery() {
        val artist = ArtistRef("Favourite", "UC_favourite")
        val liked = song("Liked", artist, "aaaaaaaaaa1")
        val old = song("Old", artist, "aaaaaaaaaa2")
        val recent = song("Recent", artist, "aaaaaaaaaa3")
        val disliked = song("Disliked", artist, "aaaaaaaaaa4")
        val unknown = song("Saved but never played", artist, "aaaaaaaaaa5")
        val oldVideo = song("Recent (Official Video)", artist, "aaaaaaaaaa6")
        val localFile = song("Local only", artist, "aaaaaaaaaa7").copy(localUri = "file:///other.mp3")
        val picks = TopPicks.familiarPicks(
            TopPicks.LocalTaste(
                likedSongs = listOf(liked, unknown, disliked),
                songs = listOf(recent, old),
                olderSongs = listOf(old, oldVideo, disliked, localFile),
                recentSongs = listOf(recent),
                dislikedIds = setOf(disliked.videoId),
            ), emptyList(), Random(7),
        )
        val favourites = picks.first { it.kind == TopPickKind.FAVOURITES }.tracks.map { it.videoId }
        val rediscover = picks.first { it.kind == TopPickKind.REDISCOVER }.tracks.map { it.videoId }
        assertTrue(liked.videoId in favourites)
        assertTrue(disliked.videoId !in favourites)
        assertEquals(listOf(old.videoId), rediscover)
    }

    @Test
    fun discoveryExcludesStoredRecordingEvenWithAnotherVideoId() {
        val artist = ArtistRef("Favourite", "UC_favourite")
        val old = song("Heard", artist, "aaaaaaaaaa1")
        val fresh = song("Fresh", artist, "aaaaaaaaaa2")
        val pick = TopPick(kind = TopPickKind.DISCOVERY_STATION, tracks = listOf(TopPickTrack.from(old)))
        assertEquals(listOf(fresh), TopPicks.assembleStation(
            pick, listOf(old.copy(videoId = "aaaaaaaaaa3", title = "Heard (Official Video)"), fresh),
            emptyList(), emptyList(), Random(1),
        ))
    }

    @Test
    fun storedFavouriteQueueRoundTripsAndPlaysWithoutNetworkLookup() = runBlocking {
        val track = song("Favourite", ArtistRef("Artist", "UC_artist"), "aaaaaaaaaa1")
        val stored = TopPicks.Stored(
            listener = "listener", day = "2026-12-19T10",
            picks = listOf(TopPick(kind = TopPickKind.FAVOURITES, tracks = listOf(TopPickTrack.from(track)))),
            version = TopPicks.CACHE_VERSION,
        )
        val decoded = checkNotNull(TopPicks.decode(TopPicks.encode(stored)))
        assertEquals(stored, decoded)
        assertEquals(listOf(track.videoId), TopPicks.queue(decoded.picks.single()).getOrThrow().map { it.videoId })
    }

    @Test
    fun remoteQueueDoesNotWaitForStalledEnrichment() = runBlocking {
        val track = song("Ready", ArtistRef("Artist", "UC_artist"), "aaaaaaaaaa1")
        var cancelled = false
        val result = TopPicks.fastQueues(listOf<suspend () -> List<Song>>(
            { listOf(track) },
            { try { awaitCancellation() } finally { cancelled = true } },
        ))
        assertEquals(listOf(track), result)
        assertTrue(cancelled)
    }

    @Test
    fun anEmptyRemoteResultDoesNotBeatAPlayableResult() = runBlocking {
        val track = song("Ready", ArtistRef("Artist", "UC_artist"), "aaaaaaaaaa1")
        val result = TopPicks.fastQueues(listOf<suspend () -> List<Song>>(
            { emptyList() },
            { delay(20); listOf(track) },
        ))
        assertEquals(listOf(track), result)
    }
}
