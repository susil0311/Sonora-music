package moe.susil.sonora.data.recognition

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import moe.susil.sonora.data.model.SearchResult
import moe.susil.sonora.data.model.Song
import java.text.Normalizer
import java.util.Locale

@Serializable
internal data class RecognitionMatch(
    val id: String = "",
    val title: String,
    val artist: String = "",
    val artworkUrl: String? = null,
    val detectedAt: Long = 0L,
    val provider: String = "Shazam",
) {
    val searchQuery: String get() = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
    // A fallback provider may use a different ID for the same track.
    val identity: String get() = normalizeRecognitionText(title) + " / " + normalizeRecognitionText(artist)
}

private fun JsonObject.string(key: String): String? =
    (get(key) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }

private fun safeArtwork(url: String?): String? =
    url?.takeIf { it.startsWith("https://", ignoreCase = true) && it.length <= 2048 }

internal fun parseRecognitionMatch(body: String): RecognitionMatch? {
    val root = Json.parseToJsonElement(body) as? JsonObject ?: error("Invalid recognition response")
    val track = root["track"] as? JsonObject ?: return null
    val title = track.string("title")?.take(300) ?: return null
    val images = track["images"] as? JsonObject
    return RecognitionMatch(
        id = track.string("key")?.take(128).orEmpty(),
        title = title,
        artist = track.string("subtitle")?.take(300).orEmpty(),
        artworkUrl = safeArtwork(images?.string("coverarthq") ?: images?.string("coverart")),
        detectedAt = System.currentTimeMillis(),
    )
}

internal fun parseAudDMatch(body: String): RecognitionMatch? {
    val root = Json.parseToJsonElement(body) as? JsonObject ?: error("Invalid AudD response")
    check(root.string("status") == "success") { "AudD rejected the request" }
    val track = root["result"] as? JsonObject ?: return null
    val title = track.string("title")?.take(300) ?: return null
    val spotify = track["spotify"] as? JsonObject
    val album = spotify?.get("album") as? JsonObject
    val images = album?.get("images") as? JsonArray
    val artwork = (images?.firstOrNull() as? JsonObject)?.string("url")
    return RecognitionMatch(
        id = spotify?.string("id")?.take(128).orEmpty(),
        title = title,
        artist = track.string("artist")?.take(300).orEmpty(),
        artworkUrl = safeArtwork(artwork),
        detectedAt = System.currentTimeMillis(),
        provider = "AudD",
    )
}

internal const val RECOGNITION_HISTORY_LIMIT = 30

internal fun recordRecognition(
    history: List<RecognitionMatch>,
    match: RecognitionMatch,
): List<RecognitionMatch> =
    (listOf(match) + history.filterNot { it.identity == match.identity ||
        (match.id.isNotBlank() && it.id == match.id && it.provider == match.provider) })
        .take(RECOGNITION_HISTORY_LIMIT)

private val RECOGNITION_NON_WORD = Regex("[^\\p{L}\\p{N}\\p{M}]+")

/** Keep version words (live/remix/cover) significant; never guess a recording. */
internal fun normalizeRecognitionText(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFC)
        .lowercase(Locale.ROOT)
        .replace(RECOGNITION_NON_WORD, " ")
        .trim()

internal fun isConfidentRecognitionMatch(match: RecognitionMatch, song: Song): Boolean =
    isConfidentRecognitionMatch(match, song.title, song.artist)

internal fun isConfidentRecognitionMatch(match: RecognitionMatch, title: String, artist: String): Boolean =
    match.artist.isNotBlank() &&
        normalizeRecognitionText(title) == normalizeRecognitionText(match.title) &&
        normalizeRecognitionText(artist) == normalizeRecognitionText(match.artist)

internal fun recognitionCandidates(rows: List<SearchResult>, match: RecognitionMatch): List<Song> =
    rows.mapNotNull { row ->
        when (row) {
            is SearchResult.TopTrack -> row.song
            is SearchResult.Track -> row.song
            is SearchResult.Browse -> null
        }
    }.distinctBy { it.videoId }
        .sortedByDescending { isConfidentRecognitionMatch(match, it) }
        .take(8)
