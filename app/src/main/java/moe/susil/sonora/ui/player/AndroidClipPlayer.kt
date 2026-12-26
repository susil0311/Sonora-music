package moe.susil.sonora.ui.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import moe.susil.sonora.data.Http
import moe.susil.sonora.data.canvas.CanvasCache
import moe.susil.sonora.ui.screens.ClipPlayer

/**
 * Dual-ExoPlayer for Preview's 30-second audio clips, completely isolated from
 * Sonora's main queue and listening history. Takes audio focus when active and
 * keeps the next page's clip pre-loaded on a standby player for instant swipes.
 */
@OptIn(UnstableApi::class)
class AndroidClipPlayer(context: Context) : ClipPlayer {
    private val context = context.applicationContext
    private var player = newPlayer()
    private var standby = newPlayer()
    private var standbyUrl: String? = null
    private var muted = false

    private fun newPlayer() = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(CanvasCache.dataSourceFactory(OkHttpDataSource.Factory(Http.client))))
        .build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
        }

    private fun ExoPlayer.load(url: String) {
        val item = MediaItem.fromUri(url)
        if (url.startsWith("file:")) {
            setMediaSource(ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context)).createMediaSource(item))
        } else {
            setMediaItem(item)
        }
        prepare()
    }

    // Main-thread ownership. Only the previous and second-next clips are speculative.
    private val workers = java.util.concurrent.Executors.newFixedThreadPool(2)
    private val pending = mutableMapOf<String, Pair<CacheWriter, java.util.concurrent.Future<*>>>()

    private fun cancelPrefetch() {
        pending.values.forEach { (writer, task) ->
            writer.cancel()
            task.cancel(true)
        }
        pending.clear()
    }

    override fun prefetch(url: String) {
        if (url.startsWith("file:") || url in pending || workers.isShutdown) return
        val source = CanvasCache.dataSourceFactory(OkHttpDataSource.Factory(Http.client))
            .createDataSource() as CacheDataSource
        val writer = CacheWriter(source, DataSpec(Uri.parse(url)), null, null)
        pending[url] = writer to workers.submit {
            try {
                writer.cache()
            } catch (_: java.io.IOException) {
                // Speculative reads are optional. The active deck retries on demand.
            }
        }
    }

    override fun ready(url: String) {
        if (url == standbyUrl) return
        standbyUrl = url
        standby.playWhenReady = false
        standby.load(url)
    }

    override fun play(url: String) {
        cancelPrefetch()
        if (url == standbyUrl) {
            player.stop()
            player.clearMediaItems()
            player = standby.also { standby = player }
            standbyUrl = null
            player.seekTo(0)
        } else {
            player.load(url)
        }
        player.volume = if (muted) 0f else 1f
        player.playWhenReady = true
    }

    override fun setPaused(paused: Boolean) {
        player.playWhenReady = !paused
    }

    override fun setMuted(muted: Boolean) {
        this.muted = muted
        player.volume = if (muted) 0f else 1f
    }

    override val positionMs: Long
        get() = if (player.isPlaying || player.currentPosition > 0) player.currentPosition else -1L

    override val failed: Boolean get() = player.playerError != null

    override val ended: Boolean
        get() = player.playbackState == Player.STATE_ENDED || player.playerError != null

    override fun release() {
        cancelPrefetch()
        workers.shutdownNow()
        player.release()
        standby.release()
    }
}
