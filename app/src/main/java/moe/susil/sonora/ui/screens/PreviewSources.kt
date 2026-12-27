package moe.susil.sonora.ui.screens

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import moe.susil.sonora.data.YtMusicRepository
import moe.susil.sonora.data.innertube.InnertubeParser
import moe.susil.sonora.data.model.MoodGenre
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.preview.PreviewReset
import kotlin.math.ln

/** Where a preview song came from; [PreviewTaste] learns which ones hold the listener. */
internal enum class PreviewSource {
    RADIO, NEW, FOR_YOU, GENRE, CHART, MIX;

    val explores get() = this == GENRE || this == CHART || this == MIX
}

/**
 * Preview discovery sources ported from Laya:
 * - Listener playlist profile (seeds, artist spread, known track exclusion)
 * - YouTube Music New Releases (`FEmusic_new_releases`)
 * - YouTube Music Explore genres & moods (with regional script affinity)
 * - YouTube Music Discover / New Release Mixes
 */
internal object PreviewSources {
    private const val MAX_PLAYLISTS = 40
    private const val SEEDS_PER_PLAYLIST = 8
    private const val ARTISTS_KEPT = 300
    private const val ARTIST_MAX = 2.0
    private const val PROFILE_MAX_AGE = 24 * 60 * 60 * 1000L
    private const val NEW_ALBUMS_OPENED = 6

    internal class Profile(
        val builtAt: Long,
        val artists: Map<String, Double>,
        val known: Set<Int>,
        val playlists: List<List<Song>>,
    ) {
        fun seeds(): List<Song> = interleave(*playlists.shuffled().map { it.shuffled() }.toTypedArray())
    }

    suspend fun profile(): Profile? {
        val cached = runCatching { readProfile() }.getOrNull()
        if (cached != null && System.currentTimeMillis() - cached.builtAt < PROFILE_MAX_AGE) return cached
        return runCatching { buildProfile() }.getOrNull()?.also { runCatching { writeProfile(it) } } ?: cached
    }

    private suspend fun buildProfile(): Profile = coroutineScope {
        val gate = Semaphore(3)
        val ids = (
            YtMusicRepository.libraryPlaylists().getOrNull().orEmpty().mapNotNull { it.browseId } +
                YtMusicRepository.userPlaylists().getOrNull().orEmpty().map { "VL" + it.playlistId }
            ).distinct().take(MAX_PLAYLISTS)
        val lists = ids.map { id ->
            async { gate.withPermit { YtMusicRepository.browseSongs(id).getOrNull()?.songs.orEmpty() } }
        }.awaitAll().filter { it.isNotEmpty() }
        check(lists.isNotEmpty()) { "no playlists" }
        val spread = HashMap<String, Double>()
        for (list in lists) {
            list.groupingBy { PreviewTaste.artistKey(it) }.eachCount().forEach { (artist, times) ->
                if (artist.isNotEmpty()) spread[artist] = (spread[artist] ?: 0.0) + 1 + 0.2 * (times - 1)
            }
        }
        Profile(
            builtAt = System.currentTimeMillis(),
            artists = spread.entries.sortedByDescending { it.value }.take(ARTISTS_KEPT)
                .associate { it.key to minOf(ARTIST_MAX, ln(1 + it.value)) },
            known = lists.flatten().mapTo(HashSet()) { PreviewTaste.songKey(it).hashCode() },
            playlists = lists.map { it.shuffled().take(SEEDS_PER_PLAYLIST) },
        )
    }

    private fun writeProfile(profile: Profile) {
        val file = PreviewReset.profileFile ?: return
        fun clean(text: String?) = text.orEmpty().replace('\t', ' ').replace('\n', ' ')
        file.parentFile?.mkdirs()
        file.writeText(
            buildString {
                appendLine(profile.builtAt)
                profile.artists.forEach { (artist, w) -> appendLine("A\t${clean(artist)}\t${(w * 100).toInt()}") }
                appendLine("K\t${profile.known.joinToString(",")}")
                profile.playlists.forEach { list ->
                    appendLine("P")
                    list.forEach { appendLine("S\t${clean(it.videoId)}\t${clean(it.title)}\t${clean(it.artist)}\t${clean(it.thumbnailUrl)}") }
                }
            },
        )
    }

    private fun readProfile(): Profile? {
        val file = PreviewReset.profileFile?.takeIf { it.exists() } ?: return null
        val lines = file.readLines()
        if (lines.isEmpty()) return null
        val artists = HashMap<String, Double>()
        var known = emptySet<Int>()
        val playlists = ArrayList<MutableList<Song>>()
        for (line in lines.drop(1)) {
            val f = line.split('\t')
            when (f[0]) {
                "A" -> f.getOrNull(2)?.toIntOrNull()?.let { artists[f[1]] = it / 100.0 }
                "K" -> known = f.getOrNull(1).orEmpty().split(',').mapNotNullTo(HashSet()) { it.toIntOrNull() }
                "P" -> playlists.add(ArrayList())
                "S" -> if (f.size >= 4) playlists.lastOrNull()?.add(Song(f[1], f[2], f[3], f.getOrNull(4)?.ifEmpty { null }))
            }
        }
        return Profile(lines.first().toLongOrNull() ?: return null, artists, known, playlists)
    }

    suspend fun newReleases(): List<Song> = coroutineScope {
        val items = YtMusicRepository.homeSupplement("FEmusic_new_releases").getOrNull().orEmpty().flatMap { it.items }
        val videos = items.mapNotNull { item ->
            item.videoId?.let { Song(it, item.title, InnertubeParser.artistFromSubtitle(item.subtitle), item.thumbnailUrl) }
        }
        val releases = items.filter { it.videoId == null && it.browseId?.startsWith("MPRE") == true }
            .shuffled().take(NEW_ALBUMS_OPENED)
            .map { item -> async { YtMusicRepository.browseSongs(item.browseId!!).getOrNull()?.songs?.firstOrNull() } }
            .awaitAll().filterNotNull()
        videos + releases
    }

    /** YouTube Music's Discover Mix and New Release Mix, each a lane of its own. */
    suspend fun youtubeMixes(): List<Pair<String, List<Song>>> = coroutineScope {
        YtMusicRepository.mixedForYouKeyed().getOrNull().orEmpty()
            .filter { mix -> YOUTUBE_MIXES.any { mix.englishTitle.contains(it, ignoreCase = true) } && mix.item.browseId != null }
            .map { mix ->
                async {
                    "mix:${mix.englishTitle}" to YtMusicRepository.browseSongs(mix.item.browseId!!).getOrNull()?.songs.orEmpty()
                }
            }
            .awaitAll()
            .filter { it.second.isNotEmpty() }
    }

    private val YOUTUBE_MIXES = listOf("discover mix", "new release mix")

    private var categories: ArrayDeque<MoodGenre>? = null

    @Volatile
    var languages: Set<String> = emptySet()
    private var genreTurn = 0

    suspend fun genre(): Pair<String, List<Song>>? {
        val chosen = if (moe.susil.sonora.data.settings.AppSettings.onboardingComplete.value) {
            moe.susil.sonora.data.MusicTastePreferences.state.value.languages
                .filter { it != moe.susil.sonora.data.MusicLanguage.OTHER }.map { it.label }
        } else emptyList()
        val preferredLanguages = languages + chosen
        val queue = categories ?: YtMusicRepository.moodAndGenres().getOrNull().orEmpty()
            .flatMap { it.items }.distinctBy { it.title }.shuffled()
            .takeIf { it.isNotEmpty() }?.let(::ArrayDeque)?.also { categories = it } ?: return null
        repeat(3) {
            val own = if (genreTurn++ % 2 == 0) queue.indexOfFirst { c -> preferredLanguages.any { c.title.contains(it, ignoreCase = true) } } else -1
            val category = queue.removeAt(own.coerceAtLeast(0)).also(queue::addLast)
            val playlist = YtMusicRepository.moodGenreShelves(category.browseId, category.params).getOrNull().orEmpty()
                .flatMap { it.items }.filter { it.browseId != null && it.videoId == null }.randomOrNull() ?: return@repeat
            val songs = YtMusicRepository.browseSongs(playlist.browseId!!).getOrNull()?.songs.orEmpty()
            if (songs.isNotEmpty()) return category.title to songs
        }
        return null
    }

    fun languagesOf(songs: List<Song>): Set<String> = songs.asSequence()
        .flatMap { (it.title + it.artist).asSequence() }
        .mapNotNull { c -> SCRIPTS.firstOrNull { c.code in it.first }?.second }
        .flatten().toSet()

    private val SCRIPTS = listOf(
        0x0980..0x09FF to listOf("bengali", "bangla"),
        0x0A00..0x0A7F to listOf("punjabi"),
        0x0A80..0x0AFF to listOf("gujarati"),
        0x0B00..0x0B7F to listOf("odia"),
        0x0B80..0x0BFF to listOf("tamil"),
        0x0C00..0x0C7F to listOf("telugu"),
        0x0C80..0x0CFF to listOf("kannada"),
        0x0D00..0x0D7F to listOf("malayalam"),
    )

    fun <T> interleave(vararg lists: List<T>): List<T> {
        val out = ArrayList<T>(lists.sumOf { it.size })
        var i = 0
        while (lists.any { i < it.size }) {
            lists.forEach { if (i < it.size) out += it[i] }
            i++
        }
        return out
    }
}
