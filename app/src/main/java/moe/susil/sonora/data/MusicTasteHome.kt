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

internal sealed interface TasteSeedTarget {
    data class Language(val language: MusicLanguage) : TasteSeedTarget
    data class Artist(val artist: FavouriteArtist) : TasteSeedTarget
}

/** Alternate explicit language and artist preferences. Rotate the start on
 * subsequent days so a long selection isn't permanently truncated to the
 * same initial four artists and two languages. The startup budget stays fixed. */
internal fun tasteSeedPlan(taste: MusicTaste, rotation: Int, limit: Int = 8): List<TasteSeedTarget> {
    if (limit <= 0) return emptyList()
    fun <T> rotate(list: List<T>): List<T> {
        if (list.isEmpty()) return list
        val start = Math.floorMod(rotation, list.size)
        return list.drop(start) + list.take(start)
    }
    val languages = rotate(taste.languages.filter { it != MusicLanguage.OTHER }.sortedBy { it.ordinal })
    val artists = rotate(taste.artists)
    return buildList {
        for (i in 0 until maxOf(languages.size, artists.size)) {
            if (i < languages.size && size < limit) add(TasteSeedTarget.Language(languages[i]))
            if (i < artists.size && size < limit) add(TasteSeedTarget.Artist(artists[i]))
            if (size >= limit) break
        }
    }
}

/** Metadata only; at most eight requests, two in flight, with progressive
 * publication and the original eight-second ceiling. */
internal suspend fun seedTaste(taste: MusicTaste, onProgress: (TasteHome) -> Unit): TasteHome {
    val permits = Semaphore(2)
    val plan = tasteSeedPlan(taste, (System.currentTimeMillis() / 86_400_000L).toInt())
    val groups = MutableList(plan.size) { emptyList<Song>() }
    withTimeoutOrNull(8_000L) {
        coroutineScope {
            plan.mapIndexed { index, target ->
                async {
                    groups[index] = permits.withPermit {
                        withTimeoutOrNull(4_000L) {
                            when (target) {
                                is TasteSeedTarget.Artist ->
                                    YtMusicRepository.artistLanding(target.artist.id).getOrNull()?.songs.orEmpty().take(8)
                                is TasteSeedTarget.Language ->
                                    YtMusicRepository.searchPage("${target.language.label} popular songs", SearchFilter.SONGS)
                                        .getOrNull()?.rows.orEmpty().mapNotNull { row ->
                                            when (row) {
                                                is SearchResult.Track -> row.song
                                                is SearchResult.TopTrack -> row.song
                                                else -> null
                                            }
                                        }.take(8)
                            }
                        }.orEmpty()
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
