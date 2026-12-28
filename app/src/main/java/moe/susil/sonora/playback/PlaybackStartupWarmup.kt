package moe.susil.sonora.playback

import moe.susil.sonora.data.innertube.StreamResolver
import moe.susil.sonora.data.listentogether.ListenTogether
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.isUnresolvedSpotify
import moe.susil.sonora.data.sources.SourceResolver
import moe.susil.sonora.playback.cast.CastController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Overlap one selected track's URL resolution with queue construction.
 * The service is still authoritative: this neither plays nor changes a queue.
 */
internal object PlaybackStartupWarmup {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pendingToken: String? = null
    private var mediaId: String? = null
    private var job: Job? = null

    @Synchronized
    fun start(token: String, song: Song?) {
        if (song != null && !song.isUnresolvedSpotify && mediaId == song.videoId && job?.isActive == true) {
            pendingToken = token
            return
        }
        cancel()
        if (song == null || song.isUnresolvedSpotify) return
        pendingToken = token
        mediaId = song.videoId
        job = scope.launch {
            try {
                // Respect source preference, files and remote playback.
                // A fully cached song does not need any network request.
                if (ListenTogether.state.value.inParty || CastController.state.value.casting ||
                    DirectSourceGate.isActive() || SourceResolver.canSubstituteForYouTube() ||
                    AudioCache.isOffline()
                ) return@launch
                val item = song.toMediaItem()
                val uri = item.localConfiguration?.uri ?: return@launch
                if (uri.scheme != "sonora" || uri.authority != "watch" ||
                    uri.getQueryParameter("v") != song.videoId ||
                    MusicOnlyPlayback.wants(item) || AudioCache.isFullyCached(uri)
                ) return@launch
                // Share the exact playback resolve. Never wait on this job from
                // the controller; if it fails, normal playback handles the error.
                withTimeoutOrNull(15_000L) {
                    // Under pressure still overlap the selected track, but keep normal network pacing.
                    if (moe.susil.sonora.data.settings.AppSettings.runtimeResourcePressure.value) {
                        StreamResolver.resolve(song.videoId)
                    } else {
                        StreamResolver.warmSelectedTrack(song.videoId)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: LinkageError) {
                // Unsupported extractor implementations must not crash warmup.
            } catch (_: Exception) {
                // Speculative failures must never affect the UI or transport.
            }
        }
    }

    @Synchronized
    fun cancel(token: String) {
        if (pendingToken == token) cancel()
    }

    @Synchronized
    fun cancelUnless(currentMediaId: String?) {
        if (mediaId != currentMediaId) cancel()
    }

    @Synchronized
    fun cancel() {
        pendingToken = null
        mediaId = null
        job?.cancel()
        job = null
    }
}
