package moe.susil.sonora.ui.canvas

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.DebugLog
import moe.susil.sonora.data.settings.AppSettings

internal sealed interface PlaylistPosterPreview {
    val bitmap: Bitmap?

    data class Loading(override val bitmap: Bitmap? = null) : PlaylistPosterPreview
    data class Ready(override val bitmap: Bitmap, val shownTracks: Int, val requestedTracks: Int) : PlaylistPosterPreview
    data class Failed(override val bitmap: Bitmap?) : PlaylistPosterPreview
}

class PlaylistPosterViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val exportMutex = Mutex()

    private val _config = MutableStateFlow(
        PlaylistPosterConfig.fromJson(AppSettings.sonoraCanvasConfigJson.value),
    )
    val config: StateFlow<PlaylistPosterConfig> = _config.asStateFlow()

    private val _preview = MutableStateFlow<PlaylistPosterPreview>(PlaylistPosterPreview.Loading())
    internal val preview: StateFlow<PlaylistPosterPreview> = _preview.asStateFlow()

    private val _palette = MutableStateFlow(
        buildPosterPalette(
            extracted = extractArtworkColors(null),
            style = _config.value.style,
            colorMode = _config.value.colorMode,
            appDarkTheme = true,
            customColorArgb = _config.value.customColorArgb,
        ),
    )
    val palette: StateFlow<PlaylistPosterPalette> = _palette.asStateFlow()

    private val _extractedColors = MutableStateFlow(extractArtworkColors(null))
    val extractedColors: StateFlow<ExtractedArtworkColors> = _extractedColors.asStateFlow()

    private val _selectedTrackKeys = MutableStateFlow<List<String>?>(null)
    val selectedTrackKeys: StateFlow<List<String>?> = _selectedTrackKeys.asStateFlow()

    private val _isLoadingArtwork = MutableStateFlow(false)
    val isLoadingArtwork: StateFlow<Boolean> = _isLoadingArtwork.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private val _savedToGallery = MutableStateFlow(false)
    val savedToGallery: StateFlow<Boolean> = _savedToGallery.asStateFlow()

    private val _maxFittingTracks = MutableStateFlow(PlaylistPosterRatio.PORTRAIT.maxAutoTracks)
    val maxFittingTracks: StateFlow<Int> = _maxFittingTracks.asStateFlow()

    private val _shareAvailability = MutableStateFlow<ShareLinkAvailability>(
        ShareLinkAvailability.Unavailable(QrUnavailableReason.NO_LINK),
    )
    val shareAvailability: StateFlow<ShareLinkAvailability> = _shareAvailability.asStateFlow()

    private var boundBrowseId: String? = null
    private var currentData: PlaylistPosterData? = null
    private var currentAppDarkTheme: Boolean = true
    private var artworkCache: Map<String, Bitmap?> = emptyMap()
    private var loadedArtSignature: String? = null
    private var artworkJob: Job? = null
    private var previewJob: Job? = null

    fun bind(data: PlaylistPosterData, appDarkTheme: Boolean) {
        val isNewPlaylist = boundBrowseId != data.browseId
        boundBrowseId = data.browseId
        currentData = data
        currentAppDarkTheme = appDarkTheme

        if (isNewPlaylist) {
            _preview.value = PlaylistPosterPreview.Loading()
            _selectedTrackKeys.value = null
            if (_config.value.trackCountMode == PosterTrackCountMode.CUSTOM) {
                _config.value = _config.value.copy(trackCountMode = PosterTrackCountMode.AUTO)
            }
            _savedToGallery.value = false
            artworkCache = emptyMap()
            loadedArtSignature = null
        }

        val availability = ShareableLinkResolver.resolve(data.browseId, data.subtitle)
        _shareAvailability.value = availability
        if (availability !is ShareLinkAvailability.Available && _config.value.visibility.showQrCode) {
            updateConfig(debounceMs = 0L) {
                it.copy(visibility = it.visibility.copy(showQrCode = false))
            }
        }

        scheduleArtworkLoad(data)
        schedulePreviewRender(debounceMs = 0L)
    }

    fun updateAppTheme(appDarkTheme: Boolean) {
        if (currentAppDarkTheme == appDarkTheme) return
        currentAppDarkTheme = appDarkTheme
        schedulePreviewRender(debounceMs = 0L)
    }

    fun updateConfig(debounceMs: Long = 0L, persist: Boolean = true, transform: (PlaylistPosterConfig) -> PlaylistPosterConfig) {
        val updated = transform(_config.value).validated()
        if (updated == _config.value) {
            if (persist) AppSettings.setSonoraCanvasConfigJson(updated.toJson())
            return
        }
        _config.value = updated
        _savedToGallery.value = false
        if (persist) AppSettings.setSonoraCanvasConfigJson(updated.toJson())
        schedulePreviewRender(debounceMs = debounceMs)
    }

    fun toggleTrackSelection(key: String) {
        val data = currentData ?: return
        val current = effectiveTrackKeys(data)
        val next = if (key in current) current - key else current + key
        setCustomTrackSelection(next)
    }

    private fun effectiveTrackKeys(data: PlaylistPosterData): List<String> {
        val mode = _config.value.trackCountMode
        if (mode == PosterTrackCountMode.CUSTOM) _selectedTrackKeys.value?.let { return it }
        val count = mode.fixedCount ?: minOf(maxFittingTracks.value, _config.value.ratio.maxAutoTracks)
        return data.trackEntries.take(count).map { it.key }
    }

    fun keepFittingTracks() {
        val data = currentData ?: return
        val ready = _preview.value as? PlaylistPosterPreview.Ready ?: return
        setCustomTrackSelection(effectiveTrackKeys(data).take(ready.shownTracks))
    }

    fun selectFirstTracks(count: Int) {
        val data = currentData ?: return
        val keys = data.trackEntries.take(count.coerceAtLeast(0)).map { it.key }
        setCustomTrackSelection(keys)
    }

    fun clearTrackSelection() {
        setCustomTrackSelection(emptyList())
    }

    private fun setCustomTrackSelection(keys: List<String>) {
        if (_selectedTrackKeys.value == keys && _config.value.trackCountMode == PosterTrackCountMode.CUSTOM) return
        _selectedTrackKeys.value = keys
        if (_config.value.trackCountMode != PosterTrackCountMode.CUSTOM) {
            updateConfig(debounceMs = 0L) { it.copy(trackCountMode = PosterTrackCountMode.CUSTOM) }
        } else {
            _savedToGallery.value = false
            schedulePreviewRender(debounceMs = 0L)
        }
    }

    fun restoreOriginalTrackOrder() {
        _selectedTrackKeys.value = null
        if (_config.value.trackCountMode == PosterTrackCountMode.AUTO) {
            _savedToGallery.value = false
            schedulePreviewRender(debounceMs = 0L)
        } else {
            updateConfig(debounceMs = 0L) { it.copy(trackCountMode = PosterTrackCountMode.AUTO) }
        }
    }

    fun moveSelectedTrack(fromIndex: Int, toIndex: Int) {
        val data = currentData ?: return
        val current = effectiveTrackKeys(data).toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        setCustomTrackSelection(current)
    }

    fun resetToDefaults() {
        _selectedTrackKeys.value = null
        val fresh = PlaylistPosterConfig()
        _config.value = fresh
        _savedToGallery.value = false
        AppSettings.setSonoraCanvasConfigJson(fresh.toJson())
        schedulePreviewRender(debounceMs = 0L)
    }

    fun markSavedToGallery() {
        _savedToGallery.value = true
    }

    fun retryPreview() {
        schedulePreviewRender(debounceMs = 0L)
    }

    suspend fun exportFullResolutionBitmap(): Bitmap? = exportMutex.withLock {
        val data = currentData ?: return@withLock null
        val ready = _preview.value as? PlaylistPosterPreview.Ready ?: return@withLock null
        if (ready.requestedTracks > ready.shownTracks) return@withLock null
        val cfg = _config.value
        val tracks = resolveSelectedTracks(data, cfg)
        val appDarkTheme = currentAppDarkTheme
        val shareUrl = (_shareAvailability.value as? ShareLinkAvailability.Available)?.url
        _isExporting.value = true
        try {
            artworkJob?.join()
            val candidates = (cfg.artworkCandidates(tracks) + data.tracks.take(4)).distinctBy { it.thumbnailUrl }
            val urls = data.collectArtUrls(candidates).toSet()
            var exportArt = artworkCache.filterKeys { it in urls }
            if (urls.any { exportArt[it] == null }) {
                val extra = PlaylistArtworkLoader.loadArtworks(appContext, data.coverUrl, candidates)
                exportArt = exportArt + extra
            }
            val coverBmp = PlaylistArtworkLoader.resolveOrBuildCover(data.coverUrl, data.tracks, exportArt)
            val extracted = withContext(Dispatchers.Default) { extractArtworkColors(coverBmp) }
            val posterPalette = buildPosterPalette(
                extracted = extracted,
                style = cfg.style,
                colorMode = cfg.colorMode,
                appDarkTheme = appDarkTheme,
                customColorArgb = cfg.customColorArgb,
            )
            withContext(Dispatchers.Default) {
                val (bitmap, plan) = PlaylistPosterRenderer.render(
                    context = appContext,
                    data = data,
                    config = cfg,
                    selectedTracks = tracks,
                    artworks = exportArt,
                    palette = posterPalette,
                    shareUrl = shareUrl,
                    scale = 1f,
                )
                if (requestedTrackCount(cfg, tracks.size, plan.placedTracks.size) > plan.placedTracks.size) {
                    bitmap.recycle()
                    null
                } else bitmap
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        } finally {
            _isExporting.value = false
        }
    }

    private fun resolveSelectedTracks(data: PlaylistPosterData, cfg: PlaylistPosterConfig): List<Song> {
        val entries = data.trackEntries
        val keys = _selectedTrackKeys.value
        return if (cfg.trackCountMode == PosterTrackCountMode.CUSTOM && keys != null) {
            val byKey = entries.associateBy { it.key }
            keys.mapNotNull { byKey[it]?.song }
        } else {
            data.tracks
        }
    }

    private fun scheduleArtworkLoad(data: PlaylistPosterData) {
        val signature = "${data.browseId}|${data.coverUrl}|${data.tracks.take(16).joinToString(",") { it.thumbnailUrl.orEmpty() }}"
        if (signature == loadedArtSignature && artworkCache.isNotEmpty()) return
        loadedArtSignature = signature
        artworkJob?.cancel()
        artworkJob = viewModelScope.launch {
            _isLoadingArtwork.value = true
            try {
                val tracksForArt = data.tracks.take(16)
                val loaded = PlaylistArtworkLoader.loadArtworks(appContext, data.coverUrl, tracksForArt)
                ensureActive()
                artworkCache = loaded
            } finally {
                _isLoadingArtwork.value = false
            }
            schedulePreviewRender(debounceMs = 0L)
        }
    }

    private fun schedulePreviewRender(debounceMs: Long) {
        val data = currentData ?: return
        previewJob?.cancel()
        val previous = _preview.value.bitmap
        _preview.value = PlaylistPosterPreview.Loading(previous)
        previewJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            try {
                val cfg = _config.value
                val tracks = resolveSelectedTracks(data, cfg)
                val candidates = cfg.artworkCandidates(tracks) + data.tracks.take(4)
                val missing = candidates.filter { t ->
                    val u = t.thumbnailUrl
                    !u.isNullOrBlank() && u !in artworkCache
                }
                // Render an initial preview while the artwork job fetches the same thumbnails.
                if (missing.isNotEmpty() && !_isLoadingArtwork.value) {
                    val extra = PlaylistArtworkLoader.loadArtworks(appContext, null, missing)
                    ensureActive()
                    artworkCache = artworkCache + extra
                }
                // Drop artwork for old selections; the loader's bounded LRU
                // handles any subsequent reuse.
                val urls = data.collectArtUrls(candidates).toSet()
                if (!_isLoadingArtwork.value) {
                    artworkCache = artworkCache.filterKeys { it in urls }
                }

                val renderArt = artworkCache
                val coverBmp = PlaylistArtworkLoader.resolveOrBuildCover(data.coverUrl, data.tracks, renderArt)
                val extracted = withContext(Dispatchers.Default) { extractArtworkColors(coverBmp) }
                val posterPalette = buildPosterPalette(
                    extracted = extracted,
                    style = cfg.style,
                    colorMode = cfg.colorMode,
                    appDarkTheme = currentAppDarkTheme,
                    customColorArgb = cfg.customColorArgb,
                )
                _extractedColors.value = extracted
                _palette.value = posterPalette

                val shareUrl = (_shareAvailability.value as? ShareLinkAvailability.Available)?.url
                val (bmp, plan) = withContext(Dispatchers.Default) {
                    PlaylistPosterRenderer.render(
                        context = appContext,
                        data = data,
                        config = cfg,
                        selectedTracks = tracks,
                        artworks = renderArt,
                        palette = posterPalette,
                        shareUrl = shareUrl,
                        scale = cfg.ratio.previewScale(),
                    )
                }
                _maxFittingTracks.value = if (tracks.isEmpty()) withContext(Dispatchers.Default) {
                    PlaylistPosterRenderer.trackCapacity(appContext, data, cfg, shareUrl)
                } else plan.maxFittingTracks
                _preview.value = PlaylistPosterPreview.Ready(
                    bmp, plan.placedTracks.size, requestedTrackCount(cfg, tracks.size, plan.placedTracks.size),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                ensureActive()
                DebugLog.w("SonoraCanvas", "Could not render the playlist preview", error)
                _preview.value = PlaylistPosterPreview.Failed(previous)
            }
        }
    }

    override fun onCleared() {
        artworkJob?.cancel()
        previewJob?.cancel()
        PlaylistPosterExportManager.cleanupTempFiles(appContext)
        super.onCleared()
    }
}

internal fun requestedTrackCount(config: PlaylistPosterConfig, availableTracks: Int, shownTracks: Int): Int =
    if (!config.visibility.showTracklist) 0 else when (config.trackCountMode) {
        PosterTrackCountMode.AUTO -> shownTracks
        PosterTrackCountMode.CUSTOM -> availableTracks
        else -> minOf(config.trackCountMode.fixedCount ?: availableTracks, availableTracks)
    }
