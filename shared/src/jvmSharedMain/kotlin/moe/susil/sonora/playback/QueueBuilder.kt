package moe.susil.sonora.playback

import moe.susil.sonora.data.model.Song
import java.util.Locale
import java.text.Normalizer

/**
 * Builds the station that plays on after a one-off song.
 *
 * Shared: Android and the desktop assemble the same station from the same
 * watch queue, so the de-duplication and the per-artist caps are one
 * implementation rather than two that drift.
 *
 * Two problems this exists to solve:
 *
 *  - YouTube's watch queues routinely carry the same recording twice — the
 *    official audio and the music video are separate videoIds with near
 *    identical titles — so de-duping on id alone lets a track play, then play
 *    again as its video. Songs are matched on a normalised title plus lead
 *    artist instead.
 *
 *  - A radio mix leans hard on the seed's own artist. Capping how many tracks
 *    any one artist contributes keeps a station from turning into a single
 *    artist's discography.
 */
object QueueBuilder {

    /** No more than this many tracks by one artist in a single batch. */
    const val PER_ARTIST_LIMIT = 2

    /** The artist the station was seeded on gets more room, but not the run of it. */
    const val SEED_ARTIST_LIMIT = 4

    /** Fewer videos than this in a mix and a video station plays on with its songs too. */
    const val MIN_VIDEO_STATION = 3

    /**
     * The subset of [candidates] worth appending after [existing]: nothing
     * already queued, nothing repeated, at most [limit] tracks.
     */
    fun extend(
        existing: List<Song>,
        candidates: List<Song>,
        limit: Int,
        preferVideos: Boolean = false,
        seed: Song? = existing.lastOrNull(),
    ): List<Song> {
        val taken = RecordingIndex(existing)
        val perArtist = mutableMapOf<String, Int>()
        val seedArtists = seed?.let(::creditedArtists).orEmpty()
        val out = mutableListOf<Song>()

        // A mix pairs all but every track with its own music-video upload —
        // the same recording under a different id, titled far enough apart
        // ("Dildaara (Stand By Me)" against "Lyrical Video: Dildara Song")
        // that no title match will catch it. The catalogue cut is the one a
        // music app wants; videos only stand in when there is nothing else.
        // [preferVideos] turns that round for a station playing on from a music
        // video: its videos, where the mix has enough of them to be one.
        val songsOnly = candidates.filterNot { it.isVideo }
        val videosOnly = candidates.filter { it.isVideo }
        val ordered = when {
            preferVideos && videosOnly.size >= MIN_VIDEO_STATION -> videosOnly
            preferVideos -> candidates
            else -> songsOnly.ifEmpty { candidates }
        }

        for (candidate in ordered) {
            if (out.size >= limit) break
            if (taken.contains(candidate)) continue

            val artists = creditedArtists(candidate)
            if (artists.any { artist ->
                    val cap = if (artist in seedArtists) SEED_ARTIST_LIMIT else PER_ARTIST_LIMIT
                    (perArtist[artist] ?: 0) >= cap
                }) continue
            artists.forEach { artist -> perArtist[artist] = (perArtist[artist] ?: 0) + 1 }

            taken.add(candidate)
            out += candidate
        }
        return spreadArtists(out, seed?.let(::creditedArtists).orEmpty())
    }

    /**
     * Keep relevance order where possible, moving a different artist forward
     * only when the next song would repeat a credit. Never drop a song here.
     */
    fun spreadArtists(songs: List<Song>, previousArtists: Set<String> = emptySet()): List<Song> {
        val remaining = songs.map { it to creditedArtists(it) }.toMutableList()
        var last = previousArtists
        return buildList {
            while (remaining.isNotEmpty()) {
                val next = remaining.indexOfFirst { (_, artists) -> artists.none { it in last } }
                val (song, artists) = remaining.removeAt(next.coerceAtLeast(0))
                add(song)
                last = artists
            }
        }
    }

    /** Same matching rules as isSameRecording, without re-normalizing every old row per candidate. */
    class RecordingIndex(songs: List<Song> = emptyList()) {
        private val ids = HashSet<String>()
        private val byTitle = HashMap<String, MutableList<Set<String>>>()

        init { songs.forEach(::add) }

        fun contains(song: Song): Boolean {
            if (song.videoId in ids) return true
            val title = normalisedTitle(song.title)
            if (title.isEmpty()) return false
            val artists = artistSet(song.artist)
            return byTitle[title]?.any { it.isEmpty() || artists.isEmpty() || it.any(artists::contains) } == true
        }

        fun add(song: Song) {
            ids.add(song.videoId)
            val title = normalisedTitle(song.title)
            if (title.isNotEmpty()) byTitle.getOrPut(title) { mutableListOf() }.add(artistSet(song.artist))
        }
    }

    private fun creditedArtists(song: Song): Set<String> =
        song.artists.flatMap { artistSet(it.name) }.toSet().ifEmpty { artistSet(song.artist) }

    /**
     * Whether two entries are the same recording. Ids differ between the audio
     * and video cuts of a track, which is exactly the case id equality misses.
     */
    fun isSameRecording(a: Song, b: Song): Boolean {
        if (a.videoId == b.videoId) return true
        val title = normalisedTitle(a.title)
        if (title.isEmpty() || title != normalisedTitle(b.title)) return false
        // One shared name is enough. The two cuts of a track get billed in
        // whatever order the upload used — "Pritam, Arijit Singh & Shilpa Rao"
        // against "Shilpa Rao, Arijit Singh, & Pritam" is one song, twice.
        val left = artistSet(a.artist)
        val right = artistSet(b.artist)
        return left.isEmpty() || right.isEmpty() || left.any { it in right }
    }

    /**
     * `Kesariya (From "Brahmastra") | Official Video` and `Kesariya` are one
     * recording as far as a queue is concerned. Remix and cover markers are
     * deliberately left in — those really are different tracks.
     */
    fun normalisedTitle(raw: String): String = Normalizer.normalize(raw, Normalizer.Form.NFC).lowercase(Locale.ROOT)
        .substringBefore(" | ")
        .replace(NOISE, " ")
        .replace(PUNCTUATION, " ")
        .replace(SPACES, " ")
        .trim()

    /** The cast behind a credit, split out so billing order stops mattering. */
    fun artistSet(raw: String): Set<String> = Normalizer.normalize(raw, Normalizer.Form.NFC).lowercase(Locale.ROOT)
        .replace(TOPIC, " ")
        .split(",", "&", "·", "•", ";", " feat", " ft.", " ft ", " x ", " with ")
        .map { it.replace(PUNCTUATION, " ").replace(SPACES, " ").trim() }
        .filter { it.isNotEmpty() }
        .toSet()

    private val NOISE = Regex(
        """\((?:official|lyric|lyrics|lyrical|audio|video|visuali[sz]er|full song|hd|4k)[^)]*\)""" +
            """|\(from[^)]*\)""" +
            """|\[(?:official|lyric|lyrics|lyrical|audio|video|visuali[sz]er|full song|hd|4k)[^]]*]""" +
            """|\b(?:official (?:video|audio|music video)|lyrical video|full video|4k video)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val TOPIC = Regex("""\s*-\s*topic\b""", RegexOption.IGNORE_CASE)
    private val PUNCTUATION = Regex("""[^\p{L}\p{M}\p{N}]+""")
    private val SPACES = Regex("""\s+""")
}
