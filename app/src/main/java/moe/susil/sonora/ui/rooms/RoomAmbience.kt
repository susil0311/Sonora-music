package moe.susil.sonora.ui.rooms

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.annotation.RawRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

internal const val MAX_ROOM_VOLUME = 0.35f

internal fun shouldPlayRoomAmbience(
    enabled: Boolean,
    roomVisible: Boolean,
    musicPlaying: Boolean,
    exclusiveOutput: Boolean,
    inParty: Boolean,
    volume: Float,
): Boolean = enabled && roomVisible && musicPlaying && !exclusiveOutput && !inParty &&
    volume.isFinite() && volume > 0f

internal fun roomVolume(value: Float): Float =
    if (value.isFinite()) value.coerceIn(0f, MAX_ROOM_VOLUME) else 0f

/**
 * A local, silent-by-default overlay, not a second music session. The main
 * playback service owns audio focus, the queue, and all transport controls.
 * The overlay follows the room's lifecycle and never acquires audio focus.
 */
private class RoomAmbienceSession(private val context: Context) {
    private var player: MediaPlayer? = null
    private var prepared = false
    private var volume = 0f

    fun updateVolume(value: Float) {
        volume = roomVolume(value)
        if (prepared) runCatching { player?.setVolume(volume, volume) }
    }

    fun start(@RawRes sound: Int, onError: () -> Unit) {
        if (player != null) return
        val media = try {
            MediaPlayer()
        } catch (_: Exception) {
            onError()
            return
        }
        player = media
        try {
            media.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            requireNotNull(context.resources.openRawResourceFd(sound)).use { asset ->
                media.setDataSource(asset.fileDescriptor, asset.startOffset, asset.length)
            }
            media.isLooping = true
            media.setOnPreparedListener {
                if (player !== media) return@setOnPreparedListener
                prepared = true
                try {
                    media.setVolume(volume, volume)
                    media.start()
                } catch (_: Exception) {
                    stop()
                    onError()
                }
            }
            media.setOnErrorListener { _, _, _ ->
                if (player === media) {
                    stop()
                    onError()
                }
                true
            }
            media.prepareAsync()
        } catch (_: Exception) {
            stop()
            onError()
        }
    }

    fun stop() {
        val previous = player
        player = null
        prepared = false
        runCatching { previous?.release() }
    }
}

@Composable
internal fun RoomAmbienceEffect(@RawRes sound: Int, active: Boolean, volume: Float, onError: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val errorCallback = rememberUpdatedState(onError)
    val latestVolume = rememberUpdatedState(volume)
    val session = remember(context) { RoomAmbienceSession(context) }
    SideEffect { session.updateVolume(volume) }
    DisposableEffect(session, sound, active, lifecycle) {
        fun reconcile() {
            if (active && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                session.updateVolume(latestVolume.value)
                session.start(sound) { errorCallback.value() }
            } else {
                session.stop()
            }
        }
        val observer = LifecycleEventObserver { _, _ -> reconcile() }
        lifecycle.addObserver(observer)
        reconcile()
        onDispose {
            lifecycle.removeObserver(observer)
            session.stop()
        }
    }
}
