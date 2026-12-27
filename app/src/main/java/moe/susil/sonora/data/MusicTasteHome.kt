package moe.susil.sonora.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import moe.susil.sonora.data.model.*

internal data class TasteHome(val taste: MusicTaste, val songs: List<Song>)

internal fun wovenTasteSongs(groups: List<List<Song>>, limit: Int = 48): List<Song> {
    if (limit <= 0) return emptyList()
    val known = HashSet<String>()
    val out = ArrayList<Song>(limit)
    for (index in 0 until (groups.maxOfOrNull { it.size } ?: 0)) {
        for (group in groups) {
            val song = group.getOrNull(index) ?: continue
            if (song.isVideo || song.videoId.isBlank() || !known.add(song.videoId)) continue
            out.add(song)
            if (out.size == limit) return out
        }
    }
    return out
}

/** Metadata only; a bounded first look at selected artists and languages.
 * The existing Top Picks engine also receives the remaining selected artists. */
internal suspend fun seedTaste(taste: MusicTaste, onProgress: (TasteHome) -> Unit): TasteHome {
    val permits = Semaphore(2)
    val requests = taste.artists.take(4).map { artist ->
        suspend {
            YtMusicRepository.artistLanding(artist.id).getOrNull()?.songs.orEmpty().take(8)
        }
    } + taste.languages.filter { it != MusicLanguage.OTHER }
        .sortedBy { it.ordinal }.take(2).map { language ->
            suspend {
                YtMusicRepository.searchPage("${language.label} popular songs", SearchFilter.SONGS)
                    .getOrNull()?.rows.orEmpty().mapNotNull { row ->
                        when (row) {
                            is SearchResult.Track -> row.song
                            is SearchResult.TopTrack -> row.song
                            else -> null
                        }
                    }.take(8)
            }
        }
    val groups = MutableList(requests.size) { emptyList<Song>() }
    withTimeoutOrNull(8_000L) {
        coroutineScope {
            // Alternate artist and language requests so neither has to wait
            // for the entire other group. All results are published on caller context.
            val artistCount = minOf(taste.artists.size, 4)
            val order = buildList {
                for (i in 0 until maxOf(artistCount, requests.size - artistCount)) {
                    if (i < artistCount) add(i)
                    if (artistCount + i < requests.size) add(artistCount + i)
                }
            }
            order.map { index ->
                async {
                    groups[index] = permits.withPermit {
                        withTimeoutOrNull(4_000L) { requests[index]() }.orEmpty()
                    }
                    if (groups[index].isNotEmpty()) onProgress(TasteHome(taste, wovenTasteSongs(groups)))
                }
            }.awaitAll()
        }
    }
    return TasteHome(taste, wovenTasteSongs(groups))
}

internal fun mergeTasteHome(
    base: UiState<List<HomeShelf>>,
    seed: TasteHome?,
    taste: MusicTaste,
    signedIn: Boolean,
    title: String,
    isSpeedDial: (String) -> Boolean,
): UiState<List<HomeShelf>> {
    if (!taste.canSeed) return base
    val matching = seed?.takeIf { it.taste == taste }
    val songs = matching?.songs.orEmpty()
    val shelves = (base as? UiState.Success)?.data.orEmpty()
    if (songs.isEmpty()) {
        // Don't flash unrelated guest Speed Dial while the chosen music loads.
        // On failure, fall back to the regular discovery feed.
        if (signedIn || matching != null || base !is UiState.Success) return base
        val discovery = shelves.filterNot { isSpeedDial(it.title) }
        return if (discovery.isEmpty()) UiState.Loading else UiState.Success(discovery)
    }
    val remaining = if (signedIn) shelves else shelves.filterNot { isSpeedDial(it.title) }
    val preferred = preferredShelf(songs, if (signedIn) title else "Speed dial")
    return UiState.Success(listOf(preferred) + remaining)
}

internal fun preferredShelf(songs: List<Song>, title: String) = HomeShelf(
    title = title,
    items = songs.map { song -> ShelfItem(song.title, song.artist, song.thumbnailUrl, song.videoId, null) },
    layout = ShelfLayout.CARDS,
)
