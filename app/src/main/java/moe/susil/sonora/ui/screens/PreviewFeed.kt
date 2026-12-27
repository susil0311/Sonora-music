package moe.susil.sonora.ui.screens

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import moe.susil.sonora.data.YtMusicRepository
import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.preview.PreviewClips
import moe.susil.sonora.data.preview.PreviewReset
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.stats.ListeningStats
import moe.susil.sonora.data.stats.ReplayPeriod
import kotlin.math.pow
import kotlin.random.Random

/**
 * Preview's background reel warmer (ported from Laya).
 * Keeps [AHEAD] unseen previews ready ahead of the viewer, pre-fetches upcoming
 * Canvas MP4 and iTunes M4A clips to disk, filters out AI-generated songs, and
 * paces lanes + surprise picks using [PreviewTaste].
 */
internal object PreviewFeed {
    private const val AHEAD = 6
    private const val ON_DISK = 2
    private const val RECENT_ARTISTS = 4
    private const val GENRE_SONGS = 12

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var filesJob: Job? = null

    private val _found = MutableStateFlow(emptyList<PreviewItem>())
    val found: StateFlow<List<PreviewItem>> = _found.asStateFlow()

    private val shown = MutableStateFlow(emptySet<String>())
    val ahead = MutableStateFlow<Int?>(null)

    private val _exhausted = MutableStateFlow(false)
    val exhausted: StateFlow<Boolean> = _exhausted.asStateFlow()

    @Volatile
    private var homeSeeds = emptyList<Song>()

    private var signOutsSeen = PreviewReset.signOuts.value
    private val fetched = HashSet<String>()

    /** Song currently in view when user jumps to an artist page; reopened first on return. */
    var resume: PreviewItem? = null

    fun warm(shelves: List<HomeShelf>) {
        if (!AppSettings.showPreviewTab.value && !AppSettings.showPreviewHomeCard.value) return
        forgetIfReset()
        if (shelves.isNotEmpty()) {
            val all = previewSongs(shelves).shuffled()
            val taste = moe.susil.sonora.data.MusicTastePreferences.state.value
            // The merged Home presents the preference shelf first. Start there,
            // without replacing the existing history and discovery sources.
            homeSeeds = if (AppSettings.onboardingComplete.value && taste.canSeed) {
                (previewSongs(shelves.take(1)).shuffled() + all).distinctBy { it.videoId }
            } else all
        }
        if (job?.isActive != true) job = scope.launch { fill() }
        if (filesJob?.isActive != true) filesJob = scope.launch { fetchAhead() }
    }

    private fun forgetIfReset() {
        val now = PreviewReset.signOuts.value
        if (now == signOutsSeen) return
        signOutsSeen = now
        job?.cancel()
        filesJob?.cancel()
        _found.value = emptyList()
        shown.value = emptySet()
        fetched.clear()
        _exhausted.value = false
        PreviewTaste.forget()
    }

    private const val ON_DISK_METERED = 1

    /** Set by SonoraApplication using ConnectivityManager.isActiveNetworkMetered. */
    @Volatile
    var isMetered: () -> Boolean = { false }

    private suspend fun fetchAhead() {
        combine(found, shown, ahead) { _, _, open ->
            when {
                open != null -> 0
                isMetered() -> ON_DISK_METERED
                else -> ON_DISK
            }
        }.collect { count ->
            for (item in unseen().take(count)) {
                val id = item.song.videoId
                if (!fetched.add(id)) continue
                // Keep the audio warm first, without waiting for slow motion
                // providers. The picture may arrive after this reel is visible.
                val audioUrl = PreviewClips.prepareAudio(id, item.preview.clipUrl) ?: item.preview.clipUrl
                _found.update { all ->
                    all.map { if (it.song.videoId == id) PreviewItem(it.song, it.video, it.preview.copy(clipUrl = audioUrl)) else it }
                }
                if (!previewMotionAllowedNow()) continue
                val canvas = item.video?.takeIf { it.matchesPreview(item.song, AppSettings.disableSpotifyCanvas.value) }
                    ?: resolvePreviewCanvas(item.song) ?: continue
                if (!previewMotionAllowedNow() || !canvas.matchesPreview(item.song, AppSettings.disableSpotifyCanvas.value)) continue
                val prepared = PreviewClips.prepare(id, canvas) ?: canvas
                _found.update { all ->
                    all.map { if (it.song.videoId == id) PreviewItem(it.song, prepared, it.preview) else it }
                }
            }
        }
    }

    /** Resolve matching motion artwork for a nearby reel without a decoder. */
    suspend fun prewarmMotion(item: PreviewItem) {
        if (!previewMotionAllowedNow() || item.hasPreviewMotion()) return
        val canvas = resolvePreviewCanvas(item.song) ?: return
        if (!previewMotionAllowedNow() || !canvas.matchesPreview(item.song, AppSettings.disableSpotifyCanvas.value)) return
        _found.update { all ->
            all.map {
                if (it.song.videoId == item.song.videoId && !it.hasPreviewMotion()) PreviewItem(it.song, canvas, it.preview)
                else it
            }
        }
    }

    fun open(shelves: List<HomeShelf>) {
        forgetIfReset()
        ahead.value = unseen().size
        warm(shelves)
    }

    fun close() {
        ahead.value = null
        PreviewTaste.save()
    }

    fun stop() {
        job?.cancel()
        filesJob?.cancel()
        _found.value = emptyList()
        shown.value = emptySet()
        fetched.clear()
        _exhausted.value = false
        ahead.value = null
        resume = null
        PreviewTaste.save()
        PreviewTaste.forget()
        PreviewClips.clear()
    }

    fun shown(videoId: String) {
        shown.update { it + videoId }
        PreviewTaste.seen(videoId)
    }

    fun shownIds(): Set<String> = shown.value

    fun unseen(): List<PreviewItem> = found.value.filter { it.song.videoId !in shown.value }

    private suspend fun fill(): Unit = coroutineScope {
        val month = runCatching { ListeningStats.summary(ReplayPeriod.THIS_MONTH).songs }.getOrDefault(emptyList())
        val allTime = runCatching { ListeningStats.summary(ReplayPeriod.ALL_TIME).songs }.getOrDefault(emptyList())
        val heard = (month + allTime).mapTo(HashSet()) { it.song.videoId }
        val heardKeys = (month + allTime).mapTo(HashSet()) { PreviewTaste.songKey(it.song) }
        val taste = PreviewTaste.memory()
        val seenBefore = taste.seen.toHashSet()
        val own = month.filter { it.plays > 0 }.ifEmpty { allTime.filter { it.plays > 0 } }
            .take(PREVIEW_SEEDS * 2)
            .sortedByDescending { Random.nextDouble().pow(1.0 / it.plays) }
            .map { it.song }
        val picks = taste.picks.map(::idOnly)

        val playlistSeeds = MutableStateFlow(emptyList<Song>())
        val playlistKeys = MutableStateFlow(emptySet<Int>())
        val incoming = MutableStateFlow(emptyList<PreviewTaste.Candidate>())
        var opened = false

        launch {
            ahead.first { it != null }
            opened = true
            launch {
                val profile = PreviewSources.profile() ?: return@launch
                PreviewTaste.playlistArtists = profile.artists
                PreviewSources.languages = PreviewSources.languagesOf(profile.playlists.flatten() + own)
                playlistKeys.value = profile.known
                playlistSeeds.value = profile.seeds()
            }
            launch {
                incoming.update {
                    it + runCatching { PreviewSources.newReleases() }.getOrDefault(emptyList())
                        .map { s -> PreviewTaste.Candidate(s, PreviewSource.NEW, rank = 0.7) }
                }
            }
            launch {
                val mixes = runCatching { PreviewSources.youtubeMixes() }.getOrDefault(emptyList())
                incoming.update {
                    it + mixes.flatMap { (lane, songs) -> ranked(songs, PreviewSource.MIX, lane) }
                }
            }
        }

        val tried = HashSet<String>()
        val pool = HashMap<String, PreviewTaste.Candidate>()
        val taken = HashSet<String>()

        fun fresh(song: Song) = song.videoId !in heard && song.videoId !in seenBefore && !isVariant(song) &&
            PreviewTaste.songKey(song).let { it !in heardKeys && it !in taken && it.hashCode() !in playlistKeys.value } &&
            PreviewTaste.affinity(song) > PreviewTaste.BLOCKED

        while (isActive) {
            combine(found, shown, ahead) { all, seen, open -> open ?: all.count { it.song.videoId !in seen } }
                .first { it < AHEAD }

            incoming.getAndUpdate { emptyList() }.filter { fresh(it.song) }
                .forEach { pool.getOrPut(it.song.videoId) { it }.hits++ }

            val seed = (
                PreviewTaste.hot.map(::idOnly).asSequence() +
                    PreviewSources.interleave(picks, playlistSeeds.value, own) +
                    found.value.asReversed().asSequence().map { it.song } +
                    homeSeeds
                ).firstOrNull { it.videoId !in tried }

            if (seed == null && pool.isEmpty()) {
                _exhausted.value = unseen().isEmpty()
                delay(2_000)
                continue
            }

            if (seed != null) {
                tried += seed.videoId
                YtMusicRepository.radio(seed.videoId).getOrNull().orEmpty()
                    .filter(::fresh)
                    .distinctBy { it.videoId }
                    .forEach {
                        pool.getOrPut(it.videoId) {
                            PreviewTaste.Candidate(it, lane = PreviewTaste.lane(seed.videoId) ?: seed.videoId)
                        }.hits++
                    }
            }

            val run = PreviewTaste.run
            if (opened && pool.values.none { it.source == PreviewSource.GENRE && it.lane != run.lane && it.lane !in PreviewTaste.lanes }) {
                PreviewSources.genre()?.let { (title, songs) ->
                    ranked(songs.filter(::fresh).distinctBy { it.videoId }.take(GENRE_SONGS), PreviewSource.GENRE, "genre:$title")
                        .forEach { pool.getOrPut(it.song.videoId) { it }.hits++ }
                }
            }

            val recent = found.value.takeLast(RECENT_ARTISTS).mapTo(HashSet()) { PreviewTaste.artistKey(it.song) }
            val surpriseAt = PreviewTaste.untilSurprise.takeIf { it < PER_SEED }
            fun pace(artists: Set<String>) = PreviewTaste.pace(
                pool.values, run, artists, PER_SEED,
                explore = PreviewTaste.exploreNext,
                recentLanes = PreviewTaste.lanes,
                surpriseAt = surpriseAt,
                family = PreviewTaste.surpriseFamily(),
            )
            val (lane, paced) = pace(recent)
            val batch = paced.ifEmpty { pace(emptySet()).second }
            lane?.let(PreviewTaste::enter)
            val surprise = surpriseAt?.let { batch.getOrNull(it) }?.takeIf { it.source != PreviewSource.RADIO && it.lane != lane }
            PreviewTaste.dealt(batch, lane, surprise, wanted = surpriseAt != null)
            batch.forEach { pool.remove(it.song.videoId); taken += PreviewTaste.songKey(it.song) }

            val before = found.value.size
            // Never delay a cold, empty feed for video lookup. With an existing
            // buffer, spend a bounded interval preferring candidates with motion.
            val preferMotion = AppSettings.previewVideoFirst.value && previewMotionAllowedNow() &&
                (ahead.value ?: unseen().size) > 0
            val pending = batch.map { offered ->
                async {
                    val song = withoutAi(listOf(offered.song)).firstOrNull() ?: return@async null
                    val item = previewItem(song)
                    if (item == null && offered === surprise) PreviewTaste.surpriseMissed()
                    if (item == null) return@async null
                    val resolved = if (preferMotion && ahead.value != null && !item.hasPreviewMotion()) {
                        withTimeoutOrNull(3_500L) { resolvePreviewCanvas(song) }
                    } else null
                    offered to if (resolved != null) PreviewItem(song, resolved, item.preview) else item
                }
            }
            fun publish(candidate: Pair<PreviewTaste.Candidate, PreviewItem>) {
                val (offered, item) = candidate
                PreviewTaste.cameFrom(item.song.videoId, offered.source, offered.lane)
                if (offered === surprise) PreviewTaste.surprised(item.song.videoId)
                _found.update { all -> if (all.any { it.song.videoId == item.song.videoId }) all else all + item }
                _exhausted.value = false
            }
            if (preferMotion) {
                val ready = pending.mapNotNull { it.await() }
                previewVideoOrder(
                    ready, AppSettings.previewVideoFirst.value && previewMotionAllowedNow(),
                ) { it.second.hasPreviewMotion() }.forEach(::publish)
            } else {
                pending.forEach { it.await()?.let(::publish) }
            }
            if (found.value.size == before) delay(3_000)
        }
    }

    private fun idOnly(videoId: String) = Song(videoId, "", "", null)

    private fun ranked(songs: List<Song>, source: PreviewSource, lane: String) =
        songs.mapIndexed { i, song -> PreviewTaste.Candidate(song, source, lane, rank = 1.0 - i.toDouble() / songs.size.coerceAtLeast(1)) }
}

fun stopPreviewWork() = PreviewFeed.stop()
