/*
 * Home dials (Speed Dial & Artists), ported from Laya / Melo (GPL-3.0)
 * and adapted for Sonora's Home shelves.
 */
package moe.susil.sonora.data.home

import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.ShelfItem
import moe.susil.sonora.data.model.Song

enum class DialKind { TRACK, ALBUM, PLAYLIST, ARTIST }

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

fun Song.toDialShelfItem(): ShelfItem = ShelfItem(title, artist, thumbnailUrl, videoId, null)

data class DialEntry(
    val item: ShelfItem,
    val pinned: Boolean = false,
    val isNewRelease: Boolean = false,
)

object SpeedDial {
    const val COLUMNS = 3
    const val MAX_ITEMS = 27

    fun shelfRank(title: String): Int = when (title.trim().lowercase()) {
        "speed dial" -> 0
        "listen again", "nghe lại", "もう一度聴く", "nochmal hören", "à réécouter", "escuchar de nuevo", "ouvir novamente" -> 1
        "forgotten favorites", "forgotten favourites" -> 2
        "quick picks", "schnellauswahl", "sélection rapide", "selección rápida", "escolhas rápidas" -> 3
        else -> OTHER
    }
    private const val OTHER = 4

    fun pool(
        shelves: List<HomeShelf>,
        recents: List<ShelfItem> = emptyList(),
        hidden: Set<String> = emptySet(),
        withArtists: Boolean = true,
    ): List<ShelfItem> {
        fun ranked(rank: Int) = shelves.filter { shelfRank(it.title) == rank }.flatMap { it.items }
        val items = ranked(0) + ranked(1) + recents + ranked(2) + ranked(3) +
            shelves.filter { shelfRank(it.title) == OTHER }.flatMap { it.items }
        return items.asSequence()
            .filter { it.dialKind != null }
            .filterNot { withArtists && it.dialKind == DialKind.ARTIST }
            .filterNot { it.dialId in hidden }
            .distinctBy { it.dialId }
            .take(MAX_ITEMS)
            .toList()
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
        val pinnedItems = pool.filter { it.dialId in pins }.map { DialEntry(it, pinned = true, isNewRelease = it.dialId in newReleases) }
        val rest = pool.filterNot { it.dialId in pins }.map { DialEntry(it, pinned = false, isNewRelease = it.dialId in newReleases) }
        return (pinnedItems + rest).take(maxOf(limit, pinnedItems.size))
    }
}

object ArtistDial {
    const val MAX_ITEMS = 12

    fun tiles(shelves: List<HomeShelf>, hidden: Set<String> = emptySet()): List<ShelfItem> =
        shelves.flatMap { it.items }
            .filter { it.dialKind == DialKind.ARTIST }
            .map { item ->
                item.browseId?.takeIf { it.startsWith("MPLA") }
                    ?.let { item.copy(browseId = it.removePrefix("MPLA")) } ?: item
            }
            .filterNot { it.dialId in hidden }
            .distinctBy { it.dialId }
            .take(MAX_ITEMS)
}
