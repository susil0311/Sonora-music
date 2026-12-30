// frees ui caches and asks active backend packs to release idle memory when hidden or low on ram

package moe.susil.sonora.utils

import android.content.ComponentCallbacks2
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import coil3.SingletonImageLoader
import moe.susil.sonora.backend.CanvasBackend
import moe.susil.sonora.backend.CatalogBackend
import moe.susil.sonora.backend.ServiceIntegrationBackend
import moe.susil.sonora.lyrics.LyricsUtils
import moe.susil.sonora.ui.component.BlurEffectCache
import moe.susil.sonora.ui.component.GlFallbackEngine
import moe.susil.sonora.ui.player.video.YouTubeVideoSessions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object AppMemory {
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(Int) -> Unit>()

    fun register(listener: (Int) -> Unit): () -> Unit {
        listeners.add(listener)
        return { listeners.remove(listener) }
    }

    @Suppress("DEPRECATION")
    fun onTrimMemory(context: Context, level: Int, scope: CoroutineScope) {
        val imageCache = SingletonImageLoader.get(context).memoryCache
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> {
                imageCache?.clear()
                GlFallbackEngine.trimMemory(releasePrograms = true)
                releaseHiddenUi(scope)
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                // keep a quarter of recent thumbnails warm so quick app switches avoid re-decoding visible grids
                imageCache?.trimToSize(imageCache.size / 4)
                GlFallbackEngine.trimMemory(releasePrograms = false)
                releaseHiddenUi(scope)
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                imageCache?.trimToSize(imageCache.size / 2)
                LyricsUtils.releaseKuromoji()
                scope.launch(Dispatchers.IO) {
                    runCatching { SQLiteDatabase.releaseMemory() }
                }
            }
        }
        listeners.forEach { runCatching { it(level) } }
    }

    fun onWindowHidden(context: Context, scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) { ShaderKeep.save(context) }
        val imageCache = SingletonImageLoader.get(context).memoryCache
        imageCache?.trimToSize(imageCache.size / 2)
        releaseHiddenUi(scope)
        listeners.forEach { runCatching { it(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) } }
    }

    // the engines and caches only the visible ui needs, freed once nothing is on screen
    private fun releaseHiddenUi(scope: CoroutineScope) {
        BlurEffectCache.clear()
        moe.susil.sonora.ui.component.GlassState.discardAll()
        moe.susil.sonora.ui.component.ModuleGlassShaderCache.clear()
        moe.susil.sonora.ui.player.styles.SurfaceSession.trimMemory()
        GlFallbackEngine.trimMemory(releasePrograms = false)
        YouTubeVideoSessions.releaseIdle()
        LyricsUtils.releaseKuromoji()
        ArtistPageCache.clear()
        ArtistImageResolver.clearCache()
        SongVersions.trimMemory()
        moe.susil.sonora.ui.player.info.SongAboutLoader.trimMemory()
        CanvasBackend.trimMemory()
        ServiceIntegrationBackend.trimMemory()
        moe.susil.sonora.playback.YouTubePlayReporter.trimMemory()
        moe.susil.sonora.ui.player.CanvasLookupStore.trimMemory()
        PlaybackLogManager.trimMemory()
        com.music.shazamkit.Shazam.clearCache()
        scope.launch(Dispatchers.Main) {
            CatalogBackend.releaseWebViews()
            moe.susil.sonora.modules.pack.MochyPackManager.releaseOfficialPackWebViews()
        }
        scope.launch(Dispatchers.IO) {
            // closing idle tls sockets writes close_notify; keep socket/http teardown off the main thread
            runCatching { CatalogBackend.trimMemory() }
            runCatching { moe.susil.sonora.modules.pack.MochyPackManager.trimOfficialPackCaches() }
            runCatching { AppProxy.connectionPool.evictAll() }
            runCatching { moe.susil.sonora.modules.security.ModuleUrlGuard.trimMemory() }
            runCatching { moe.susil.sonora.modules.pack.sandbox.PackSandbox.unbindIfIdle() }
            runCatching { SQLiteDatabase.releaseMemory() }
        }
    }
}
