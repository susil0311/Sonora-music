package moe.susil.sonora.data

import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import moe.susil.sonora.data.model.BrowseType
import moe.susil.sonora.data.model.SearchFilter
import moe.susil.sonora.data.model.SearchResult
import java.util.concurrent.ConcurrentHashMap

internal fun catalogueArtists(rows: List<SearchResult>): List<FavouriteArtist> =
    rows.mapNotNull { result ->
        val item = (result as? SearchResult.Browse)?.item ?: return@mapNotNull null
        if (item.type != BrowseType.ARTIST) return@mapNotNull null
        FavouriteArtist(item.browseId, item.title.trim(), item.thumbnailUrl)
            .takeIf(MusicTastePreferences::valid)
    }.distinctBy { it.id }

/** Use linked, credited artists from real catalogue tracks as a fallback.
 * Never present a track's album cover as an artist portrait. */
internal fun creditedArtists(rows: List<SearchResult>): List<FavouriteArtist> =
    rows.flatMap { row ->
        val song = when (row) {
            is SearchResult.Track -> row.song
            is SearchResult.TopTrack -> row.song
            else -> null
        } ?: return@flatMap emptyList()
        if (song.isVideo) return@flatMap emptyList()
        song.artists.mapNotNull { ref ->
            ref.browseId?.let { id -> FavouriteArtist(id, ref.name.trim()) }
        }.ifEmpty {
            listOfNotNull(song.artistId?.let { id ->
                FavouriteArtist(id, song.artist.substringBefore('•').substringBefore(',').trim())
            })
        }
    }.filter(MusicTastePreferences::valid).distinctBy { it.id }

/** First-page relevance is approximate, but each selected language has its own
 * catalogue lookup. A round robin gives small language groups visible space. */
internal fun wovenArtists(groups: List<List<FavouriteArtist>>, limit: Int = 72): List<FavouriteArtist> {
    if (limit <= 0) return emptyList()
    val unique = HashSet<String>()
    val result = ArrayList<FavouriteArtist>(minOf(limit, 72))
    for (index in 0 until (groups.maxOfOrNull { it.size } ?: 0)) {
        for (group in groups) {
            val artist = group.getOrNull(index) ?: continue
            if (!unique.add(artist.id)) continue
            result += artist
            if (result.size == limit) return result
        }
    }
    return result
}

internal const val ARTISTS_PER_LANGUAGE = 96
private val discoveryThemes = listOf(
    "classic hits", "composers", "playback singers", "independent music",
    "trending songs", "1980s hits", "1990s hits", "2000s hits", "2010s hits",
    "legendary singers", "1970s hits", "new releases",
)
internal val artistDiscoveryPages get() = discoveryThemes.size + 1

internal fun mergeArtistPage(current: List<FavouriteArtist>, incoming: List<FavouriteArtist>) =
    (current + incoming).distinctBy { it.id }.take(ARTISTS_PER_LANGUAGE)

internal suspend fun discoverArtistPage(
    language: MusicLanguage,
    page: Int,
    lookup: suspend (String, SearchFilter) -> Result<List<SearchResult>>,
): Result<List<FavouriteArtist>> {
    if (page == 0 && language == MusicLanguage.OTHER) {
        return lookup("top music artists", SearchFilter.ARTISTS).map { catalogueArtists(it) }
    }
    if (page == 0) {
        val initial = findLanguageArtists(language, lookup)
        if (language != MusicLanguage.TAMIL) return initial
        val base = initial.getOrNull().orEmpty()
        val composers = listOf(
            "Ilaiyaraaja" to setOf("ilaiyaraaja", "ilaiyaraja", "ilayaraja"),
            "A. R. Rahman" to setOf("arrahman"),
            "Yuvan Shankar Raja" to setOf("yuvanshankarraja"),
        )
        // Reuse credits first. Only resolve missing names, never guess channel IDs.
        val featured = coroutineScope {
            composers.map { (name, aliases) ->
                async {
                    fun matches(artist: FavouriteArtist) =
                        artist.name.lowercase().filter(Char::isLetter) in aliases
                    base.firstOrNull(::matches) ?: catalogueArtists(
                        lookup(name, SearchFilter.ARTISTS).getOrNull().orEmpty()
                    ).firstOrNull(::matches)
                }
            }.awaitAll().filterNotNull()
        }
        return if (featured.isEmpty()) initial else Result.success(mergeArtistPage(featured, base))
    }
    val theme = discoveryThemes[page - 1]
    val filter = if (theme == "composers" || theme.endsWith("singers")) SearchFilter.ARTISTS else SearchFilter.SONGS
    val query = if (language == MusicLanguage.OTHER) theme else "${language.label} $theme"
    return lookup(query, filter).map { rows ->
        if (filter == SearchFilter.ARTISTS) catalogueArtists(rows) else creditedArtists(rows)
    }
}

internal suspend fun findLanguageArtists(
    language: MusicLanguage,
    lookup: suspend (String, SearchFilter) -> Result<List<SearchResult>>,
): Result<List<FavouriteArtist>> {
    if (language == MusicLanguage.OTHER) return Result.success(emptyList())
    // Language-specific tracks provide stronger relevance than an artist-name
    // keyword alone. Use the actual linked credits first, then enrich matching
    // channel ids with artist portraits and fill remaining slots.
    val songs = lookup("${language.label} popular songs", SearchFilter.SONGS)
    val credits = creditedArtists(songs.getOrNull().orEmpty())
    val named = lookup("${language.label} music artists", SearchFilter.ARTISTS)
    val portraits = catalogueArtists(named.getOrNull().orEmpty())
    val byId = portraits.associateBy { it.id }
    val all = (credits.map { byId[it.id] ?: it } + portraits).distinctBy { it.id }.take(16)
    return if (all.isNotEmpty() || (named.isSuccess && songs.isSuccess)) Result.success(all)
    else Result.failure(named.exceptionOrNull() ?: songs.exceptionOrNull()
        ?: IllegalStateException("Artist suggestions unavailable"))
}

/** Small, process-local metadata cache. No persistent profile or playback work. */
internal object FavouriteArtistDiscovery {
    private const val TTL_MS = 10 * 60_000L
    private data class Cached(val time: Long, val artists: List<FavouriteArtist>)
    private val cache = ConcurrentHashMap<Pair<MusicLanguage, Int>, Cached>()

    private val locks = MusicLanguage.entries.associateWith { Mutex() }

    suspend fun forLanguage(language: MusicLanguage, page: Int = 0): Result<List<FavouriteArtist>> = locks.getValue(language).withLock {
        val now = android.os.SystemClock.elapsedRealtime()
        cache[language to page]?.takeIf { now - it.time in 0L until TTL_MS }?.let { return@withLock Result.success(it.artists) }
        discoverArtistPage(language, page) { query, filter ->
            withTimeoutOrNull(4_500L) {
                YtMusicRepository.searchPage(query, filter, anonymous = true).map { it.rows }
            } ?: Result.failure(IllegalStateException("Artist lookup timed out"))
        }.onSuccess { artists ->
            if (artists.isNotEmpty()) cache[language to page] = Cached(android.os.SystemClock.elapsedRealtime(), artists)
        }
    }
}

/** Prefer linked artist cards. Fill sparse pages from credited collaborators. */
internal fun relatedArtists(
    page: moe.susil.sonora.data.model.ArtistPage,
    excluded: Set<String>,
    limit: Int = 6,
): List<FavouriteArtist> {
    val cards = page.sections.asSequence().flatMap { it.items.asSequence() }
        .filter { it.videoId == null }
        .mapNotNull { item ->
            item.browseId?.let { FavouriteArtist(it, item.title.trim(), item.thumbnailUrl) }
        }
    val credits = page.songs.asSequence().flatMap { it.artists.asSequence() }
        .mapNotNull { ref -> ref.browseId?.let { FavouriteArtist(it, ref.name.trim()) } }
    return (cards + credits).filter { it.id !in excluded && MusicTastePreferences.valid(it) }
        .distinctBy { it.id }.take(limit).toList()
}

/** Only count collaborators on songs that actually credit the selected channel. */
internal fun artistCollaborators(seed: String, rows: List<SearchResult>): List<FavouriteArtist> =
    rows.flatMap { row ->
        val song = when (row) {
            is SearchResult.Track -> row.song
            is SearchResult.TopTrack -> row.song
            else -> null
        } ?: return@flatMap emptyList()
        if (song.isVideo || (song.artistId != seed && song.artists.none { it.browseId == seed })) {
            return@flatMap emptyList()
        }
        creditedArtists(listOf(row)).filterNot { it.id == seed }
    }.groupBy { it.id }.values.sortedByDescending { it.size }.map { it.first() }

/** Prefer unseen channels. Only promote existing tiles from below the visible rows. */
internal fun recommendationsForPick(
    candidates: List<FavouriteArtist>,
    grid: List<FavouriteArtist>,
    protectedIds: Set<String>,
    lastVisible: Int,
): List<FavouriteArtist> {
    val positions = grid.withIndex().associate { it.value.id to it.index }
    val (fresh, existing) = candidates.distinctBy { it.id }
        .filterNot { it.id in protectedIds }
        .partition { it.id !in positions }
    return (fresh + existing.filter { positions.getValue(it.id) > lastVisible }).take(6)
}
