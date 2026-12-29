package moe.susil.sonora.playback

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import kotlinx.coroutines.*
import moe.susil.sonora.auth.AuthStore
import moe.susil.sonora.data.YtMusicRepository
import moe.susil.sonora.data.model.Song

/** Explicit, per-profile opt-in. Count elapsed playing time, never seek position. */
internal class PlaylistCapture(context: Context) {
    private val prefs = context.getSharedPreferences("playlist_capture", Context.MODE_PRIVATE)
    private val auth by lazy { AuthStore(context.applicationContext) }
    private fun key(): String? {
        if (auth.hasPendingTransition()) return null
        val account = auth.activeSession?.accountId ?: return null
        return Uri.encode(account) + ":" + Uri.encode(auth.activeProfileId.orEmpty())
    }
    fun target() = key()?.let { prefs.getString(it,null) }
    fun choose(id: String): Boolean {
        val k = key() ?: return false
        prefs.edit().putString(k,id.takeIf { it.isNotEmpty() }).apply()
        return id.isNotEmpty()
    }

    private var timer: Job? = null
    private var started = 0L
    private var remaining = 30000L
    private var current: String? = null
    private var destination: Pair<String,String>? = null

    fun update(scope: CoroutineScope, song: Song?, playing: Boolean, changed: Boolean = false) {
        timer?.cancel()
        timer = null
        val now = SystemClock.elapsedRealtime()
        if (changed || song?.videoId != current) {
            current = song?.videoId
            remaining = 30000L
            destination = null
        } else if (started != 0L) remaining = (remaining - (now-started)).coerceAtLeast(1L)
        started = 0L
        if (!playing || song == null || remaining <= 0 || song.localUri != null || song.localPath != null ||
            !song.videoId.matches(Regex("[A-Za-z0-9_-]{11}")) || prefs.all.isEmpty()) return
        val k = key() ?: return
        val id = prefs.getString(k,null) ?: return
        if (destination != (k to id)) {
            remaining = 30000L
            destination = k to id
        }
        started = now
        timer = scope.launch {
            delay(remaining)
            timer = null
            remaining = 0L
            started = 0L
            fun selected() = key() == k && prefs.getString(k,null) == id
            if (!selected()) return@launch
            val browse = "VL" + id
            if (YtMusicRepository.playlistOwned(browse).getOrNull() != true) return@launch
            val tracks = YtMusicRepository.playlistEntries(browse).getOrNull() ?: return@launch
            ensureActive()
            if (tracks.none { it.videoId == song.videoId } && selected()) {
                YtMusicRepository.addToPlaylist(id,listOf(song.videoId))
            }
        }
    }
}
