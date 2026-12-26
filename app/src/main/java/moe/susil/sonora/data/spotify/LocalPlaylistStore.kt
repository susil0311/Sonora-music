package moe.susil.sonora.data.spotify

import android.content.Context
import android.content.SharedPreferences
import moe.susil.sonora.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class LocalPlaylist(
    val id: String,
    val title: String,
    val songs: List<Song>,
    val description: String? = null,
) {
    val browseId: String get() = "local:playlist:$id"
}

object LocalPlaylistStore {
    private const val PREF_NAME = "sonora_local_playlists"
    private const val KEY_PLAYLISTS = "playlists_json"

    private lateinit var prefs: SharedPreferences
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val revision = java.util.concurrent.atomic.AtomicLong()
    private var recovery: Pair<String, String>? = null
    private val _storageWarning = MutableStateFlow(false)
    val storageWarning = _storageWarning.asStateFlow()

    private val _playlists = MutableStateFlow<List<LocalPlaylist>>(emptyList())
    val playlists = _playlists.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        load()
    }

    private fun load() {
        if (!this::prefs.isInitialized) return
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return
        fun preserveOriginal() {
            if (recovery == null) recovery = ("recovery_" + java.util.UUID.randomUUID()) to raw
            _storageWarning.value = true
        }
        runCatching {
            val list = mutableListOf<LocalPlaylist>()
            val jsonArray = JSONArray(raw)
            for (i in 0 until jsonArray.length()) {
                try {
                    val obj = jsonArray.getJSONObject(i)
                    val id = obj.getString("id")
                    val title = obj.getString("title")
                    val description = obj.optString("description", null)
                        .takeIf { !it.isNullOrBlank() && it != "null" }
                    val songsArray = obj.getJSONArray("songs")
                    val songs = mutableListOf<Song>()
                    for (j in 0 until songsArray.length()) {
                        val sObj = songsArray.getJSONObject(j)
                        val song = Song(
                            videoId = sObj.optString("videoId", ""),
                            title = sObj.optString("title", ""),
                            artist = sObj.optString("artist", ""),
                            thumbnailUrl = sObj.optString("thumbnailUrl", null).takeIf { !it.isNullOrBlank() && it != "null" },
                            durationText = sObj.optString("durationText", null).takeIf { !it.isNullOrBlank() && it != "null" },
                            artistId = sObj.optString("artistId", null).takeIf { !it.isNullOrBlank() && it != "null" },
                            albumId = sObj.optString("albumId", null).takeIf { !it.isNullOrBlank() && it != "null" },
                            albumName = sObj.optString("albumName", null).takeIf { !it.isNullOrBlank() && it != "null" },
                            isVideo = sObj.optBoolean("isVideo", false),
                            isVideoOrigin = sObj.optBoolean("isVideoOrigin", sObj.optBoolean("isVideo", false)),
                            localUri = sObj.optString("localUri", null).takeUnless { it.isNullOrBlank() || it == "null" },
                            localPath = sObj.optString("localPath", null).takeUnless { it.isNullOrBlank() || it == "null" },
                            downloadFormat = sObj.optString("downloadFormat", null).takeUnless { it.isNullOrBlank() || it == "null" },
                        )
                        songs.add(song)
                    }
                    list.add(LocalPlaylist(id, title, songs, description))
                } catch (_: org.json.JSONException) {
                    preserveOriginal()
                }
            }
            _playlists.value = list
        }.onFailure { preserveOriginal() }
    }

    @Synchronized
    fun savePlaylist(title: String, songs: List<Song>): LocalPlaylist {
        val id = "sp_local_" + java.util.UUID.randomUUID()
        val playlist = LocalPlaylist(id = id, title = title, songs = songs.toList())
        val updated = listOf(playlist) + _playlists.value.filterNot { it.id == id }
        _playlists.value = updated
        persist(updated)
        return playlist
    }

    /** Appends [songs] not already in playlist [id]; returns count added, or null if not found. */
    @Synchronized
    fun addSongs(id: String, songs: List<Song>): Int? {
        val playlist = getPlaylist(id) ?: return null
        val known = playlist.songs.mapTo(HashSet()) { it.videoId }
        val missing = songs.distinctBy { it.videoId }.filterNot { it.videoId in known }
        if (missing.isEmpty()) return 0
        val updated = _playlists.value.map {
            if (it.id == playlist.id) it.copy(songs = it.songs + missing) else it
        }
        _playlists.value = updated
        persist(updated)
        return missing.size
    }

    @Synchronized
    fun deletePlaylist(id: String) {
        val updated = _playlists.value.filterNot { it.id == id || it.browseId == id || it.id == id.removePrefix("local:playlist:") }
        _playlists.value = updated
        persist(updated)
    }

    @Synchronized
    fun renamePlaylist(id: String, newTitle: String) {
        val cleanId = id.removePrefix("local:playlist:").removePrefix("VL")
        val updated = _playlists.value.map {
            if (it.id == cleanId || it.id == id || it.browseId == id) {
                it.copy(title = newTitle)
            } else it
        }
        _playlists.value = updated
        persist(updated)
    }

    @Synchronized
    fun updateDescription(id: String, description: String?) {
        val cleanId = id.removePrefix("local:playlist:").removePrefix("VL")
        val normalized = description?.trim()?.takeIf { it.isNotBlank() }
        val updated = _playlists.value.map {
            if (it.id == cleanId || it.id == id || it.browseId == id) {
                it.copy(description = normalized)
            } else it
        }
        _playlists.value = updated
        persist(updated)
    }

    /**
     * Takes one row of [song] out of the playlist at [browseId]. The first
     * copy, when the playlist holds it twice: rows here carry no per-row id
     * to say which copy was picked, and they play the same either way.
     */
    @Synchronized
    fun removeSong(browseId: String, song: Song) {
        val updated = _playlists.value.map { playlist ->
            if (playlist.browseId != browseId) return@map playlist
            val index = playlist.songs.indexOfFirst { it.videoId == song.videoId }
            if (index < 0) playlist else playlist.copy(songs = playlist.songs.filterIndexed { i, _ -> i != index })
        }
        _playlists.value = updated
        persist(updated)
    }

    fun removeOccurrence(browseId: String, expected: List<Song>, index: Int, videoId: String): Boolean {
        if (expected.getOrNull(index)?.videoId != videoId) return false
        return replaceTracks(browseId, expected, expected.filterIndexed { i, _ -> i != index })
    }

    fun getPlaylist(id: String): LocalPlaylist? {
        val cleanId = id.removePrefix("local:playlist:").removePrefix("VL")
        return _playlists.value.firstOrNull { it.id == cleanId || it.id == id || it.browseId == id }
    }

    @Synchronized
    fun replaceTracks(browseId: String, expected: List<Song>, songs: List<Song>): Boolean {
        val snapshot = _playlists.value
        val playlist = snapshot.firstOrNull { it.browseId == browseId } ?: return false
        if (playlist.songs != expected) return false
        val updated = snapshot.map { if (it.id == playlist.id) it.copy(songs = songs.toList()) else it }
        if (!_playlists.compareAndSet(snapshot, updated)) return false
        persist(updated)
        return true
    }

    private fun persist(list: List<LocalPlaylist>) {
        if (!this::prefs.isInitialized) return
        val version = revision.incrementAndGet()
        val backup = recovery
        writer.execute {
            if (version != revision.get()) return@execute
            try {
                val editor = prefs.edit()
                // Replace the collection and retain any damaged original atomically.
                if (backup != null) editor.putString(backup.first, backup.second)
                if (!editor.putString(KEY_PLAYLISTS, encode(list)).commit()) _storageWarning.value = true
            } catch (_: Exception) {
                _storageWarning.value = true
            }
        }
    }

    private fun encode(list: List<LocalPlaylist>): String {
        val jsonArray = JSONArray()
        for (playlist in list) {
            val pObj = JSONObject()
            pObj.put("id", playlist.id)
            pObj.put("title", playlist.title)
            if (!playlist.description.isNullOrBlank()) {
                pObj.put("description", playlist.description)
            }
            val songsArray = JSONArray()
            for (song in playlist.songs) {
                val sObj = JSONObject()
                sObj.put("videoId", song.videoId)
                sObj.put("title", song.title)
                sObj.put("artist", song.artist)
                sObj.put("thumbnailUrl", song.thumbnailUrl)
                sObj.put("durationText", song.durationText)
                sObj.put("artistId", song.artistId)
                sObj.put("albumId", song.albumId)
                sObj.put("albumName", song.albumName)
                sObj.put("isVideo", song.isVideo)
                sObj.put("isVideoOrigin", song.isVideoOrigin)
                sObj.put("localUri", song.localUri)
                sObj.put("localPath", song.localPath)
                sObj.put("downloadFormat", song.downloadFormat)
                songsArray.put(sObj)
            }
            pObj.put("songs", songsArray)
            jsonArray.put(pObj)
        }
        return jsonArray.toString()
    }
}
