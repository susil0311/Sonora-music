package moe.susil.sonora.ui.screens

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import moe.susil.sonora.data.MusicTastePreferences
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.settings.AppSettings
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * What Preview has learnt about the listener, and how it ranks & paces the reel
 * (ported directly from Laya).
 */
internal object PreviewTaste {
    private const val SEEN_KEEP = 600
    private const val PICKS_KEEP = 30
    private const val ARTISTS_KEEP = 200
    private const val MAX = 5.0
    const val BLOCKED = -4.0
    private const val FADE = 0.95
    private const val HOT_KEEP = 5
    private const val RUN = 6
    private const val LONG_RUN = 10
    private const val RECENT_LANES = 4

    internal data class SourceStats(val shown: Int = 0, val held: Int = 0) {
        val rate get() = (held + 1.0) / (shown + 3.0)
    }

    internal data class Memory(
        val seen: List<String> = emptyList(),
        val picks: List<String> = emptyList(),
        val artists: Map<String, Double> = emptyMap(),
        val sources: Map<PreviewSource, SourceStats> = emptyMap(),
    )

    private val memory = MutableStateFlow<Memory?>(null)
    private var unsaved = 0

    private val mood = MutableStateFlow(emptyMap<String, Double>())
    private val _hot = MutableStateFlow(emptyList<String>())
    val hot: List<String> get() = _hot.value

    private val sourceOf = MutableStateFlow(emptyMap<String, PreviewSource>())
    private val laneOf = MutableStateFlow(emptyMap<String, String>())

    fun memory(): Memory = memory.value ?: decode(AppSettings.previewMemory()).let { loaded ->
        val faded = loaded.copy(artists = loaded.artists.mapValues { it.value * FADE })
        memory.compareAndSet(null, faded)
        memory.value!!
    }

    @Volatile
    var playlistArtists: Map<String, Double> = emptyMap()

    fun affinity(song: Song): Double = artistKey(song).let {
        val learned = (playlistArtists[it] ?: 0.0) + (memory().artists[it] ?: 0.0) + 2 * (mood.value[it] ?: 0.0)
        if (learned <= BLOCKED || !AppSettings.onboardingComplete.value) learned
        else learned + MusicTastePreferences.affinityFor(song)
    }

    fun sourceRate(source: PreviewSource): Double = (memory().sources[source] ?: SourceStats()).rate

    fun cameFrom(videoId: String, source: PreviewSource, lane: String) {
        sourceOf.update { it + (videoId to source) }
        laneOf.update { it + (videoId to lane) }
    }

    fun lane(videoId: String): String? = laneOf.value[videoId]

    internal data class Run(
        val lane: String? = null,
        val shown: Int = 0,
        val held: Int = 0,
        val skipped: Int = 0,
        val dealt: Int = 0,
    ) {
        val skipping: Boolean get() = skipped >= 2 && skipped * 2 > shown
        val spent: Boolean
            get() = lane == null || maxOf(shown, dealt) >= (if (held >= 2 && held * 2 >= shown) LONG_RUN else RUN) || skipping
    }

    private val _run = MutableStateFlow(Run())
    val run: Run get() = _run.value

    fun enter(lane: String) = _run.update {
        if (it.lane == lane) it else Run(lane).also {
            lanes = (lanes + lane).takeLast(RECENT_LANES)
            moves++
        }
    }

    @Volatile
    private var moves = 0

    @Volatile
    var lanes: List<String> = emptyList()
        private set

    val exploreNext: Boolean get() = moves % 2 == 1

    private fun inRun(videoId: String, change: (Run) -> Run) =
        _run.update { if (it.lane != null && laneOf.value[videoId] == it.lane) change(it) else it }

    fun seen(videoId: String) {
        inRun(videoId) { it.copy(shown = it.shown + 1) }
        memory()
        memory.update { m -> m!!.copy(seen = (m.seen - videoId + videoId).takeLast(SEEN_KEEP)) }
        count(videoId, held = false)
        if (++unsaved >= 10) save()
    }

    fun watched(song: Song, heardMs: Long, ended: Boolean) = when {
        ended || heardMs >= 20_000 -> {
            inRun(song.videoId) { it.copy(held = it.held + 1) }
            if (song.videoId in surprises) lastSurprise = true
            reacted(song, 1.0)
        }
        heardMs < 4_000 -> {
            inRun(song.videoId) { it.copy(skipped = it.skipped + 1) }
            if (song.videoId in surprises) lastSurprise = false
            reacted(song, -1.0)
        }
        else -> Unit
    }

    @Volatile
    var untilSurprise = Random.nextInt(4, 7)
        private set
    private var surpriseTurn = 0
    private val surprises = HashSet<String>()

    @Volatile
    private var lastSurprise: Boolean? = null

    private val FAMILIES: List<(Candidate) -> Boolean> = listOf(
        { it.source == PreviewSource.GENRE },
        { it.source == PreviewSource.MIX },
        { it.source == PreviewSource.NEW },
    )

    fun surpriseFamily(): (Candidate) -> Boolean = FAMILIES[surpriseTurn % FAMILIES.size]

    fun dealt(batch: List<Candidate>, lane: String?, surprise: Candidate?, wanted: Boolean) {
        val inLane = batch.count { it.lane == lane }
        _run.update { if (it.lane == lane) it.copy(dealt = it.dealt + inLane) else it }
        untilSurprise = when {
            surprise != null -> {
                surpriseTurn++
                val gap = when (lastSurprise) {
                    true -> Random.nextInt(4, 7)
                    false -> Random.nextInt(7, 10)
                    null -> Random.nextInt(5, 9)
                }
                gap - 1 - (batch.size - 1 - batch.indexOf(surprise))
            }
            wanted -> 0
            else -> untilSurprise - batch.size
        }.coerceAtLeast(0)
    }

    fun surprised(videoId: String) {
        surprises += videoId
    }

    fun surpriseMissed() {
        untilSurprise = 0
    }

    fun reacted(song: Song, weight: Double) {
        memory()
        val key = artistKey(song)
        fun Map<String, Double>.plus(w: Double) = this + (key to ((this[key] ?: 0.0) + w).coerceIn(-MAX, MAX))
        mood.update { it.plus(weight) }
        if (weight >= 1) {
            _hot.update { (listOf(song.videoId) + (it - song.videoId)).take(HOT_KEEP) }
            count(song.videoId, held = true)
        }
        memory.update { m ->
            val artists = m!!.artists.plus(weight).let { all ->
                if (all.size <= ARTISTS_KEEP) all
                else all.entries.sortedByDescending { abs(it.value) }.take(ARTISTS_KEEP).associate { it.toPair() }
            }
            val picks = if (weight >= 3) (listOf(song.videoId) + (m.picks - song.videoId)).take(PICKS_KEEP) else m.picks
            m.copy(artists = artists, picks = picks)
        }
        save()
    }

    private val counted = HashSet<String>()
    private fun count(videoId: String, held: Boolean) {
        val source = sourceOf.value[videoId] ?: return
        if (!counted.add(videoId + held)) return
        memory.update { m ->
            val s = m!!.sources[source] ?: SourceStats()
            m.copy(
                sources = m.sources + (source to if (held) SourceStats(s.shown, s.held + 1) else SourceStats(s.shown + 1, s.held)),
            )
        }
    }

    fun forget() {
        memory.value = null
        mood.value = emptyMap()
        _hot.value = emptyList()
        sourceOf.value = emptyMap()
        laneOf.value = emptyMap()
        _run.value = Run()
        lanes = emptyList()
        moves = 0
        untilSurprise = Random.nextInt(4, 7)
        surpriseTurn = 0
        surprises.clear()
        lastSurprise = null
        counted.clear()
        playlistArtists = emptyMap()
        unsaved = 0
    }

    fun save() {
        unsaved = 0
        memory.value?.let { AppSettings.setPreviewMemory(encode(it)) }
    }

    internal class Candidate(
        val song: Song,
        val source: PreviewSource = PreviewSource.RADIO,
        val lane: String = source.name,
        val rank: Double = 0.0,
    ) {
        var hits = 0
    }

    fun ranked(
        pool: Collection<Candidate>,
        affinity: (Song) -> Double = ::affinity,
        sourceRate: (PreviewSource) -> Double = ::sourceRate,
        random: Random = Random.Default,
    ): List<Candidate> = pool
        .map { it to (it.hits - 1) + 0.5 * affinity(it.song) + 3 * (sourceRate(it.source) - 1.0 / 3) + it.rank + 1.5 * random.nextDouble() }
        .sortedByDescending { it.second }
        .map { it.first }

    fun pace(
        pool: Collection<Candidate>,
        run: Run,
        recentArtists: Set<String>,
        take: Int,
        ranked: List<Candidate> = ranked(pool),
        explore: Boolean = false,
        recentLanes: List<String> = emptyList(),
        surpriseAt: Int? = null,
        family: (Candidate) -> Boolean = { true },
    ): Pair<String?, List<Candidate>> {
        val lane = if (!run.spent) run.lane else {
            val others = ranked.filter { it.lane != run.lane }
            val fresh = others.filter { it.lane !in recentLanes }.ifEmpty { others }
            ((if (explore || run.skipping) fresh.firstOrNull { it.source.explores } else null) ?: fresh.firstOrNull())
                ?.lane ?: run.lane
        }
        val chosen = HashSet<Candidate>()
        val artists = HashSet(recentArtists)
        fun pick(n: Int, where: (Candidate) -> Boolean) = ranked.asSequence()
            .filter { it !in chosen && where(it) && artistKey(it.song) !in artists }
            .take(maxOf(0, n))
            .onEach { chosen += it; artists += artistKey(it.song) }
            .toList()
        val surprising = surpriseAt != null
        val main = pick(take - 1 - (if (surprising) 1 else 0)) { it.lane == lane }
        val detour = pick(1) { it.lane != lane && it.source == PreviewSource.RADIO }
        val surprise = if (!surprising) emptyList() else {
            val byRank = ranked.sortedByDescending { it.rank }
            fun best(where: (Candidate) -> Boolean) = byRank.asSequence()
                .filter { it !in chosen && it.lane != lane && it.source != PreviewSource.RADIO && where(it) && artistKey(it.song) !in artists }
                .take(1).onEach { chosen += it; artists += artistKey(it.song) }.toList()
            best(family).ifEmpty { best { true } }
        }
        val rest = pick(take - main.size - detour.size - surprise.size) { true }
        val dealt = main.take(2) + detour + main.drop(2) + rest
        val at = (surpriseAt ?: 0).coerceIn(0, dealt.size)
        return lane to (dealt.take(at) + surprise + dealt.drop(at))
    }

    fun artistKey(song: Song): String =
        song.artist.lowercase().split(',', '&', '•').first().substringBefore(" feat").substringBefore(" ft.").trim()

    fun songKey(song: Song): String =
        artistKey(song) + "|" + song.title.lowercase().replace(BRACKETS, "").substringBefore(" - ").trim()

    private val BRACKETS = Regex("[(\\[][^)\\]]*[)\\]]")

    internal fun encode(m: Memory): String = buildString {
        appendLine(m.seen.joinToString(","))
        appendLine(m.picks.joinToString(","))
        m.sources.forEach { (source, s) -> append('#').append(source.name).append('\t').append(s.shown).append('\t').appendLine(s.held) }
        m.artists.forEach { (artist, score) ->
            append(artist.replace('\t', ' ').replace('\n', ' ').removePrefix("#")).append('\t').appendLine((score * 100).roundToInt())
        }
    }

    internal fun decode(text: String?): Memory {
        if (text.isNullOrBlank()) return Memory()
        val lines = text.lines()
        fun ids(i: Int) = lines.getOrNull(i)?.split(',')?.filter { it.isNotBlank() }.orEmpty()
        val (sourceLines, artistLines) = lines.drop(2).partition { it.startsWith("#") }
        val sources = sourceLines.mapNotNull { line ->
            val parts = line.removePrefix("#").split('\t')
            val source = PreviewSource.entries.firstOrNull { it.name == parts[0] } ?: return@mapNotNull null
            source to SourceStats(parts.getOrNull(1)?.toIntOrNull() ?: 0, parts.getOrNull(2)?.toIntOrNull() ?: 0)
        }.toMap()
        val artists = artistLines.mapNotNull { line ->
            val tab = line.lastIndexOf('\t').takeIf { it > 0 } ?: return@mapNotNull null
            line.substring(tab + 1).toIntOrNull()?.let { line.substring(0, tab) to it / 100.0 }
        }.toMap()
        return Memory(ids(0), ids(1), artists, sources)
    }
}
