package moe.susil.sonora.data.recognition

import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import moe.susil.sonora.data.listentogether.ListenTogether

/**
 * Pause only a standalone local session that was already playing. A remote
 * cast or a party's shared transport belongs to its own controller. If the
 * user changes the track or resumes through another control, never override it.
 */
internal class RecognitionPlaybackLease private constructor(
    private val controller: MediaController,
    private val mediaId: String,
    private val index: Int,
) : Player.Listener {
    private var valid = true
    private var released = false

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        valid = false
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady) valid = false
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) valid = false
    }

    fun release() {
        if (released) return
        released = true
        runCatching {
            controller.removeListener(this)
            if (valid && !ListenTogether.state.value.inParty &&
                controller.deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_LOCAL &&
                controller.currentMediaItem?.mediaId == mediaId &&
                controller.currentMediaItemIndex == index && !controller.playWhenReady &&
                controller.isCommandAvailable(Player.COMMAND_PLAY_PAUSE)
            ) {
                controller.play()
            }
        }
    }

    companion object {
        fun acquire(controller: MediaController?): RecognitionPlaybackLease? {
            val c = controller ?: return null
            if (ListenTogether.state.value.inParty ||
                c.deviceInfo.playbackType != DeviceInfo.PLAYBACK_TYPE_LOCAL ||
                !c.isPlaying || !c.isCommandAvailable(Player.COMMAND_PLAY_PAUSE)
            ) return null
            val id = c.currentMediaItem?.mediaId ?: return null
            val lease = RecognitionPlaybackLease(c, id, c.currentMediaItemIndex)
            c.addListener(lease)
            return try {
                c.pause()
                lease
            } catch (_: Exception) {
                c.removeListener(lease)
                null
            }
        }
    }
}
