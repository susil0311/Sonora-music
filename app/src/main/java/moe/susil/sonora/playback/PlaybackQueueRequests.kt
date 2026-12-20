package moe.susil.sonora.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import java.util.UUID

/** One pending in-process queue start; only its token crosses the media session. */
internal class PlaybackQueueRequestStore {
    data class Request(
        val items: List<MediaItem>,
        val canonicalItems: List<MediaItem>,
        val startIndex: Int,
        val positionMs: Long,
        val requestedAtMs: Long = 0L,
    )

    private var latestToken: String? = null
    private var pending: Request? = null

    @Synchronized
    fun begin(): String = UUID.randomUUID().toString().also {
        latestToken = it
        pending = null
    }

    @Synchronized
    fun submit(token: String, request: Request): Boolean {
        if (token != latestToken) return false
        pending = request
        return true
    }

    @Synchronized
    fun take(token: String?): Request? {
        if (token == null || token != latestToken) return null
        val request = pending ?: return null
        latestToken = null
        pending = null
        return request
    }

    @Synchronized
    fun discard(token: String) {
        if (latestToken == token) cancelPending()
    }

    /** New selections and explicit pauses invalidate older, still-building queues. */
    @Synchronized
    fun cancelPending() {
        latestToken = null
        pending = null
    }
}

internal val playbackQueueRequests = PlaybackQueueRequestStore()

/** A pending start is a pause action even before the first audio sample. */
internal fun playbackRequested(playWhenReady: Boolean, playbackState: Int): Boolean =
    playWhenReady && (playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_READY)

/** Called on the service's player/application looper, without suspending between commands. */
internal fun startSelectedMediaItems(
    player: Player,
    request: PlaybackQueueRequestStore.Request,
    prepareBeforePlay: Boolean,
) {
    player.setMediaItems(request.items, request.startIndex, request.positionMs)
    if (prepareBeforePlay) {
        // Preserve remote speaker and Listen Together's existing transport routing.
        player.prepare()
        player.play()
    } else {
        // Latch intent before decoding. Never force play again on STATE_READY,
        // since a later user pause or audio-focus loss must remain authoritative.
        player.play()
        player.prepare()
    }
}
