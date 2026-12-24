package moe.susil.sonora.playback

import androidx.media3.common.Player
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

/** A slower timer is safe only while playback has no work with audio timing. */
internal fun canSlowIdlePlaybackPolling(
    isPlaying: Boolean,
    playRequested: Boolean,
    timeSensitiveWork: Boolean,
): Boolean = !isPlaying && !playRequested && !timeSensitiveWork

/** Coalesce wakeups so repeated player events cannot accumulate deferred work. */
internal class IdlePollingWakeup {
    private val signals = Channel<Unit>(Channel.CONFLATED)

    fun signal() {
        signals.trySend(Unit)
    }

    suspend fun await(timeoutMs: Long): Boolean =
        withTimeoutOrNull(timeoutMs) {
            signals.receive()
            true
        } ?: false
}

/** Events that can change a paused planner's work or playback intent. */
internal fun Player.Events.wakeIdlePlaybackPolling(): Boolean =
    contains(Player.EVENT_IS_PLAYING_CHANGED) ||
        contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) ||
        contains(Player.EVENT_PLAYBACK_STATE_CHANGED) ||
        contains(Player.EVENT_TIMELINE_CHANGED) ||
        contains(Player.EVENT_MEDIA_ITEM_TRANSITION) ||
        contains(Player.EVENT_POSITION_DISCONTINUITY) ||
        contains(Player.EVENT_REPEAT_MODE_CHANGED) ||
        contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)
