package moe.susil.sonora.data

import moe.susil.sonora.data.DebugLog as Log
import moe.susil.sonora.data.model.ArtistPage
import moe.susil.sonora.data.model.ArtistRef
import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.ShelfItem
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.TopPick
import moe.susil.sonora.data.model.TopPickKind
import moe.susil.sonora.data.model.TopPickMood
import moe.susil.sonora.data.model.TopPickTrack
import moe.susil.sonora.data.model.WatchTarget
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeoutOrNull
import moe.susil.sonora.data.model.normalizedArtistName
import moe.susil.sonora.playback.QueueBuilder
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDateTime
import java.util.Locale
import kotlin.random.Random

/**
 * Builds Home's "Top Picks for You" row out of what the account already tells
 * YouTube Music, and starts the queue behind a card when it is tapped.
 *
 * The row blends account data with the local listening chart:
 *  - the listener's top artists are ranked from their YouTube listening
 *    history (the feed Recents was just built from, so normally no request),
 *    with this app's own play counts as a second opinion;
 *  - three rotating favourite artists' landing pages (one request each, in parallel)
 *    supply the latest release, the artist photos, related artists, and the
 *    header's Mix and Shuffle queues;
 *  - My Supermix, Discover Mix and New Release Mix come off Home's Mixed for
 *    you shelf when it is already loaded, or the Mixed for you page if not;
 *  - a mood is a fixed category id, so it costs nothing until tapped.
 *
 * A card with nothing behind it is left out. Familiar mixes carry bounded
 * ready-to-play metadata; remote stations fetch their queues on tap.
 */
object TopPicks {

    private const val TAG = "Sonora"

    /** How many artists get a page fetched — and so a card. */
    private const val ARTISTS = 3

    /**
     * How far down the listener's chart those artists are drawn from. Every
     * build draws afresh, weighted toward the top, so the row changes each
     * time it is built without leaving the listener's own taste.
     */
    private const val ARTIST_POOL = 15

    const val CACHE_VERSION = 4
    private const val READY_QUEUE_SIZE = 40
    private const val KNOWN_RECORDINGS = 500
    private val YOUTUBE_ID = Regex("[A-Za-z0-9_-]{11}")

    /** How much of yesterday's affinity survives each build. */
    private const val AFFINITY_DECAY = 0.6

    /** How heavily learned affinity tips the ranking over today's signals. */
    private const val AFFINITY_WEIGHT = 1.5

    /** Affinity is a taste profile, not a history: keep only the strongest names. */
    private const val AFFINITY_LIMIT = 200

    /** One artist's chart play count stops counting past this, so one binge can't take over. */
    private const val PLAYS_CAP = 50

    /** How many artists and picks are remembered for rotation. */
    private const val RECENT_LIMIT = 60

    private const val ARTIST_PREFIX = "artist:"
    private const val PICK_PREFIX = "pick:"

    /**
     * What this app knows about the listener's taste without asking YouTube:
     * its own Replay chart. Second to the account's history when signed in,
     * and all there is when signed out.
     */
    data class LocalTaste(
        val artists: List<ArtistRef> = emptyList(),
        val songs: List<Song> = emptyList(),
        val genres: List<String> = emptyList(),
        /**
         * Play counts by artist channel, from this app's own Replay chart.
         * [artists] is already in that order, but the counts let a heavily
         * played artist outweigh a merely recent one when the two disagree.
         */
        val artistPlays: Map<String, Int> = emptyMap(),
        val likedSongs: List<Song> = emptyList(),
        val olderSongs: List<Song> = emptyList(),
        val recentSongs: List<Song> = emptyList(),
        val dislikedIds: Set<String> = emptySet(),
    )

    /**
     * What one build leaves behind for the next: the row, plus the two pieces
     * of memory that steer the row that follows it — the listener's learned
     * artist affinity, and the artists and picks that have just been shown.
     */
    data class Build(
        val picks: List<TopPick>,
        val affinity: Map<String, Double> = emptyMap(),
        val recent: List<String> = emptyList(),
    )

    /**
     * Builds the row.
     *
     * [affinity] and [recent] are the previous build's memory (see [Stored]).
     * Affinity slowly reinforces artists the listener actually plays; recent
     * names the artists and picks that have just been on the row, so the next
     * one leads somewhere else before it returns to a familiar face. Both are
     * optional, so a first run and every existing stored row build exactly as
     * they did before.
     */
    suspend fun build(
        homeShelves: List<HomeShelf>,
        local: LocalTaste,
        now: LocalDateTime = LocalDateTime.now(),
        affinity: Map<String, Double> = emptyMap(),
        recent: List<String> = emptyList(),
        random: Random = Random.Default,
    ): Build = coroutineScope {
        val historyAsync = async { YtMusicRepository.recentHistory().getOrNull().orEmpty() }
        val mixesAsync = async { findMixes(homeShelves) }

        val history = historyAsync.await()
        // Learn first, then rank against what was learned, so today's listening
        // moves the row even on a build where the history request came back
        // empty (signed out, or offline with only the local chart).
        val learned = updateAffinity(affinity, history, local)
        val recentArtists = recent.asSequence()
            .filter { it.startsWith(ARTIST_PREFIX) }
            .map { it.removePrefix(ARTIST_PREFIX) }
            .take(ARTISTS * 2)
            .toSet()
        val likedArtists = local.likedSongs.filter { it.videoId !in local.dislikedIds }.take(25).flatMap { song ->
            song.artists.ifEmpty { listOf(ArtistRef(song.artist, song.artistId)) }
        }
        val ranked = rankArtists(history, (local.artists + likedArtists).distinctBy { it.browseId }.take(20), learned)
        // Drawing from the whole pool, freshest-first, is the discovery half:
        // an artist on the last row sits behind every artist that wasn't.
        val pool = ranked.distinctBy { normalizedArtistName(it.name) }.take(ARTIST_POOL)
        val leadArtist = pool.firstOrNull { it.browseId !in recentArtists } ?: pool.firstOrNull()
        val picked = listOfNotNull(leadArtist) + selectArtists(
            pool.filterNot { it.browseId == leadArtist?.browseId ||
                normalizedArtistName(it.name) == normalizedArtistName(leadArtist?.name.orEmpty()) },
            ARTISTS - if (leadArtist != null) 1 else 0, recentArtists, random,
        )
        val pages = picked.map { artist ->
            async { YtMusicRepository.artistLanding(artist.browseId!!).getOrNull() }
        }.awaitAll()
        val artists = picked.zip(pages).mapNotNull { (ref, page) ->
            page?.let { ArtistCard(it.copy(name = it.name ?: ref.name), ref.browseId!!) }
        }
            // One person can be two channels (an artist's own and a "Topic"
            // one, or a spelling of their name); two of them would be the
            // same face on two cards.
            .distinctBy { normalizedArtistName(it.name) }
        // Cached verified portraits are preferred, then the catalogue's own
        // images. Artwork must not block an otherwise playable recommendation.
        val photos = artistPhotos(artists)
        val mixes = mixesAsync.await()
        Log.d(TAG, "topPicks: history=${history.size} artists=${artists.map { it.name }} mixes=${mixes.keys}")

        // The first card is always the new release when there is one, as on
        // Apple Music; the rest come in a different order every build. A
        // release the previous row already carried is passed over for the next
        // best when there is one, so the lead doesn't sit still for days.
        val shownPicks = recent.filter { it.startsWith(PICK_PREFIX) }.toSet()
        val lead = latestRelease(artists, shownPicks, now.year, now.monthValue)
        // One card per artist: the lead's artist must not come straight back
        // as one of the artist cards, or a single name owns half the row.
        val rest = onePerArtist(
            cards = listOf(
                personalStation(mixes, history, local),
                moodPick(now, local, recent, random),
                artists.getOrNull(0)?.let { andSimilar(it, photos) },
                artists.getOrNull(1)?.let { featured(it, photos) },
                mixes[Mix.NEW_RELEASE]?.let { mix ->
                    TopPick(
                        kind = TopPickKind.NEW_RELEASE_MIX,
                        title = mix.title,
                        subtitle = mix.subtitle,
                        images = listOfNotNull(mix.thumbnailUrl),
                        watch = mix.watchTarget(),
                    )
                },
                artists.getOrNull(2)?.let { andSimilar(it, photos) },
            ),
            preUsed = lead?.artistName?.let(::normalizedArtistName)?.let { setOf(it) }.orEmpty(),
        )
        val discovery = discoveryStation(
            mixes, artists, history.take(150) + local.olderSongs + local.recentSongs.take(100) +
                local.likedSongs + local.songs + history.drop(150),
        )
        val familiar = familiarPicks(local, history, random)
        // A useful ready-to-play card leads when there is no verified recent release.
        // Keep discovery, mood and artist cards varied behind the two familiar mixes.
        val picks = listOfNotNull(lead) + familiar + (rest + listOfNotNull(discovery)).shuffled(random)
        Build(
            picks = picks,
            affinity = learned,
            recent = recentAfter(picks, picked, recent),
        )
    }

    /**
     * [count] of [ranked] at random, the higher an artist sits the likelier —
     * the top of the chart turns up most builds, the rest often enough to
     * keep the row moving.
     */
    internal fun <T> weightedSample(
        ranked: List<T>,
        count: Int,
        random: Random = Random.Default,
    ): List<T> {
        val pool = ranked.withIndex().toMutableList()
        val picked = mutableListOf<T>()
        while (picked.size < count && pool.isNotEmpty()) {
            val weights = pool.map { (ranked.size - it.index).toDouble() }
            var roll = random.nextDouble() * weights.sum()
            val index = weights.indexOfFirst { roll -= it; roll <= 0 }.coerceAtLeast(0)
            picked += pool.removeAt(index).value
        }
        return picked
    }

    /**
     * [count] artists from [ranked], preferring names that were not on the
     * previous row.
     *
     * The fresh part of the chart is sampled first, weighted toward its top as
     * [weightedSample] does; only if there are too few fresh names does the
     * row fall back to the ones it just showed. That is what makes the row
     * change between builds without wandering off the listener's taste: a new
     * face from the same chart rather than a stranger.
     */
    internal fun selectArtists(
        ranked: List<ArtistRef>,
        count: Int,
        recent: Set<String>,
        random: Random = Random.Default,
    ): List<ArtistRef> {
        if (ranked.isEmpty() || count <= 0) return emptyList()
        val unique = ranked.filter { it.browseId != null }
            .distinctBy { normalizedArtistName(it.name) }
        val fresh = unique.filter { it.browseId !in recent }
        val stale = unique.filter { it.browseId in recent }
        val picked = weightedSample(fresh, count, random).toMutableList()
        if (picked.size < count) {
            picked += weightedSample(stale, count - picked.size, random)
        }
        return picked.distinctBy { it.browseId }
    }

    /**
     * [cards] with one card per artist, first come first served. A card with no
     * artist — a mood, a station, a mix — always passes, since it names nobody
     * to duplicate. [preUsed] is for the lead, which is drawn before these and
     * whose artist must not appear again.
     */
    internal fun onePerArtist(
        cards: List<TopPick?>,
        preUsed: Set<String> = emptySet(),
    ): List<TopPick> {
        val used = preUsed.toMutableSet()
        return cards.mapNotNull { card ->
            if (card == null) {
                null
            } else {
                val artist = card.artistName?.let(::normalizedArtistName)
                if (artist == null || used.add(artist)) card else null
            }
        }
    }

    /** The queue a card starts. Never called for [TopPickKind.LATEST_RELEASE], which opens a page. */
    suspend fun queue(pick: TopPick): Result<List<Song>> {
        if (pick.kind == TopPickKind.FAVOURITES || pick.kind == TopPickKind.REDISCOVER) {
            val songs = pick.tracks.map(TopPickTrack::toSong).filter(::isCatalogueTrack)
            return if (songs.isEmpty()) Result.failure(IllegalStateException("empty familiar mix"))
            else Result.success(QueueBuilder.spreadArtists(songs.shuffled()))
        }
        if (pick.kind == TopPickKind.MOOD) return moodQueue(pick)
        val target = pick.watch ?: return Result.failure(IllegalStateException("no queue behind ${pick.kind}"))
        if (pick.kind == TopPickKind.PERSONAL_STATION || pick.kind == TopPickKind.DISCOVERY_STATION) {
            return freshStation(pick, target)
        }
        return YtMusicRepository.watchQueue(target)
    }

    /**
     * A Made for You station that sounds different on every tap.
     *
     * My Supermix and Discover Mix are rebuilt by YouTube about once a day
     * and come back in the same order every time they're asked for, so
     * played as they are, the station opened on the same songs every time.
     * Here the mix is the core — a random half of it — blended with the
     * radios of a few tracks drawn at random from the listener's history, and
     * the whole thing shuffled.
     *
     * A Discovery Station leaves out everything already in that history (and
     * the seed artist, when it's built off an artist's Mix rather than
     * Discover Mix), so what it adds stays new to the listener.
     */
    private suspend fun freshStation(pick: TopPick, target: WatchTarget): Result<List<Song>> = coroutineScope {
        val mix = async { YtMusicRepository.watchQueue(target).getOrNull().orEmpty() }
        val history = async { YtMusicRepository.recentHistory().getOrNull().orEmpty() }
        val known = pick.tracks.map(TopPickTrack::toSong)
        // Discovery waits for current history, concurrently with the primary
        // request, so a song heard since the shelf was built isn't reintroduced.
        val excludedHistory = if (pick.kind == TopPickKind.DISCOVERY_STATION) known + history.await() else emptyList()
        try {
            val batches = fastQueues(listOf<suspend () -> List<Song>>(
                { mix.await() },
                {
                    val seeds = (history.await() + known).filter(::isCatalogueTrack)
                        .distinctBy { it.videoId }.take(SEED_POOL).shuffled().take(SEED_RADIOS)
                    fastQueues(seeds.map { seed ->
                        suspend { YtMusicRepository.watchQueue(WatchTarget("RDAMVM${seed.videoId}", seed.videoId)).getOrNull().orEmpty() }
                    }) { rows -> assembleStation(pick, rows, emptyList(), excludedHistory).isNotEmpty() }
                },
            )) { rows -> assembleStation(pick, rows, emptyList(), excludedHistory).isNotEmpty() }
            val station = assembleStation(pick, batches, emptyList(), excludedHistory)
            if (station.isNotEmpty()) Result.success(station)
            else Result.failure(IllegalStateException("${pick.kind} has no fresh tracks"))
        } finally {
            mix.cancel()
            history.cancel()
        }
    }

    /**
     * Wait for the first usable batch, then give other concurrent requests a
     * small enrichment window. Empty/failed batches never win the race.
     */
    internal suspend fun fastQueues(
        requests: List<suspend () -> List<Song>>,
        usable: (List<Song>) -> Boolean = { it.isNotEmpty() },
    ): List<Song> = coroutineScope {
        val results = Channel<List<Song>>(Channel.UNLIMITED)
        val jobs = requests.map { request ->
            launch {
                val songs = try { request() }
                catch (_: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    emptyList()
                }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { emptyList() }
                results.send(songs)
            }
        }
        val songs = mutableListOf<Song>()
        var remaining = requests.size
        try {
            while (remaining > 0 && !usable(songs)) {
                songs += results.receive()
                remaining--
            }
            if (remaining > 0) withTimeoutOrNull(1_200L) {
                while (remaining > 0) {
                    songs += results.receive()
                    remaining--
                }
            }
            songs
        } finally {
            jobs.forEach { it.cancel() }
            results.cancel()
        }
    }

    private fun isCatalogueTrack(song: Song): Boolean =
        YOUTUBE_ID.matches(song.videoId) && song.localUri == null && song.localPath == null &&
            song.sourceQuality == null && !song.isPodcast

    /** Prefer actual likes and the local play chart; never invent playable IDs. */
    internal fun familiarPicks(local: LocalTaste, history: List<Song>, random: Random): List<TopPick> {
        val recent = QueueBuilder.RecordingIndex(local.recentSongs + history.take(40))
        val blocked = local.dislikedIds
        fun unique(songs: List<Song>): List<Song> {
            val seen = QueueBuilder.RecordingIndex()
            return songs.filter { song ->
                if (!isCatalogueTrack(song) || song.videoId in blocked || seen.contains(song)) false
                else {
                    seen.add(song)
                    true
                }
            }
        }
        fun card(kind: TopPickKind, songs: List<Song>): TopPick? {
            // Preserve the strongest matches when the pool exceeds one queue.
            val anchor = if (kind == TopPickKind.FAVOURITES) 12 else 8
            val pool = songs.take(anchor) + songs.drop(anchor).shuffled(random).take(READY_QUEUE_SIZE - anchor)
            val tracks = QueueBuilder.spreadArtists(pool.shuffled(random))
            if (tracks.isEmpty()) return null
            return TopPick(
                kind = kind,
                images = tracks.map { it.thumbnailUrl?.takeIf(String::isNotBlank)
                    ?: "https://i.ytimg.com/vi/${it.videoId}/mqdefault.jpg" }.distinct().take(4),
                tracks = tracks.map { TopPickTrack.from(it) },
            )
        }
        val heard = unique(local.olderSongs + history.drop(40))
        val historyFavourites = history.groupBy { it.videoId }.values.sortedByDescending { it.size }.map { it.first() }
        val anchors = (0 until 12).flatMap { index ->
            listOfNotNull(local.likedSongs.getOrNull(index), local.songs.getOrNull(index))
        }
        val favourites = unique(anchors + local.songs + local.likedSongs + historyFavourites + local.olderSongs)
        val liked = QueueBuilder.RecordingIndex(local.likedSongs)
        // Rediscovery should reflect repeat listening without turning every slot
        // into the same artist. Reserve a first pass for different channels.
        val counts = history.groupingBy { it.videoId }.eachCount()
        val ranked = heard.filterNot(recent::contains).shuffled(random).sortedByDescending { song ->
            val artistWeight = song.artists.maxOfOrNull { it.browseId?.let { id -> local.artistPlays[id] } ?: 0 }
                ?: song.artistId?.let { local.artistPlays[it] } ?: 0
            (if (liked.contains(song)) 16 else 0) + (counts[song.videoId] ?: 0).coerceAtMost(8) * 2 +
                artistWeight.coerceIn(0, 12)
        }
        val channels = hashSetOf<String>()
        val (first, repeats) = ranked.partition { song ->
            channels.add(song.artistId ?: song.artists.firstOrNull()?.browseId ?: song.artist.trim().lowercase())
        }
        val rediscover = first + repeats
        return listOfNotNull(
            card(TopPickKind.FAVOURITES, favourites),
            card(TopPickKind.REDISCOVER, rediscover),
        )
    }

    /** A short discovery queue is still discovery; never silently add heard tracks. */
    internal fun assembleStation(
        pick: TopPick,
        mix: List<Song>,
        around: List<Song>,
        history: List<Song>,
        random: Random = Random.Default,
    ): List<Song> {
        val discovery = pick.kind == TopPickKind.DISCOVERY_STATION
        val played = QueueBuilder.RecordingIndex(if (discovery) history + pick.tracks.map(TopPickTrack::toSong) else emptyList())
        val excluded = if (discovery) pick.exclude.toHashSet() else emptySet()
        val seedArtists = pick.artistName?.takeIf { discovery }?.let(QueueBuilder::artistSet).orEmpty()
        val selected = mutableListOf<Song>()
        fun addFrom(rows: List<Song>, maxTotal: Int) {
            for (song in rows) {
                if (selected.size >= maxTotal) break
                if (song.videoId in excluded || played.contains(song)) continue
                if (QueueBuilder.artistSet(song.artist).any { it in seedArtists }) continue
                selected.add(song)
                played.add(song)
            }
        }

        val shuffledMix = mix.shuffled(random)
        addFrom(shuffledMix, STATION_FROM_MIX)
        addFrom(around.shuffled(random), STATION_SIZE)
        // When radio has few usable results, fill from the rest of the same mix.
        addFrom(shuffledMix, STATION_SIZE)
        return QueueBuilder.spreadArtists(selected.shuffled(random))
    }

    /** History tracks a station's extra radios are seeded from: the recent end of it. */
    private const val SEED_POOL = 40
    private const val SEED_RADIOS = 3
    private const val STATION_FROM_MIX = 30
    private const val STATION_SIZE = 60

    // ---- Cards --------------------------------------------------------------

    private class ArtistCard(val page: ArtistPage, val browseId: String) {
        val name: String get() = page.name.orEmpty()

        /**
         * The page's "Fans might also like", by name, without the artist
         * themselves — YouTube can list a second channel of the same person
         * there — and without repeats. A few more than a card shows, so an
         * artist Apple has no photo of can be passed over.
         */
        val relatedNames: List<String> get() = related.keys.toList()

        /** [relatedNames] → each one's channel, which their Apple photo is checked against. */
        val related: Map<String, String> by lazy {
            val own = normalizedArtistName(name)
            page.sections
                .firstOrNull { shelf -> shelf.items.isNotEmpty() && shelf.items.all { it.browseId?.startsWith("UC") == true } }
                ?.items.orEmpty()
                .filter { it.browseId != browseId }
                .filter { normalizedArtistName(it.title).let { key -> key.isNotEmpty() && key != own } }
                .distinctBy { normalizedArtistName(it.title) }
                .take(RELATED_CANDIDATES)
                .associate { it.title to it.browseId!! }
        }
    }

    private const val RELATED_CANDIDATES = 4

    /** Native catalogue art is always available as a fallback to a verified, cached portrait. */
    private fun artistPhotos(artists: List<ArtistCard>): Map<String, String> = buildMap {
        artists.forEach { artist ->
            val own = AppleArtistPhotos.cachedPhoto(artist.name)
                ?: artist.page.thumbnailUrl?.takeIf(String::isNotBlank)
            own?.let { put(artist.name, it) }
            artist.page.sections.flatMap { it.items }.forEach { item ->
                if (artist.related[item.title] == item.browseId && item.browseId != null) {
                    val photo = AppleArtistPhotos.cachedPhoto(item.title)
                        ?: item.thumbnailUrl?.takeIf(String::isNotBlank)
                    photo?.let { put(item.title, it) }
                }
            }
        }
    }

    private suspend fun latestRelease(
        artists: List<ArtistCard>,
        shownPicks: Set<String> = emptySet(),
        year: Int,
        month: Int,
    ): TopPick? {
        data class Candidate(val rank: Int, val artist: ArtistCard, val item: ShelfItem, val year: Int, val single: Boolean)
        val candidates = artists.flatMapIndexed { rank, artist ->
            // The release shelves are the ones of albums (MPRE… pages). Each is
            // newest first, so only its lead card is a candidate.
            artist.page.sections
                .mapNotNull { shelf -> shelf.items.firstOrNull()?.takeIf { it.browseId?.startsWith("MPRE") == true } }
                .map { item ->
                    Candidate(rank, artist, item, yearOf(item.subtitle), SINGLE.containsMatchIn(item.subtitle))
                }
        }
        // Newest year first. Within a year a single wins: a bare-year "album"
        // on a big artist's page is as often one of YouTube's auto-made
        // compilations as a real record, and a single never is.
        // Do not promote a years-old back catalogue album as a new release.
        val earliestYear = if (month <= 2) year - 1 else year
        val ordered = candidates.filter { it.year in earliestYear..year }.sortedWith(
            compareByDescending<Candidate> { it.year }.thenByDescending { it.single }.thenBy { it.rank },
        )
        // An artist landing page can contain other artists' albums, videos,
        // compilations or "featured on" shelves. Verify the actual release
        // credit before claiming it is new from the listener's favourite.
        val candidatesByPreference = ordered.sortedBy { candidate ->
            if (pickSignature(TopPickKind.LATEST_RELEASE, candidate.artist.name,
                    candidate.item.title) in shownPicks) 1 else 0
        }.distinctBy { it.item.browseId }.take(3)
        val verified = coroutineScope {
            candidatesByPreference.map { candidate -> async {
                val id = candidate.item.browseId ?: return@async null
                val header = withTimeoutOrNull(2200L) {
                    YtMusicRepository.releaseHeader(id).getOrNull()
                } ?: return@async null
                if (!releaseCreditsMatch(candidate.artist.name, header.subtitle) &&
                    !releaseCreditsMatch(candidate.artist.name, header.playlistAuthor)) return@async null
                val headerYear = yearOf(header.subtitle)
                if (headerYear != 0 && headerYear !in earliestYear..year) return@async null
                TopPick(
                    kind = TopPickKind.LATEST_RELEASE,
                    title = header.title,
                    subtitle = candidate.item.subtitle,
                    artistName = candidate.artist.name,
                    images = listOfNotNull(header.thumbnailUrl ?: candidate.item.thumbnailUrl),
                    browseId = id,
                )
            } }.awaitAll()
        }
        return verified.firstOrNull { it != null }
    }

    /** Match complete artist credits, not substrings of a different name. */
    internal fun releaseCreditsMatch(artist: String, credits: String?): Boolean {
        val expected = normalizedArtistName(artist)
        if (expected.isBlank() || credits.isNullOrBlank()) return false
        return credits.split('•', '·').any { part ->
            normalizedArtistName(part) == expected ||
                QueueBuilder.artistSet(part).any { normalizedArtistName(it) == expected }
        }
    }

    private fun personalStation(mixes: Map<Mix, ShelfItem>, history: List<Song>, local: LocalTaste): TopPick? {
        val watch = mixes[Mix.SUPERMIX]?.watchTarget()
            // No Supermix (signed out, or a feed without one): a radio off the
            // track the listener plays most, which is the same idea built by hand.
            ?: (local.songs.firstOrNull() ?: history.firstOrNull())?.let { song ->
                WatchTarget(playlistId = "RDAMVM${song.videoId}", videoId = song.videoId)
            }
            ?: return null
        val seeds = (local.likedSongs + local.songs + history).filter(::isCatalogueTrack)
            .distinctBy { it.videoId }.take(SEED_POOL)
        return TopPick(kind = TopPickKind.PERSONAL_STATION, watch = watch, tracks = seeds.map { TopPickTrack.from(it) })
    }

    private fun moodPick(now: LocalDateTime, local: LocalTaste, recent: List<String>, random: Random = Random.Default): TopPick =
        TopPick(
            kind = TopPickKind.MOOD,
            mood = moodFor(now, random, local.genres, recent),
            hints = (local.genres.map { it.lowercase(Locale.ROOT) } + regionHints()).distinct(),
        )

    private fun andSimilar(artist: ArtistCard, photos: Map<String, String>): TopPick? {
        val radio = artist.page.radio ?: return null
        val face = photos[artist.name]
        val related = artist.relatedNames
            .mapNotNull { photos[it] }
            // Two names can share one photo; one face per circle.
            .filter { it != face }
            .distinct()
            .take(2)
        return TopPick(
            kind = TopPickKind.ARTIST_AND_SIMILAR,
            title = artist.name,
            artistName = artist.name,
            artistBrowseId = artist.browseId,
            images = if (face == null) emptyList() else listOf(face) + related,
            watch = radio,
        )
    }

    private fun featured(artist: ArtistCard, photos: Map<String, String>): TopPick? {
        val shuffle = artist.page.shuffle ?: artist.page.radio ?: return null
        val face = photos[artist.name]
        return TopPick(
            kind = TopPickKind.FEATURED_ARTIST,
            title = artist.name,
            subtitle = artist.page.monthlyListenerCount ?: artist.page.subscriberCountText.orEmpty(),
            artistName = artist.name,
            artistBrowseId = artist.browseId,
            images = listOfNotNull(face),
            watch = shuffle,
        )
    }

    private fun discoveryStation(
        mixes: Map<Mix, ShelfItem>,
        artists: List<ArtistCard>,
        history: List<Song>,
    ): TopPick? {
        mixes[Mix.DISCOVER]?.watchTarget()?.let { watch ->
            return TopPick(kind = TopPickKind.DISCOVERY_STATION, watch = watch, exclude = history.map { it.videoId }.distinct().take(KNOWN_RECORDINGS),
                tracks = history.distinctBy { it.videoId }.take(KNOWN_RECORDINGS).map { TopPickTrack.from(it) })
        }
        // No Discover Mix: the top artist's Mix with everything already heard
        // filtered out at play time — see [queue].
        val seed = artists.firstOrNull { it.page.radio != null } ?: return null
        val radio = seed.page.radio ?: return null
        return TopPick(
            kind = TopPickKind.DISCOVERY_STATION,
            artistName = seed.name,
            watch = radio,
            exclude = history.map { it.videoId }.distinct().take(KNOWN_RECORDINGS),
            tracks = history.distinctBy { it.videoId }.take(KNOWN_RECORDINGS).map { TopPickTrack.from(it) },
        )
    }

    // ---- Artists ------------------------------------------------------------

    /**
     * The listener's artists, best first. Each history row counts once, with
     * a little extra the more recent it is; the app's own chart adds a smaller
     * share by position. Only artists with a channel id take part — a card
     * needs the page, and a bare name would need a search to find one.
     */
    internal fun rankArtists(
        history: List<Song>,
        local: List<ArtistRef>,
        affinity: Map<String, Double> = emptyMap(),
    ): List<ArtistRef> {
        val scores = LinkedHashMap<String, Pair<String, Double>>()
        fun credit(id: String?, name: String, weight: Double) {
            if (id == null || !id.startsWith("UC") || name.isBlank()) return
            if (name.equals("Various Artists", ignoreCase = true)) return
            val (_, score) = scores[id] ?: (name to 0.0)
            scores[id] = name to score + weight
        }
        // The account's history is the strongest signal: every row counts
        // once, with a little extra the more recent it is.
        history.forEachIndexed { index, song ->
            val recency = 1.0 - index.toDouble() / history.size.coerceAtLeast(1)
            val lead = song.artists.firstOrNull { it.browseId != null }
            if (lead != null) credit(lead.browseId, lead.name, 1.0 + recency * 0.5)
            else credit(song.artistId, song.artist, 1.0 + recency * 0.5)
        }
        // The app's own chart is the second opinion, and all there is signed
        // out. It is also the only signal that keeps score while history is
        // unavailable, which is why it feeds [updateAffinity] too.
        local.forEachIndexed { index, artist ->
            credit(artist.browseId, artist.name, (local.size - index).toDouble() * 0.5)
        }
        // Affinity is the long memory: it was built from past history and
        // charts, decayed a little each build, and only reinforces artists
        // still present in one of today's signals. A name we no longer have a
        // channel or spelling for is dropped rather than guessed at.
        if (affinity.isNotEmpty()) {
            scores.entries.toList().forEach { (id, value) ->
                val bonus = affinity[id] ?: return@forEach
                if (bonus <= 0.0) return@forEach
                scores[id] = value.first to value.second + bonus * AFFINITY_WEIGHT
            }
        }
        return scores.entries
            .sortedByDescending { it.value.second }
            .map { ArtistRef(name = it.value.first, browseId = it.key) }
    }

    /**
     * The next build's affinity map: yesterday's scores decayed, then each
     * artist in [history] credited by how recently they were heard and each
     * artist in the local chart credited by position and play count.
     *
     * Decaying before crediting is what makes it learn rather than total: a
     * month of steady listening stays near the top, a burst of one album fades
     * back over a few builds, and the row follows.
     */
    internal fun updateAffinity(
        previous: Map<String, Double>,
        history: List<Song>,
        local: LocalTaste,
    ): Map<String, Double> {
        val next = LinkedHashMap<String, Double>()
        previous.forEach { (id, score) ->
            if (id.startsWith("UC") && score > 0.0) next[id] = score * AFFINITY_DECAY
        }
        history.forEachIndexed { index, song ->
            val id = song.artists.firstOrNull { it.browseId != null }?.browseId
                ?: song.artistId
            if (id == null || !id.startsWith("UC")) return@forEachIndexed
            val recency = 1.0 - index.toDouble() / history.size.coerceAtLeast(1)
            next[id] = (next[id] ?: 0.0) + 1.0 + recency * 0.75
        }
        local.artists.forEachIndexed { index, artist ->
            val id = artist.browseId?.takeIf { it.startsWith("UC") } ?: return@forEachIndexed
            val position = (local.artists.size - index).toDouble()
            val plays = local.artistPlays[id]?.coerceAtMost(PLAYS_CAP)?.toDouble() ?: 0.0
            next[id] = (next[id] ?: 0.0) + position * 0.5 + plays * 0.2
        }
        // A like is intentional feedback, even if a track was not played this month.
        local.likedSongs.asSequence().filter { it.videoId !in local.dislikedIds }
            .distinctBy { it.videoId }.take(80).forEach { song ->
                val id = song.artists.firstOrNull { it.browseId != null }?.browseId ?: song.artistId
                if (id != null && id.startsWith("UC")) next[id] = (next[id] ?: 0.0) + 2.0
            }
        return next.entries
            .filter { it.value > 0.01 }
            .sortedByDescending { it.value }
            .take(AFFINITY_LIMIT)
            .associate { it.key to it.value }
    }

    /**
     * The memory the next build reads. The picks just drawn and the artists
     * they were built from are named first, then what was already remembered;
     * the list is trimmed to [RECENT_LIMIT] so it stays a rotation window
     * rather than a permanent ban.
     */
    private fun recentAfter(
        picks: List<TopPick>,
        artists: List<ArtistRef>,
        previous: List<String>,
    ): List<String> {
        val fresh = buildList {
            addAll(picks.map(::pickSignature))
            addAll(artists.mapNotNull { it.browseId?.takeIf { id -> id.startsWith("UC") } }
                .map { ARTIST_PREFIX + it })
        }
        return (fresh + previous).distinct().take(RECENT_LIMIT)
    }

    // ---- Mixes --------------------------------------------------------------

    private enum class Mix { SUPERMIX, DISCOVER, NEW_RELEASE }

    /**
     * The account's mixes. All of them are `RDTMAK…` playlists, so the id says
     * "a mix" but not which; the title does, in English. In another interface
     * language only the Supermix is placed, as the lead mix, which is where
     * YouTube puts it.
     */
    private suspend fun findMixes(homeShelves: List<HomeShelf>): Map<Mix, ShelfItem> {
        val onHome = homeShelves.flatMap { it.items }.filter { it.isMix() }
        val found = mutableMapOf<Mix, ShelfItem>()
        fun add(item: ShelfItem, key: String) {
            val title = key.lowercase(Locale.ROOT)
            val kind = when {
                "supermix" in title -> Mix.SUPERMIX
                "discover" in title -> Mix.DISCOVER
                "new release" in title -> Mix.NEW_RELEASE
                else -> null
            }
            if (kind != null && item.isMix()) found.putIfAbsent(kind, item)
        }
        onHome.forEach { add(it, it.title) }
        if (found.size < Mix.entries.size) {
            YtMusicRepository.mixedForYouKeyed().getOrNull().orEmpty().forEach { add(it.item, it.englishTitle) }
        }
        return found
    }

    private fun ShelfItem.isMix(): Boolean =
        browseId?.removePrefix("VL")?.startsWith("RDTMAK") == true

    private fun ShelfItem.watchTarget(): WatchTarget? =
        browseId?.removePrefix("VL")?.let { WatchTarget(playlistId = it) }

    // ---- Moods --------------------------------------------------------------

    /**
     * A mood at random, leaning on the hour: most of the time one that suits
     * it (Focus mid-morning, Love late in the evening), sometimes any of
     * them. Only Apple's seven Find Your Mood moods, as on Apple Music's own
     * Top Picks — the activities live in Find Your Mood's Show all.
     */
    fun moodFor(
        now: LocalDateTime,
        random: Random = Random.Default,
        genres: List<String> = emptyList(),
        recent: List<String> = emptyList(),
    ): TopPickMood {
        val suited = when (now.hour) {
            in 5..8 -> listOf(TopPickMood.ENERGY, TopPickMood.FEEL_GOOD, TopPickMood.FOCUS)
            in 9..11 -> listOf(TopPickMood.FOCUS, TopPickMood.FEEL_GOOD, TopPickMood.ENERGY)
            in 12..16 -> listOf(TopPickMood.FEEL_GOOD, TopPickMood.FOCUS, TopPickMood.ENERGY, TopPickMood.RELAX)
            in 17..19 -> listOf(TopPickMood.ENERGY, TopPickMood.FEEL_GOOD, TopPickMood.RELAX)
            in 20..22 -> listOf(TopPickMood.LOVE, TopPickMood.RELAX, TopPickMood.HEARTBREAK, TopPickMood.FEEL_GOOD)
            else -> listOf(TopPickMood.RELAX, TopPickMood.FEELING_BLUE, TopPickMood.HEARTBREAK, TopPickMood.LOVE)
        }
        val core = TopPickMood.entries.filter { it.isCoreMood }
        val previouslyShown = recent.take(20).filter { it.startsWith(PICK_PREFIX + TopPickKind.MOOD.name + ":") }
            .map { it.substringAfterLast(':') }.take(2).toSet()
        val candidates = (if (random.nextFloat() < 0.8f) suited else core)
            .let { pool -> pool.filterNot { it.name.lowercase(Locale.ROOT) in previouslyShown }.ifEmpty { pool } }
        val genreText = genres.joinToString(" ").lowercase(Locale.ROOT)
        val matching = candidates.filter { mood ->
            when (mood) {
                TopPickMood.ENERGY -> listOf("dance", "electronic", "rock", "hip hop", "hip-hop")
                TopPickMood.RELAX -> listOf("acoustic", "ambient", "jazz", "chill")
                TopPickMood.FOCUS -> listOf("instrumental", "classical", "lofi", "lo-fi")
                TopPickMood.LOVE -> listOf("romance", "romantic", "love")
                TopPickMood.FEEL_GOOD -> listOf("pop", "dance", "happy")
                else -> emptyList()
            }.any { it in genreText }
        }
        return (candidates + matching + matching).random(random)
    }

    /**
     * A mood's queue: the mood's own playlists, played as they are and
     * shuffled together. Not a playlist *radio* — a radio wanders off to
     * whatever sounds like the seed, and a Love station drifted into plain
     * feel-good pop within a few tracks.
     *
     * The category is shelves of playlists by scene ("Romantic Bollywood &
     * Indian", "Pop romance", …). A shelf naming the listener's own scene
     * wins; two of its playlists are drawn at random and mixed.
     */
    private suspend fun moodQueue(pick: TopPick): Result<List<Song>> = coroutineScope {
        val mood = pick.mood ?: return@coroutineScope Result.failure(IllegalStateException("mood card without a mood"))
        val shelves = YtMusicRepository.moodGenreShelves(TopPickMood.CATEGORY_BROWSE_ID, mood.params)
            .getOrElse { return@coroutineScope Result.failure(it) }
        val playlists = { shelf: HomeShelf -> shelf.items.filter { it.browseId?.startsWith("VL") == true } }
        val candidates = shelves.filter { playlists(it).isNotEmpty() }
        val score = { shelf: HomeShelf ->
            val title = shelf.title.lowercase(Locale.ROOT)
            2 * mood.shelfWords.count { it in title } + pick.hints.count { it.isNotBlank() && it in title }
        }
        val best = candidates.maxOfOrNull(score)
            ?: return@coroutineScope Result.failure(IllegalStateException("no playlists for $mood"))
        // With no scene in common, any shelf of the mood will do.
        val shelf = candidates.filter { score(it) == best }.random()
        val chosen = playlists(shelf).take(6).shuffled().take(MOOD_PLAYLISTS)
        val seen = QueueBuilder.RecordingIndex()
        val songs = fastQueues(chosen.map { item ->
            suspend {
                val playlistId = item.browseId!!.removePrefix("VL")
                // As a watch queue, so YouTube hands over each official video's
                // song version directly; the playlist page only lists videos.
                YtMusicRepository.playlistAsAudio(playlistId).getOrNull()?.takeIf { it.isNotEmpty() }
                    ?: YtMusicRepository.browseSongs(item.browseId).getOrNull()?.songs.orEmpty()
            }
        })
            // A row YouTube couldn't pair stays the video, and plays as one;
            // the player menu's version switch turns it into the song.
            .filter { song -> if (seen.contains(song)) false else { seen.add(song); true } }
            .shuffled()
            .take(MOOD_QUEUE)
            .let { QueueBuilder.spreadArtists(it) }
        if (songs.isEmpty()) Result.failure(IllegalStateException("$mood playlists were empty"))
        else Result.success(songs)
    }

    private const val MOOD_PLAYLISTS = 3
    private const val MOOD_QUEUE = 60

    /**
     * A mood station for a Find Your Mood tile — the same queue the Mood for
     * You card plays, steered toward the listener's scene by [hints].
     */
    fun moodStation(mood: TopPickMood, hints: List<String> = regionHints()): TopPick =
        TopPick(kind = TopPickKind.MOOD, mood = mood, hints = hints)

    fun regionHints(): List<String> = when (Locale.getDefault().country) {
        "IN" -> listOf("bollywood", "indian", "hindi", "punjabi", "desi", "tamil", "telugu", "malayalam", "kannada")
        "PK" -> listOf("pakistani", "urdu", "punjabi")
        "KR" -> listOf("k-pop", "korean")
        "JP" -> listOf("j-pop", "japanese")
        "BR" -> listOf("brazil", "sertanejo", "funk")
        "MX", "ES", "AR", "CO", "CL", "PE" -> listOf("latin", "latino", "reggaeton")
        else -> emptyList()
    }

    private val YEAR = Regex("""\b(19|20)\d{2}\b""")
    private val SINGLE = Regex("""\b(Single|EP)\b""")

    private fun yearOf(subtitle: String): Int =
        YEAR.findAll(subtitle).lastOrNull()?.value?.toIntOrNull() ?: 0

    // ---- Memory -------------------------------------------------------------

    /**
     * What one pick is called in [Build.recent]: kind, artist and title, in a
     * form that survives the feed's spelling and capitalisation drifting.
     */
    private fun pickSignature(pick: TopPick): String = pickSignature(
        kind = pick.kind,
        artist = pick.artistName.orEmpty(),
        title = pick.mood?.name ?: pick.title,
    )

    private fun pickSignature(kind: TopPickKind, artist: String, title: String): String =
        PICK_PREFIX + kind.name + ":" + normalizedArtistName(artist) + ":" + title.trim().lowercase(Locale.ROOT)

    // ---- Storage ------------------------------------------------------------

    /** An hourly row as stored on disk, so Home can paint it before any request. */
    @Serializable
    data class Stored(
        val listener: String?,
        /** The hour it was built in, e.g. `2026-10-21T15`. */
        val day: String,
        val picks: List<TopPick>,
        /** [AppleArtistPhotos]' answers, misses included, so the next build doesn't ask again. */
        val photos: Map<String, String> = emptyMap(),
        /** Artists the listener actually plays, decayed each build — see [updateAffinity]. */
        val affinity: Map<String, Double> = emptyMap(),
        /** Artists and picks the last rows carried, so the next one rotates — see [recentAfter]. */
        val recent: List<String> = emptyList(),
        val version: Int = 1,
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(stored: Stored): String = json.encodeToString(Stored.serializer(), stored)

    fun decode(text: String): Stored? = runCatching { json.decodeFromString(Stored.serializer(), text) }.getOrNull()
}
