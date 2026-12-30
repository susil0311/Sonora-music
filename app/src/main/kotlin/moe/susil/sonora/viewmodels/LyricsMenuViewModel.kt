// LyricsMenuViewModel.kt

package moe.susil.sonora.viewmodels

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import moe.susil.sonora.db.MusicDatabase
import moe.susil.sonora.db.entities.LyricsEntity
import moe.susil.sonora.db.entities.Song
import moe.susil.sonora.lyrics.LyricsHelper
import moe.susil.sonora.lyrics.LyricsProviderRegistry
import moe.susil.sonora.lyrics.LyricsResult
import moe.susil.sonora.lyrics.LyricsWithProvider
import moe.susil.sonora.models.MediaMetadata
import moe.susil.sonora.utils.NetworkConnectivityObserver
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

@HiltViewModel
class LyricsMenuViewModel
@Inject
constructor(
    private val lyricsHelper: LyricsHelper,
    val database: MusicDatabase,
    private val networkConnectivity: NetworkConnectivityObserver,
) : ViewModel() {
    private var job: Job? = null
    val results = MutableStateFlow(emptyList<LyricsResult>())
    val isLoading = MutableStateFlow(false)

    private val _isNetworkAvailable = MutableStateFlow(false)
    val isNetworkAvailable: StateFlow<Boolean> = _isNetworkAvailable.asStateFlow()

    private val _currentSong = mutableStateOf<Song?>(null)
    val currentSong: State<Song?> = _currentSong

    init {
        viewModelScope.launch {
            networkConnectivity.networkStatus.collect { isConnected ->
                _isNetworkAvailable.value = isConnected
            }
        }

        _isNetworkAvailable.value = try {
            networkConnectivity.isCurrentlyConnected()
        } catch (e: Exception) {
            true
        }
    }

    fun setCurrentSong(song: Song) {
        _currentSong.value = song
    }

    fun search(
        mediaId: String,
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
    ) {
        isLoading.value = true
        results.value = emptyList()
        job?.cancel()
        job =
            viewModelScope.launch(Dispatchers.IO) {
                lyricsHelper.getAllLyrics(mediaId, title, artist, duration, album) { result ->
                    results.update {
                        it + result
                    }
                }
                isLoading.value = false
            }
    }

    fun cancelSearch() {
        job?.cancel()
        job = null
    }

    fun refetchLyrics(
        mediaMetadata: MediaMetadata,
        @Suppress("UNUSED_PARAMETER") lyricsEntity: LyricsEntity?,
    ) {
        // off the main thread, this used to block on a full provider lookup inside a database transaction and kept the old row deleted with no lyrics on screen until it finished
        viewModelScope.launch(Dispatchers.IO) {
            // force refresh or the helper's in memory cache hands back the exact result being replaced and the refetch becomes a no op
            val lyricsWithProvider = lyricsHelper.getLyrics(mediaMetadata, forceRefresh = true)
            // offline or packs not ready yet: a refetch must not replace existing lyrics with a transient miss
            if (!moe.susil.sonora.lyrics.LyricsHelper.shouldCache(lyricsWithProvider)) return@launch
            database.query {
                upsert(LyricsEntity.fromLookup(mediaMetadata.id, lyricsWithProvider.lyrics, lyricsWithProvider.provider))
            }
        }
    }

    /** What one lyrics source has for the current song, as shown in the source picker. */
    sealed interface SourceState {
        data object Checking : SourceState
        data object Off : SourceState
        data object Unavailable : SourceState
        data class Available(val candidate: LyricsHelper.ProviderCandidate) : SourceState
    }

    private val _sources = MutableStateFlow<Map<String, SourceState>>(emptyMap())
    val sources: StateFlow<Map<String, SourceState>> = _sources.asStateFlow()
    private var sourcesJob: Job? = null
    private var sourcesFor: String? = null

    // probes enabled, non-paused sources with bounded concurrency and reuses any already-cached Room lyrics so opening the picker doesn't flood volunteer servers
    fun checkSources(mediaMetadata: MediaMetadata) {
        if (sourcesFor == mediaMetadata.id && _sources.value.isNotEmpty()) return
        sourcesJob?.cancel()
        sourcesFor = mediaMetadata.id
        val activeProviders = LyricsProviderRegistry.providerNames
        _sources.value = activeProviders.associateWith { name ->
            if (moe.susil.sonora.modules.graph.AppRoutes.isPaused(moe.susil.sonora.modules.graph.Slot.Lyrics, name)) {
                SourceState.Off
            } else {
                SourceState.Checking
            }
        }
        sourcesJob = viewModelScope.launch(Dispatchers.IO) {
            val existing = runCatching { database.lyrics(mediaMetadata.id).first() }.getOrNull()
                ?.takeIf {
                    it.lyrics.isNotBlank() &&
                        it.lyrics != LyricsEntity.LYRICS_NOT_FOUND &&
                        it.provider != "Unknown" &&
                        it.provider != USER_EDITED &&
                        it.provider != moe.susil.sonora.lyrics.EmbeddedLyrics.Provider
                }
            val providers = lyricsHelper.orderedProviders()
            val regular = providers.filterNot { LyricsProviderRegistry.isLastResort(it.name) }
            val lastResort = providers.filter { LyricsProviderRegistry.isLastResort(it.name) }
            val gate = kotlinx.coroutines.sync.Semaphore(permits = 2)
            // mark any providers outside orderedProviders (e.g. paused in App Manager) as Off without making network calls
            val listed = providers.map { it.name }.toSet()
            for (name in activeProviders) {
                if (name !in listed) _sources.update { it + (name to SourceState.Off) }
            }
            val probeList = regular + lastResort
            probeList.forEachIndexed { order, provider ->
                if (existing != null && existing.provider == provider.name) {
                    val cachedCandidate = LyricsHelper.ProviderCandidate(
                        providerName = provider.name,
                        lyrics = existing.lyrics,
                        order = order,
                        sync = moe.susil.sonora.lyrics.LyricsUtils.syncKind(existing.lyrics),
                        script = moe.susil.sonora.lyrics.LyricsUtils.lyricsScript(existing.lyrics),
                        language = moe.susil.sonora.lyrics.LyricsUtils.latinLanguage(existing.lyrics),
                        hasDuet = moe.susil.sonora.lyrics.LyricsUtils.hasDistinctVoices(existing.lyrics),
                        hasBackground = moe.susil.sonora.lyrics.LyricsUtils.hasBackgroundVocals(existing.lyrics),
                    )
                    _sources.update { it + (provider.name to SourceState.Available(cachedCandidate)) }
                    return@forEachIndexed
                }
                launch {
                    val state = if (!lyricsHelper.isProviderEnabled(provider)) {
                        SourceState.Off
                    } else {
                        gate.withPermit {
                            lyricsHelper.fetchCandidate(mediaMetadata, provider, order)
                                ?.let { SourceState.Available(it) }
                                ?: SourceState.Unavailable
                        }
                    }
                    _sources.update { it + (provider.name to state) }
                }
            }
        }
    }

    /** Applies a source's already-fetched lyrics to the song straight away. */
    fun useSource(mediaMetadata: MediaMetadata, candidate: LyricsHelper.ProviderCandidate) {
        val choice = LyricsWithProvider(candidate.lyrics, candidate.providerName)
        lyricsHelper.rememberChoice(mediaMetadata.id, choice)
        viewModelScope.launch(Dispatchers.IO) {
            database.query {
                upsert(LyricsEntity(mediaMetadata.id, choice.lyrics, choice.provider))
            }
        }
    }

    // stores hand edited lyrics for a song, saved unnder the user edited provider name so the edit is recognisable later and a refetch doesn't silently overwrite something the user typed
    fun saveLyrics(songId: String, lyrics: String) {
        viewModelScope.launch(Dispatchers.IO) {
            database.query {
                upsert(LyricsEntity(id = songId, lyrics = lyrics, provider = USER_EDITED))
            }
        }
    }

    companion object {
        const val USER_EDITED = "UserEdited"
    }
}
