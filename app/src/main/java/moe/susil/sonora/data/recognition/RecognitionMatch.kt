package moe.susil.sonora.data.recognition

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
internal data class RecognitionMatch(
    val id: String = "",
    val title: String,
    val artist: String = "",
    val artworkUrl: String? = null,
) {
    val searchQuery: String get() = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
    val identity: String get() = id.ifBlank { searchQuery.lowercase(java.util.Locale.ROOT) }
}

internal fun parseRecognitionMatch(body: String): RecognitionMatch? {
    val root = Json.parseToJsonElement(body) as? JsonObject ?: error("Invalid recognition response")
    val track = root["track"] as? JsonObject ?: return null
    fun JsonObject.string(key: String): String? =
        (get(key) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
    val title = track.string("title")?.take(300) ?: return null
    val images = track["images"] as? JsonObject
    val artwork = (images?.string("coverarthq") ?: images?.string("coverart"))
        ?.takeIf { it.startsWith("https://", ignoreCase = true) && it.length <= 2048 }
    return RecognitionMatch(
        id = track.string("key")?.take(128).orEmpty(),
        title = title,
        artist = track.string("subtitle")?.take(300).orEmpty(),
        artworkUrl = artwork,
    )
}

internal const val RECOGNITION_HISTORY_LIMIT = 30

internal fun recordRecognition(
    history: List<RecognitionMatch>,
    match: RecognitionMatch,
): List<RecognitionMatch> =
    (listOf(match) + history.filterNot { it.identity == match.identity })
        .take(RECOGNITION_HISTORY_LIMIT)

/** No recordings/signatures are stored. History is local and scoped to the listener profile. */
internal class RecognitionHistory(context: Context, profileKey: String) {
    // A single explicitly excluded preference file also prevents Android
    // cloud backup/device-transfer from copying recognition history.
    private val prefs = context.applicationContext.getSharedPreferences(
        "sonora_recognition_history",
        Context.MODE_PRIVATE,
    )
    private val key = "matches_" + android.net.Uri.encode(profileKey)

    fun read(): List<RecognitionMatch> =
        runCatching {
            Json.decodeFromString<List<RecognitionMatch>>(prefs.getString(key, "[]") ?: "[]")
                .filter { it.title.isNotBlank() }.take(RECOGNITION_HISTORY_LIMIT)
        }.getOrDefault(emptyList())

    fun save(match: RecognitionMatch): List<RecognitionMatch> =
        recordRecognition(read(), match).also { history ->
            prefs.edit().putString(key, Json.encodeToString(history)).apply()
        }

    fun clear() {
        prefs.edit().remove(key).apply()
    }
}
