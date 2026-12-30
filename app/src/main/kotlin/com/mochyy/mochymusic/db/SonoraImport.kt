package com.mochyy.mochymusic.db

import android.content.Context
import android.util.Log
import com.mochyy.mochymusic.db.entities.ArtistEntity
import com.mochyy.mochymusic.db.entities.PlaylistEntity
import com.mochyy.mochymusic.db.entities.PlaylistSongMap
import com.mochyy.mochymusic.db.entities.SongArtistMap
import com.mochyy.mochymusic.db.entities.SongEntity
import java.time.LocalDateTime
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

// Run on IO. Keep both legacy stores untouched, including records we cannot read.
internal object SonoraImport {
    @Synchronized
    fun run(context: Context, db: MusicDatabase) {
        val done = context.getSharedPreferences("sonora_import_v1", Context.MODE_PRIVATE)
        for (store in listOf("sonora_local_playlists", "sonora_offline_playlists")) {
            if (done.getBoolean(store, false)) continue
            try {
                val prefs = context.getSharedPreferences(store, Context.MODE_PRIVATE)
                val lists = JSONArray(prefs.getString("playlists_json", null) ?: continue)
                var complete = true
                for (index in 0 until lists.length()) {
                    try {
                        val list = lists.getJSONObject(index)
                        db.playlistTransaction { db.importList(store, list) }
                    } catch (error: Exception) {
                        complete = false
                        Log.w("SonoraImport", "Playlist $index pending retry: ${error.javaClass.simpleName}")
                    }
                }
                if (complete) done.edit().putBoolean(store, true).commit()
            } catch (error: Exception) {
                Log.w("SonoraImport", "Store pending retry: ${error.javaClass.simpleName}")
            }
        }
    }

    private fun JSONObject.field(key: String) =
        if (isNull(key)) null else optString(key).trim().takeIf { it.isNotEmpty() }

    private fun durationSeconds(value: String?): Int {
        val parts = value?.split(':') ?: return -1
        if (parts.size !in 1..3) return -1
        var seconds = 0L
        for (part in parts) {
            val number = part.toIntOrNull() ?: return -1
            if (number < 0) return -1
            seconds = seconds * 60 + number
            if (seconds > Int.MAX_VALUE) return -1
        }
        return seconds.toInt()
    }

    private fun stableId(key: String) = "sonora_" + UUID.nameUUIDFromBytes(key.toByteArray())

    private fun MusicDatabase.importList(store: String, list: JSONObject) {
        val id = stableId(store + ":" + requireNotNull(list.field("id")))
        if (playlistEntity(id) != null) return
        val rows = list.getJSONArray("songs")
        insert(PlaylistEntity(
            id = id, name = requireNotNull(list.field("title")),
            description = list.field("description"), bookmarkedAt = LocalDateTime.now(),
            thumbnailUrl = rows.optJSONObject(0)?.field("thumbnailUrl"),
            isLocal = store == "sonora_offline_playlists",
        ))
        for (position in 0 until rows.length()) {
            val row = rows.getJSONObject(position)
            val uri = row.field("localUri")
            val songId = if (uri != null) stableId(uri) else requireNotNull(row.field("videoId"))
            val seconds = durationSeconds(row.field("durationText"))
            val inserted = insert(SongEntity(
                id = songId, title = requireNotNull(row.field("title")),
                duration = seconds, thumbnailUrl = row.field("thumbnailUrl"),
                albumName = row.field("albumName"), isLocal = uri != null, localUri = uri,
            ))
            val artist = row.field("artist")
            if (inserted != -1L && artist != null) {
                val artistId = row.field("artistId") ?: stableId("artist:$artist")
                insert(ArtistEntity(id = artistId, name = artist))
                insert(SongArtistMap(songId = songId, artistId = artistId, position = 0))
            }
            insert(PlaylistSongMap(playlistId = id, songId = songId, position = position))
        }
    }
}
