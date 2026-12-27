package moe.susil.sonora.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/** One pending in-process queue start; only its token crosses the media session. */
internal class PlaybackQueueRequestStore {
    data class Request(
        val items: List<MediaItem>,
        val canonicalItems: List<MediaItem>,
        val startIndex: Int,
        val positionMs: Long,
        val requestedAtMs: Long = 0L,
        val originalOrder: List<String> = emptyList(),
        val prepareOnly: Boolean = false,
    )

    // Media3 reports actual output independently of controller buffering state.
    @Volatile private var lastOutput: Pair<String, Long>? = null

    fun noteAudioOutput(mediaId: String) {
        lastOutput = mediaId to System.nanoTime()
    }

    fun outputStartedSince(mediaId: String, since: Long): Boolean {
        val output = lastOutput ?: return false
        return output.first == mediaId && output.second >= since
    }

    private var latestToken: String? = null
    private var pending: Request? = null
    private val _hasPending = MutableStateFlow(false)
    /** True from the tap's reservation, even before Media3 items have been built. */
    val hasPending = _hasPending.asStateFlow()

    @Synchronized
    fun begin(): String = UUID.randomUUID().toString().also {
        latestToken = it
        pending = null
        _hasPending.value = true
    }

    @Synchronized
    fun isCurrent(token: String): Boolean = latestToken == token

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
        _hasPending.value = false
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
        _hasPending.value = false
    }
}

internal val playbackQueueRequests = PlaybackQueueRequestStore()

/** Cancel locally before sending pause, even if the previous MediaController item is already paused. */
internal fun cancelPendingPlaybackSelection(): Boolean {
    if (!playbackQueueRequests.hasPending.value && !BoundedContextRequests.hasPending.value) return false
    playbackQueueRequests.cancelPending()
    BoundedContextRequests.cancelPending()
    PlaybackStartupWarmup.cancel()
    return true
}

/** A pending start is a pause action even before the first audio sample. */
internal fun playbackRequested(playWhenReady: Boolean, playbackState: Int): Boolean =
    playWhenReady && (playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_READY)

/** Called on the service's player/application looper, without suspending between commands. */
internal fun startSelectedMediaItems(
    player: Player,
    request: PlaybackQueueRequestStore.Request,
    prepareBeforePlay: Boolean,
) {
    // A worker can finish after a newer tap. Publish its pre-shuffle order only
    // once this request has been consumed by the service, not while building it.
    QueueShuffle.commitStartingOrder(request.originalOrder)
    player.setMediaItems(request.items, request.startIndex, request.positionMs)
    if (request.prepareOnly) {
        player.prepare()
    } else if (prepareBeforePlay) {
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
