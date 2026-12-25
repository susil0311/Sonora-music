package moe.susil.sonora.data.preview

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import moe.susil.sonora.data.DebugLog as Log
import moe.susil.sonora.data.Http
import moe.susil.sonora.data.model.Song
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale

/** Apple's free 30-second clip of a song and high-resolution cover artwork. */
data class ItunesPreview(val clipUrl: String, val artworkUrl: String?)

/**
 * Song previews from the public iTunes Search API (ported from Laya).
 * Matches strictly on both title and credited artist so the wrong clip is never played.
 */
object ItunesPreviews {
    private const val TAG = "ItunesPreviews"
    private const val SEARCH = "https://itunes.apple.com/search"

    private val lock = Any()
    private val cache = HashMap<String, ItunesPreview?>()

    suspend fun find(song: Song): ItunesPreview? {
        synchronized(lock) { if (song.videoId in cache) return cache[song.videoId] }
        val found = withContext(Dispatchers.IO) { runCatching { lookup(song) } }
        found.onSuccess { synchronized(lock) { cache[song.videoId] = it } }
            .onFailure { Log.w(TAG, "lookup failed for ${song.title}: ${it.message}") }
        return found.getOrNull()
    }

    private fun lookup(song: Song): ItunesPreview? {
        val term = "${titleKey(song.title, spaced = true)} ${credits(song.artist).firstOrNull().orEmpty()}".trim()
        if (term.isEmpty()) return null
        val country = Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"
        val url = "$SEARCH?term=${URLEncoder.encode(term, "UTF-8")}&entity=song&limit=5&country=$country"
        val request = Request.Builder().url(url).build()
        val body = Http.transportClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("iTunes search HTTP ${response.code}")
            response.body.string()
        }
        val results = (Json.parseToJsonElement(body) as? JsonObject)?.get("results") as? JsonArray ?: return null
        val hit = results.filterIsInstance<JsonObject>().firstOrNull {
            matches(song.title, song.artist, it.string("trackName"), it.string("artistName"))
        } ?: return null.also { Log.d(TAG, "no match for ${song.title} / ${song.artist}") }
        val clip = hit.string("previewUrl").takeIf { it.startsWith("https://") } ?: return null
        val art = hit.string("artworkUrl100").takeIf { it.isNotBlank() }?.replace("100x100bb", "1000x1000bb")
        return ItunesPreview(clip, art)
    }

    fun matches(title: String, artist: String, trackName: String, artistName: String): Boolean {
        val a = titleKey(title)
        val b = titleKey(trackName)
        if (a.isEmpty() || b.isEmpty()) return false
        val titleOk = a == b || (minOf(a.length, b.length) >= 4 && (a.startsWith(b) || b.startsWith(a)))
        if (!titleOk) return false
        val ours = credits(artist).map(::key).filter { it.isNotEmpty() }
        val theirs = credits(artistName).map(::key).filter { it.isNotEmpty() }
        return ours.any { o -> theirs.any { t -> o == t || o.contains(t) || t.contains(o) } }
    }

    private val BRACKETS = Regex("[(\\[{].*?[)\\]}]")
    private val CREDIT_SPLIT = Regex("\\s*(?:,|&| and | x | feat\\.? | ft\\.? )\\s*", RegexOption.IGNORE_CASE)

    private fun titleKey(title: String, spaced: Boolean = false): String {
        val bare = title.replace(BRACKETS, " ").substringBefore(" - ").trim()
        return if (spaced) bare else key(bare)
    }

    private fun credits(artist: String): List<String> =
        artist.split(CREDIT_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }

    private fun key(text: String): String = text.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    private fun JsonObject.string(name: String): String = (get(name) as? JsonPrimitive)?.contentOrNull.orEmpty()
}
