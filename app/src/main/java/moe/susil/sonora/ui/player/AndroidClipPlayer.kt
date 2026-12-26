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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.Call
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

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
    private var released = false
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private class Prefetch {
        private val cancelled = AtomicBoolean(false)
        private val calls = ConcurrentHashMap.newKeySet<Call>()
        @Volatile var writer: CacheWriter? = null
        var job: Job? = null
        val callFactory = Call.Factory { request ->
            Http.client.newCall(request).also { call ->
                calls.add(call)
                if (cancelled.get()) call.cancel()
            }
        }
        fun set(cacheWriter: CacheWriter) {
            writer = cacheWriter
            if (cancelled.get()) cacheWriter.cancel()
        }
        fun cancel() {
            cancelled.set(true)
            writer?.cancel()
            calls.forEach { it.cancel() }
            job?.cancel()
        }
    }
    private val prefetches = mutableMapOf<String, Prefetch>()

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

    @Synchronized
    override fun prefetch(url: String) {
        if (released || url.startsWith("file:") || url in prefetches || prefetches.size >= 1) return
        val task = Prefetch()
        prefetches[url] = task
        task.job = prefetchScope.launch {
            try {
                val source = CanvasCache.dataSourceFactory(OkHttpDataSource.Factory(task.callFactory)).createDataSource() as CacheDataSource
                val cacheWriter = CacheWriter(source, DataSpec(Uri.parse(url)), null, null)
                task.set(cacheWriter)
                cacheWriter.cache()
            } catch (_: java.io.IOException) {
                // Cancelled or unreachable preview; playback can still try normally.
            } finally {
                synchronized(this@AndroidClipPlayer) {
                    if (prefetches[url] === task) prefetches.remove(url)
                }
            }
        }
    }

    @Synchronized
    override fun retainPrefetch(urls: Set<String>) {
        prefetches.keys.filter { it !in urls }.forEach { prefetches.remove(it)?.cancel() }
    }

    override fun ready(url: String) {
        if (url == standbyUrl) return
        standbyUrl = url
        standby.playWhenReady = false
        standby.load(url)
    }

    override fun play(url: String) {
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

    override val ended: Boolean
        get() = player.playbackState == Player.STATE_ENDED

    override val failed: Boolean
        get() = player.playerError != null

    override val activelyPlaying: Boolean
        get() = player.isPlaying

    @Synchronized
    override fun release() {
        if (released) return
        released = true
        prefetches.values.forEach { it.cancel() }
        prefetches.clear()
        prefetchScope.cancel()
        player.release()
        standby.release()
    }
}
