package moe.susil.sonora.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import moe.susil.sonora.data.model.Song
import org.json.JSONObject
import java.util.Locale
import kotlin.random.Random

internal fun previewArtistKey(artist: String): String = artist.trim().lowercase(Locale.ROOT)

/** Keep familiar artists in the mix, interleaved with new ones. */
internal fun orderLocalPreviews(
    songs: List<Song>,
    affinity: Map<String, Int> = emptyMap(),
    random: Random = Random.Default,
    liked: (Song) -> Boolean,
): List<Song> {
    val local = songs.filter { isLocalPreviewUri(it.localUri) }.distinctBy { it.localUri }
    val favourites = local.filter(liked).map { previewArtistKey(it.artist) }.toSet()
    val grouped = local.shuffled(random).groupBy { previewArtistKey(it.artist) }
    val artists = grouped.keys.shuffled(random).sortedByDescending {
        (affinity[it] ?: 0) + if (it in favourites) 12 else 0
    }.toMutableList()
    val queues = grouped.mapValues { (_, tracks) ->
        ArrayDeque(tracks.sortedByDescending { liked(it) })
    }
    return buildList {
        var slot = 0
        var remaining = local.size
        var previous: String? = null
        while (artists.isNotEmpty()) {
            val eligible = artists.filter { it != previous }.ifEmpty { artists.toList() }
            // Every fifth item explores a lower-ranked artist, if available.
            val dominant = eligible.maxByOrNull { queues.getValue(it).size }
                ?.takeIf { queues.getValue(it).size * 2 >= remaining }
            val artist = dominant ?: if (slot % 5 == 4) eligible.last() else eligible.first()
            val queue = queues.getValue(artist)
            add(queue.removeFirst())
            artists.remove(artist)
            if (queue.isNotEmpty()) artists.add(artist)
            previous = artist
            slot++
            remaining--
        }
    }
}

/** Preview feedback is private to this installation; it never becomes scrobbles. */
internal class PreviewTasteStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("local_preview", Context.MODE_PRIVATE)

    fun affinity(): Map<String, Int> = runCatching {
        val json = JSONObject(prefs.getString("artist_affinity", "{}") ?: "{}")
        json.keys().asSequence().associateWith { json.optInt(it).coerceIn(-6, 24) }
    }.getOrDefault(emptyMap())

    fun record(artist: String, delta: Int) {
        val key = previewArtistKey(artist)
        if (key.isBlank()) return
        val scores = affinity().toMutableMap()
        val score = ((scores.remove(key) ?: 0) + delta).coerceIn(-6, 24)
        scores[key] = score
        val json = JSONObject()
        scores.entries.toList().takeLast(150).forEach { (name, value) -> json.put(name, value) }
        prefs.edit().putString("artist_affinity", json.toString()).apply()
    }

    fun videoUris(): Set<String> = prefs.getStringSet("videos", emptySet()).orEmpty().toSet()
        .filter { it.startsWith("content://") }.toSet()

    fun addVideos(uris: List<Uri>): Set<String> {
        val accepted = uris.filter { uri ->
            uri.scheme == "content" &&
                runCatching {
                    context.contentResolver.getType(uri)?.startsWith("video/") == true
                }.getOrDefault(false) &&
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    true
                }.getOrDefault(false)
        }.map(Uri::toString)
        val updated = videoUris() + accepted
        prefs.edit().putStringSet("videos", updated).apply()
        return updated
    }

    fun removeVideo(uri: String): Set<String> {
        val updated = videoUris() - uri
        // The document and any other app features' access are left untouched.
        prefs.edit().putStringSet("videos", updated).apply()
        return updated
    }
}
