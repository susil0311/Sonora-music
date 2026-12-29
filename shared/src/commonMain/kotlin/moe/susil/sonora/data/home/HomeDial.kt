/*
 * Home dials (Speed Dial & Artists), ported from Laya / Melo (GPL-3.0)
 * and adapted for Sonora's Home shelves.
 */
package moe.susil.sonora.data.home

import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.ShelfItem
import moe.susil.sonora.data.model.Song

enum class DialKind { TRACK, ALBUM, PLAYLIST, ARTIST }

/** Feed recommendations or explicitly selected listening history. */
enum class HomeDialSource { FOR_YOU, HISTORY }

val ShelfItem.dialKind: DialKind?
    get() {
        if (videoId != null) return DialKind.TRACK
        val id = browseId ?: return null
        return when {
            id.startsWith("MPRE") || id.startsWith("OLAK") -> DialKind.ALBUM
            id.startsWith("VL") || id.startsWith("RD") || id.startsWith("PL") -> DialKind.PLAYLIST
            id.startsWith("UC") || id.startsWith("MPLA") -> DialKind.ARTIST
            else -> null
        }
    }

val ShelfItem.dialId: String get() = videoId ?: browseId ?: title

fun Song.toDialShelfItem(): ShelfItem = ShelfItem(title, artist, thumbnailUrl, videoId, null, isVideo = isVideo)

data class DialEntry(
    val item: ShelfItem,
    val pinned: Boolean = false,
    val isNewRelease: Boolean = false,
)

object SpeedDial {
    const val COLUMNS = 3
    const val MAX_ITEMS = 36

    fun shelfRank(title: String): Int = when (title.trim().lowercase()) {
        "speed dial" -> 0
        "listen again", "nghe lại", "もう一度聴く", "nochmal hören", "à réécouter", "escuchar de nuevo", "ouvir novamente" -> 1
        "forgotten favorites", "forgotten favourites" -> 2
        "quick picks", "schnellauswahl", "sélection rapide", "selección rápida", "escolhas rápidas" -> 3
        else -> OTHER
    }
    private const val OTHER = 4

    fun listeningScore(plays: Int, listenedMs: Long, ageDays: Double): Double {
        val engagement = (listenedMs / (plays.coerceAtLeast(1) * 120000.0)).coerceIn(0.2, 1.0)
        return (1.0 + plays) * engagement / (1.0 + ageDays.coerceAtLeast(0.0) / 30.0)
    }

    fun diversify(items: List<ShelfItem>): List<ShelfItem> {
        val artists = mutableSetOf<String>()
        val (first, _) = items.partition {
            it.subtitle.isBlank() || artists.add(it.subtitle.trim().lowercase())
        }
        return first.take(9) + (items - first.take(9).toSet())
    }

    fun pool(
        shelves: List<HomeShelf>,
        recents: List<ShelfItem> = emptyList(),
        hidden: Set<String> = emptySet(),
        withArtists: Boolean = true,
        source: HomeDialSource = HomeDialSource.FOR_YOU,
        mostPlayed: List<ShelfItem> = emptyList(),
    ): List<ShelfItem> {
        fun ranked(rank: Int) = shelves.filter { shelfRank(it.title) == rank }.flatMap { it.items }
        val listening = if (source == HomeDialSource.HISTORY) diversify((mostPlayed + recents).distinctBy { it.dialId }) else recents + mostPlayed
        val items = if (source == HomeDialSource.HISTORY) listening else
            ranked(0) + ranked(1) + listening + ranked(2) + ranked(3) +
                shelves.filter { shelfRank(it.title) == OTHER }.flatMap { it.items }
        return items.asSequence()
            .filter { it.dialKind != null }
            .filterNot { withArtists && it.dialKind == DialKind.ARTIST }
            .filterNot { it.dialId in hidden }
            .distinctBy { it.dialId }
            .take(MAX_ITEMS)
            .toList()
    }

    /** Deal moods across shelves, rather than filling the grid from just the first shelf. */
    fun moodPool(shelves: List<HomeShelf>, hidden: Set<String> = emptySet()): List<ShelfItem> {
        val longest = shelves.maxOfOrNull { it.items.size } ?: return emptyList()
        val picks = (0 until longest).asSequence()
            .flatMap { index -> shelves.asSequence().mapNotNull { it.items.getOrNull(index) } }
            .filter { it.dialKind != null && it.dialId !in hidden }
        return picks.filter { it.dialKind == DialKind.TRACK }.distinctBy { it.dialId }.take(MAX_ITEMS).toList().ifEmpty {
            picks.filterNot { it.dialKind == DialKind.ARTIST }.distinctBy { it.dialId }.take(MAX_ITEMS).toList()
        }
    }

    /** Keep the visible deal stable; pins remain visible when the next refresh changes the feed. */
    fun stableDeal(previous: List<ShelfItem>, live: List<ShelfItem>, pins: Set<String>, refresh: Boolean): List<ShelfItem> {
        val pinned = previous.filter { it.dialId in pins } + live.filter { it.dialId in pins }
        val candidates = if (refresh || previous.isEmpty()) live else previous + live
        return (pinned + candidates).distinctBy { it.dialId }.take(MAX_ITEMS)
    }

    fun entriesFromPool(
        items: List<ShelfItem>,
        pins: Set<String>,
        hidden: Set<String>,
        newReleases: Set<String>,
        limit: Int = MAX_ITEMS,
    ): List<DialEntry> {
        val available = items.filterNot { it.dialId in hidden }.distinctBy { it.dialId }
        val ordered = available.filter { it.dialId in pins } + available.filterNot { it.dialId in pins }
        return ordered.take(limit.coerceIn(0, MAX_ITEMS)).map {
            DialEntry(it, pinned = it.dialId in pins, isNewRelease = it.dialId in newReleases)
        }
    }

    fun newReleaseIds(shelves: List<HomeShelf>): Set<String> =
        shelves.filter { it.title.contains("release", ignoreCase = true) || it.title.contains("new music", ignoreCase = true) }
            .flatMap { it.items }
            .mapTo(HashSet()) { it.dialId }

    fun entries(
        shelves: List<HomeShelf>,
        recents: List<ShelfItem> = emptyList(),
        pins: Set<String> = emptySet(),
        hidden: Set<String> = emptySet(),
        limit: Int = 9,
    ): List<DialEntry> {
        val pool = pool(shelves, recents, hidden)
        val newReleases = newReleaseIds(shelves)
        return entriesFromPool(pool, pins, hidden, newReleases, maxOf(limit, pool.count { it.dialId in pins }))
    }
}

object ArtistDial {
    const val MAX_ITEMS = 36

    fun tiles(shelves: List<HomeShelf>, hidden: Set<String> = emptySet()): List<ShelfItem> =
        shelves.flatMap { it.items }
            .filter { it.dialKind == DialKind.ARTIST }
            .map { item ->
                item.browseId?.takeIf { it.startsWith("MPLA") }
                    ?.let { item.copy(browseId = it.removePrefix("MPLA")) } ?: item
            }
            .filterNot { it.dialId in hidden }
            .groupBy { it.dialId }
            .values.take(MAX_ITEMS).map { matches ->
                val first = matches.first()
                first.copy(thumbnailUrl = matches.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl)
            }
}
