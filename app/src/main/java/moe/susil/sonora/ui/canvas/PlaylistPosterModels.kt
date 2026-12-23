package moe.susil.sonora.ui.canvas

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import moe.susil.sonora.R
import moe.susil.sonora.data.LocalGroups
import moe.susil.sonora.data.OfflinePlaylists
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.durationMillis
import moe.susil.sonora.data.spotify.SPOTIFY_PAGE_PREFIX
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Extensible poster domain for Sonora Canvas.
 * New card types (albums, songs, lyrics, stats) can plug into the same
 * configuration/layout/render pipeline cleanly.
 */
enum class PosterType {
    PLAYLIST,
}

@Serializable
enum class PlaylistPosterStyle {
    CINEMATIC,
    MINIMAL,
    LIQUID_GLASS,
    RETRO_VINYL,
}

@Serializable
enum class PlaylistPosterRatio(
    val width: Int,
    val height: Int,
    val label: String,
    val maxAutoTracks: Int,
) {
    SQUARE(1080, 1080, "1:1", maxAutoTracks = 4),
    PORTRAIT(1080, 1350, "4:5", maxAutoTracks = 6),
    STORY(1080, 1920, "9:16", maxAutoTracks = 10),
    LANDSCAPE(1920, 1080, "16:9", maxAutoTracks = 7);

    val aspectRatio: Float
        get() = width.toFloat() / height.toFloat()

    /**
     * Lightweight preview scale so live editing renders a scaled canvas
     * (~720px on longest side) rather than allocating full 1080p/1920p bitmaps.
     */
    fun previewScale(maxSidePx: Int = 720): Float =
        (maxSidePx.toFloat() / maxOf(width, height)).coerceIn(0.35f, 1f)
}

@Serializable
enum class PlaylistColorMode {
    ARTWORK,
    SONORA_THEME,
    DARK,
    LIGHT,
    MONOCHROME,
    CUSTOM,
}

@Serializable
enum class PosterTrackCountMode(val fixedCount: Int?) {
    AUTO(null),
    COUNT_4(4),
    COUNT_6(6),
    COUNT_8(8),
    COUNT_10(10),
    CUSTOM(null),
}

@Serializable
enum class PosterExportFormat(
    val extension: String,
    val mimeType: String,
    val label: String,
) {
    PNG("png", "image/png", "PNG"),
    JPEG("jpg", "image/jpeg", "JPEG"),
}

@Serializable
data class PlaylistPosterContentVisibility(
    val showDescription: Boolean = true,
    val showOwner: Boolean = true,
    val showArtwork: Boolean = true,
    val showTrackCount: Boolean = true,
    val showTotalDuration: Boolean = true,
    val showTracklist: Boolean = true,
    val showTrackThumbnails: Boolean = true,
    val showArtistNames: Boolean = true,
    val showTrackNumbers: Boolean = true,
    val showTrackDurations: Boolean = true,
    val showRemainingCount: Boolean = true,
    val showTagline: Boolean = true,
    val showQrCode: Boolean = false,
)

@Serializable
data class PlaylistPosterConfig(
    val style: PlaylistPosterStyle = PlaylistPosterStyle.CINEMATIC,
    val ratio: PlaylistPosterRatio = PlaylistPosterRatio.PORTRAIT,
    val colorMode: PlaylistColorMode = PlaylistColorMode.ARTWORK,
    val customColorArgb: Int = DEFAULT_CUSTOM_COLOR_ARGB,
    val trackCountMode: PosterTrackCountMode = PosterTrackCountMode.AUTO,
    val visibility: PlaylistPosterContentVisibility = PlaylistPosterContentVisibility(),
    val exportFormat: PosterExportFormat = PosterExportFormat.PNG,
) {
    fun validated(): PlaylistPosterConfig = copy(
        customColorArgb = customColorArgb or (0xFF shl 24),
    )

    fun toJson(): String = CONFIG_JSON.encodeToString(serializer(), validated())

    companion object {
        const val DEFAULT_CUSTOM_COLOR_ARGB = 0xFFFA2D48.toInt()

        private val CONFIG_JSON = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            encodeDefaults = true
        }

        fun fromJson(raw: String?): PlaylistPosterConfig {
            if (raw.isNullOrBlank()) return PlaylistPosterConfig()
            return runCatching {
                CONFIG_JSON.decodeFromString(serializer(), raw).validated()
            }.getOrDefault(PlaylistPosterConfig())
        }
    }
}

/** Stable selection entry identifying a specific playlist row (safe for duplicate songs). */
data class TrackSelectionEntry(
    val key: String,
    val originalIndex: Int,
    val song: Song,
)

data class PlaylistPosterData(
    val browseId: String,
    val title: String,
    val author: String?,
    val subtitle: String? = null,
    val description: String?,
    val coverUrl: String?,
    val trackCount: Int,
    val countIsComplete: Boolean,
    val tracks: List<Song>,
) {
    val trackEntries: List<TrackSelectionEntry>
        get() = tracks.mapIndexed { index, song ->
            TrackSelectionEntry(
                key = "${index}_${song.videoId}",
                originalIndex = index,
                song = song,
            )
        }

    fun collectArtUrls(selectedTracks: List<Song>): List<String> =
        (listOfNotNull(coverUrl) + selectedTracks.mapNotNull { it.thumbnailUrl } +
            tracks.take(4).mapNotNull { it.thumbnailUrl })
            .filter { it.isNotBlank() }
            .distinct()

    /**
     * Returns total duration in milliseconds only when the full playlist is loaded
     * and every track carries an accurate positive duration.
     */
    fun accurateDurationMillis(): Long? {
        if (!countIsComplete || tracks.isEmpty()) return null
        if (tracks.size < trackCount) return null
        var sum = 0L
        for (song in tracks) {
            val ms = song.durationMillis()
            if (ms <= 0L) return null
            sum += ms
        }
        return sum.takeIf { it > 0L }
    }
}


// Even the largest 1920px canvas cannot fit 32 track rows at the layout's
// minimum row height. Keep artwork loading bounded for custom selections.
internal fun PlaylistPosterConfig.artworkCandidates(tracks: List<Song>): List<Song> {
    if (!visibility.showTracklist || !visibility.showTrackThumbnails) return emptyList()
    val limit = when (trackCountMode) {
        PosterTrackCountMode.AUTO -> ratio.maxAutoTracks
        PosterTrackCountMode.CUSTOM -> 32
        else -> trackCountMode.fixedCount ?: 32
    }
    return tracks.take(limit)
}

sealed interface ShareLinkAvailability {
    data class Available(val url: String) : ShareLinkAvailability
    data class Unavailable(val reason: QrUnavailableReason) : ShareLinkAvailability
}

enum class QrUnavailableReason {
    PRIVATE,
    LOCAL,
    PERSONAL_LIBRARY,
    NO_LINK,
}

object ShareableLinkResolver {
    fun resolve(browseId: String, subtitle: String?): ShareLinkAvailability {
        val trimmed = browseId.trim()
        if (trimmed.isEmpty()) {
            return ShareLinkAvailability.Unavailable(QrUnavailableReason.NO_LINK)
        }
        if (trimmed.startsWith(LocalGroups.PREFIX, ignoreCase = true) ||
            trimmed.startsWith(OfflinePlaylists.PREFIX, ignoreCase = true) ||
            trimmed.startsWith("local:", ignoreCase = true)
        ) {
            return ShareLinkAvailability.Unavailable(QrUnavailableReason.LOCAL)
        }
        if (trimmed.equals("LM", ignoreCase = true) || trimmed.equals("VLLM", ignoreCase = true)) {
            return ShareLinkAvailability.Unavailable(QrUnavailableReason.PERSONAL_LIBRARY)
        }
        if (hasPrivateToken(subtitle)) {
            return ShareLinkAvailability.Unavailable(QrUnavailableReason.PRIVATE)
        }
        if (trimmed.startsWith(SPOTIFY_PAGE_PREFIX)) {
            val spotifyId = trimmed.removePrefix(SPOTIFY_PAGE_PREFIX).trim()
            return when {
                spotifyId.startsWith("sp_local_") -> ShareLinkAvailability.Unavailable(QrUnavailableReason.LOCAL)
                spotifyId.matches(Regex("[A-Za-z0-9]{22}")) ->
                    ShareLinkAvailability.Available("https://open.spotify.com/playlist/$spotifyId")
                else -> ShareLinkAvailability.Unavailable(QrUnavailableReason.NO_LINK)
            }
        }
        val listId = trimmed.removePrefix("VL")
        return if (listId.matches(Regex("[A-Za-z0-9_-]+")) &&
            (trimmed.startsWith("VL") || listId.startsWith("PL") ||
                listId.startsWith("OLAK5uy_") || listId.startsWith("RD") ||
                listId.startsWith("UU"))) {
            ShareLinkAvailability.Available("https://music.youtube.com/playlist?list=$listId")
        } else {
            ShareLinkAvailability.Unavailable(QrUnavailableReason.NO_LINK)
        }
    }

    private fun hasPrivateToken(subtitle: String?): Boolean {
        if (subtitle.isNullOrBlank()) return false
        return subtitle.split("•", "·", "|", ",")
            .any { it.trim().equals("private", ignoreCase = true) }
    }
}

fun calculateRemainingTrackCount(totalTracks: Int, displayedTracks: Int): Int {
    if (totalTracks <= 0) return 0
    return (totalTracks - displayedTracks.coerceAtLeast(0)).coerceAtLeast(0)
}

fun formatPosterDuration(context: Context, durationMillis: Long): String? {
    val totalMinutes = (durationMillis / 60_000L).toInt()
    if (totalMinutes <= 0) return null
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) {
        context.getString(R.string.hours_minutes_short, hours, minutes)
    } else {
        context.getString(R.string.minutes_short, minutes)
    }
}

fun formatRemainingTracksLabel(context: Context, remaining: Int): String? {
    if (remaining <= 0) return null
    return if (remaining == 1) {
        context.getString(R.string.sonora_canvas_more_track)
    } else {
        context.getString(R.string.sonora_canvas_more_tracks, remaining)
    }
}

fun formatPosterTrackCountLabel(context: Context, data: PlaylistPosterData): String =
    if (data.countIsComplete) {
        context.resources.getQuantityString(R.plurals.track_count_plural, data.trackCount, data.trackCount)
    } else {
        context.resources.getQuantityString(R.plurals.playlist_tracks_loaded, data.trackCount, data.trackCount)
    }

fun sanitizedPosterFilename(
    playlistTitle: String,
    format: PosterExportFormat,
    timestampMs: Long = System.currentTimeMillis(),
): String {
    val cleaned = playlistTitle
        .trim()
        .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
        .replace(Regex("[^\\p{L}\\p{M}\\p{N}._-]"), "")
        .trim('_', '.', '-')
        .let { safe ->
            // Limit by Unicode code points rather than cutting a surrogate pair.
            safe.substring(0, safe.offsetByCodePoints(0, minOf(32, safe.codePointCount(0, safe.length))))
        }
        .ifEmpty { "Playlist" }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(timestampMs))
    return "Sonora_${cleaned}_${stamp}.${format.extension}"
}
