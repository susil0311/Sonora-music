package moe.susil.sonora.data.spotify

import android.content.Context
import android.content.SharedPreferences
import moe.susil.sonora.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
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
    private const val RECOVERY_PREFIX = "playlists_recovery_"

    private lateinit var prefs: SharedPreferences
    data class StorageStatus(val pending: Boolean = false, val failure: Boolean = false, val recovered: Boolean = false)
    private val _storageStatus = MutableStateFlow(StorageStatus())
    val storageStatus = _storageStatus.asStateFlow()
    private data class Recovery(val key: String, val raw: String)
    private var recovery: Recovery? = null
    private var revision = 0L
    private data class WriteRequest(
        val revision: Long,
        val playlists: List<LocalPlaylist>,
        val recovery: Recovery?,
    )
    private val writes = Channel<WriteRequest>(Channel.CONFLATED)
    private val writer = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        writer.launch {
            for (request in writes) {
                val success = runCatching {
                    val encoded = encode(request.playlists)
                    // Never replace a damaged payload without retaining its
                    // exact original text in the same durable transaction.
                    val edit = prefs.edit()
                    request.recovery?.let { edit.putString(it.key, it.raw) }
                    edit.putString(KEY_PLAYLISTS, encoded).commit()
                }.getOrDefault(false)
                synchronized(this@LocalPlaylistStore) {
                    if (success && recovery == request.recovery) recovery = null
                    if (request.revision == revision) {
                        _storageStatus.value = StorageStatus(
                            pending = false, failure = !success,
                            recovered = _storageStatus.value.recovered || request.recovery != null,
                        )
                    }
                }
            }
        }
    }

    private val _playlists = MutableStateFlow<List<LocalPlaylist>>(emptyList())
    val playlists = _playlists.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (this::prefs.isInitialized) return
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        load()
    }

    private fun load() {
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return
        val recovered = mutableListOf<LocalPlaylist>()
        val seen = mutableSetOf<String>()
        var damaged = false
        val array = runCatching { JSONArray(raw) }.getOrNull()
        if (array == null) damaged = true
        else for (i in 0 until array.length()) {
            val playlist = runCatching {
                val obj = array.getJSONObject(i)
                val id = obj.getString("id").also { require(it.isNotBlank() && it !in seen) }
                val title = obj.getString("title")
                val description = obj.optString("description", null)
                    .takeIf { !it.isNullOrBlank() && it != "null" }
                val songsArray = obj.getJSONArray("songs")
                val songs = mutableListOf<Song>()
                for (j in 0 until songsArray.length()) {
                    val song = runCatching { decodeSong(songsArray.getJSONObject(j)) }.getOrNull()
                    if (song == null) damaged = true else songs.add(song)
                }
                LocalPlaylist(id, title, songs.toList(), description)
            }.getOrNull()
            if (playlist == null) damaged = true
            else {
                seen.add(playlist.id)
                recovered.add(playlist)
            }
        }
        _playlists.value = recovered.toList()
        if (damaged) {
            recovery = Recovery(RECOVERY_PREFIX + java.util.UUID.randomUUID().toString(), raw)
            _storageStatus.value = StorageStatus(recovered = true)
            persist(_playlists.value)
        }
    }

    private fun decodeSong(sObj: JSONObject): Song {
        require(sObj.optString("videoId").isNotBlank())
        return Song(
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

    /** An occurrence is captured from the unsorted, unfiltered page snapshot. */
    data class Occurrence(val browseId: String, val index: Int, val expected: List<Song>)
    data class Removed(val occurrence: Occurrence, val remaining: List<Song>)

    @Synchronized
    fun removeOccurrence(occurrence: Occurrence): Removed? {
        val snapshot = _playlists.value
        val playlist = snapshot.firstOrNull { it.browseId == occurrence.browseId } ?: return null
        if (playlist.songs != occurrence.expected || occurrence.index !in playlist.songs.indices) return null
        val remaining = playlist.songs.filterIndexed { index, _ -> index != occurrence.index }
        val updated = snapshot.map { if (it.id == playlist.id) it.copy(songs = remaining) else it }
        _playlists.value = updated
        persist(updated)
        return Removed(occurrence, remaining)
    }

    @Synchronized
    fun undoRemoval(removed: Removed): Boolean =
        replaceTracks(removed.occurrence.browseId, removed.remaining, removed.occurrence.expected)

    /** Legacy callers without an occurrence must not remove an ambiguous duplicate. */
    @Synchronized
    fun removeSong(browseId: String, song: Song) {
        val playlist = getPlaylist(browseId) ?: return
        val matches = playlist.songs.indices.filter { playlist.songs[it].videoId == song.videoId }
        if (matches.size == 1) removeOccurrence(Occurrence(browseId, matches.single(), playlist.songs))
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

    @Synchronized
    fun retryPersistence() = persist(_playlists.value)

    private fun persist(list: List<LocalPlaylist>) {
        if (!this::prefs.isInitialized) return
        val request = WriteRequest(++revision, list, recovery)
        _storageStatus.value = _storageStatus.value.copy(pending = true, failure = false)
        if (writes.trySend(request).isFailure) {
            _storageStatus.value = _storageStatus.value.copy(pending = false, failure = true)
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
