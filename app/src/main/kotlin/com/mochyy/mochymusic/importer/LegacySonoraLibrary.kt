package com.mochyy.mochymusic.importer

import android.content.Context
import android.net.Uri
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.ArtistEntity
import com.mochyy.mochymusic.db.entities.PlaylistEntity
import com.mochyy.mochymusic.db.entities.PlaylistSongMap
import com.mochyy.mochymusic.db.entities.SongArtistMap
import com.mochyy.mochymusic.db.entities.SongEntity
import java.io.File
import java.time.LocalDateTime
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/** Read-only bridge for Discovery Dial. Stable IDs make retries after a process
 * restart safe. Never reinterpret cached audio as a completed Media3 download. */
internal object LegacySonoraLibrary {
    private fun stable(value: String) = UUID.nameUUIDFromBytes(value.toByteArray()).toString()
    private fun JSONObject.field(name: String) = optString(name).takeUnless { it.isBlank() || it == "null" }

    suspend fun importOnce(context: Context, db: MusicDatabase) {
        if (com.mochyy.mochymusic.link.tv.TvProfiles.active() != null ||
            com.mochyy.mochymusic.profiles.Profiles.active()?.primary == false) return
        val marker = context.getSharedPreferences("legacy_sonora_import", Context.MODE_PRIVATE)
        if (marker.getBoolean("done", false)) return
        val now = LocalDateTime.now()
        val sources = listOf("sonora_offline_playlists", "sonora_local_playlists").mapNotNull { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).getString("playlists_json", null)
                ?.let { name to JSONArray(it) }
        }
        if (sources.isNotEmpty()) db.withTransaction {
            for ((source, lists) in sources) for (i in 0 until lists.length()) {
                val item = lists.getJSONObject(i)
                val original = item.getString("id")
                val liked = source == "sonora_offline_playlists" && original == "liked"
                val playlist = "LP" + stable("$source:$original")
                if (!liked) {
                    if (playlistEntity(playlist) != null) continue
                    insert(PlaylistEntity(id = playlist, name = item.getString("title"), bookmarkedAt = now))
                }
                val tracks = item.getJSONArray("songs")
                for (j in 0 until tracks.length()) {
                    val track = tracks.getJSONObject(j)
                    val uri = track.field("localUri") ?: track.field("localPath")?.let { Uri.fromFile(File(it)).toString() }
                    val id = if (uri != null) "LOCAL_" + stable(uri) else track.getString("videoId")
                    require(id.isNotBlank())
                    val seconds = track.field("durationText")?.split(':')?.fold(0) { total, part ->
                        val n = part.toIntOrNull()
                        if (n == null || total !in 0..1000000) -1 else total * 60 + n
                    } ?: -1
                    val date = if (liked) now.minusSeconds(j.toLong()) else null
                    val inserted = insert(SongEntity(
                        id = id, title = track.getString("title"), duration = seconds,
                        thumbnailUrl = track.field("thumbnailUrl"), albumName = track.field("albumName"),
                        localUri = uri, isLocal = uri != null, isVideo = track.optBoolean("isVideo"),
                        liked = liked, likedDate = date, inLibrary = date,
                    ))
                    if (inserted != -1L) {
                        track.field("artist")?.let { name ->
                            val artist = track.field("artistId") ?: "legacy_" + stable(name)
                            insert(ArtistEntity(id = artist, name = name))
                            insert(SongArtistMap(songId = id, artistId = artist, position = 0))
                        }
                    } else if (liked) {
                        val previous = getSongByIdBlocking(id)?.song
                        if (previous != null && !previous.liked) {
                            update(previous.copy(liked = true, likedDate = date, inLibrary = previous.inLibrary ?: date))
                        }
                    }
                    if (!liked) insert(PlaylistSongMap(playlistId = playlist, songId = id, position = j))
                }
            }
        }
        marker.edit().putBoolean("done", true).commit()
    }
}
