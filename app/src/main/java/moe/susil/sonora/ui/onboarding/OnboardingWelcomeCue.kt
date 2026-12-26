package moe.susil.sonora.ui.onboarding

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import moe.susil.sonora.data.Http
import moe.susil.sonora.data.innertube.StreamResolver
import moe.susil.sonora.playback.ChunkedDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal const val ONBOARDING_WELCOME_VIDEO_ID = "dEppEN9N11E"
internal const val ONBOARDING_WELCOME_START_MS = 11_000L
private const val WELCOME_CUE_RESOLVE_TIMEOUT_MS = 15_000L
private const val WELCOME_CUE_CHUNK_BYTES = 1L * 1024 * 1024
internal const val WELCOME_CUE_TARGET_VOLUME = 0.28f
private const val WELCOME_CUE_FADE_IN_MILLIS = 120L
private const val WELCOME_CUE_FADE_OUT_MILLIS = 240L
private const val WELCOME_CUE_FADE_STEPS = 8

internal data class WelcomeCuePlayback(val mediaId: String, val positionMs: Long)

internal data class WelcomeCueEnvironment(
    val alreadyPlayedInSession: Boolean,
    val alreadyPlayedPersisted: Boolean,
    val ringerMode: Int,
    val interruptionFilter: Int,
    val mediaAllowedInPriorityDnd: Boolean,
    val musicStreamVolume: Int,
    val musicStreamMuted: Boolean,
    val otherMusicActive: Boolean,
)

/**
 * Pure policy check deciding whether the onboarding welcome cue should play.
 *
 * Honors one-time playback guards, silent/vibrate ringer modes, Do Not Disturb
 * interruption filters, muted/zero media volume, and existing external music.
 */
internal fun shouldPlayOnboardingWelcomeCue(env: WelcomeCueEnvironment): Boolean {
    if (env.alreadyPlayedInSession || env.alreadyPlayedPersisted) return false
    if (env.ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
    val dndAllowsMedia = when (env.interruptionFilter) {
        NotificationManager.INTERRUPTION_FILTER_ALL -> true
        NotificationManager.INTERRUPTION_FILTER_PRIORITY -> env.mediaAllowedInPriorityDnd
        else -> false
    }
    if (!dndAllowsMedia) return false
    if (env.musicStreamMuted || env.musicStreamVolume <= 0) return false
    if (env.otherMusicActive) return false
    return true
}

internal fun readWelcomeCueEnvironment(
    context: Context,
    alreadyPlayedInSession: Boolean,
    alreadyPlayedPersisted: Boolean,
): WelcomeCueEnvironment {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    val ringerMode = runCatching { audioManager?.ringerMode }
        .getOrNull() ?: AudioManager.RINGER_MODE_SILENT
    val interruptionFilter = runCatching { notificationManager?.currentInterruptionFilter }
        .getOrNull() ?: NotificationManager.INTERRUPTION_FILTER_ALL
    val mediaAllowedInPriorityDnd = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        runCatching {
            val policy = notificationManager?.notificationPolicy
            policy != null &&
                (policy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA) != 0
        }.getOrDefault(false)
    } else {
        false
    }
    val musicVolume = runCatching { audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) }
        .getOrNull() ?: 0
    val musicMuted = runCatching { audioManager?.isStreamMute(AudioManager.STREAM_MUSIC) }
        .getOrNull() ?: false
    val otherMusicActive = runCatching { audioManager?.isMusicActive }
        .getOrNull() ?: false
    return WelcomeCueEnvironment(
        alreadyPlayedInSession = alreadyPlayedInSession,
        alreadyPlayedPersisted = alreadyPlayedPersisted,
        ringerMode = ringerMode,
        interruptionFilter = interruptionFilter,
        mediaAllowedInPriorityDnd = mediaAllowedInPriorityDnd,
        musicStreamVolume = musicVolume,
        musicStreamMuted = musicMuted,
        otherMusicActive = otherMusicActive,
    )
}

/**
 * Streams the welcome song through Sonora's resolver and Media3 engine in a
 * dedicated foreground preview player. It never enters the listening queue,
 * Replay history, scrobbling, or the system media session.
 * All player operations run on the composition's main-thread scope.
 */
@OptIn(UnstableApi::class)
internal class OnboardingWelcomeCueController(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private data class StartRequest(
        val alreadyPlayed: () -> Boolean,
        val onMarkPlayed: () -> Unit,
    )

    private var resolveJob: Job? = null
    private var playJob: Job? = null
    private var activePlayer: ExoPlayer? = null
    private var pendingStart: StartRequest? = null
    private var triggered = false
    private var fadingOut = false

    // Emitted when Media3 actually starts playing, not while resolving/buffering.
    private val _startedAt = MutableStateFlow<Long?>(null)
    val startedAt: StateFlow<Long?> = _startedAt.asStateFlow()

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    fun togglePause() {
        val player = activePlayer ?: return
        if (fadingOut || !triggered) return
        if (_paused.value) {
            if (!shouldPlayOnboardingWelcomeCue(readWelcomeCueEnvironment(context, false, false))) return
            _paused.value = false
            player.play()
            ramp(player, WELCOME_CUE_TARGET_VOLUME, WELCOME_CUE_FADE_IN_MILLIS)
        } else if (player.playWhenReady) {
            _paused.value = true
            playJob?.cancel()
            player.pause()
            player.volume = 0f
        }
    }

    fun progress(): Float {
        val player = activePlayer ?: return 0f
        val duration = player.duration
        return if (duration > 0L) (player.currentPosition.toFloat() / duration).coerceIn(0f, 1f) else 0f
    }

    // Only an explicit unmute can request another preview after a prior start.
    fun replay(onMarkPlayed: () -> Unit) {
        if (activePlayer != null || pendingStart != null) return
        triggered = false
        startOnce(alreadyPlayed = { false }, onMarkPlayed = onMarkPlayed)
    }

    val isPlaying: Boolean get() = activePlayer?.isPlaying == true

    // Only an existing, requested cue may become a regular playback item.
    // A muted, failed, ended or abandoned preview must never start a new song.
    val hasPlaybackToContinue: Boolean
        get() = !fadingOut && (pendingStart != null || (triggered && activePlayer?.playWhenReady == true))

    /** Capture the existing cue's exact media identity and current position. */
    fun playbackSnapshot(): WelcomeCuePlayback? {
        val player = activePlayer ?: return null
        if (!triggered || fadingOut || !player.playWhenReady || player.playbackState == Player.STATE_ENDED) return null
        return WelcomeCuePlayback(ONBOARDING_WELCOME_VIDEO_ID, player.currentPosition.coerceAtLeast(0L))
    }

    /** Release the preview before the normal player takes over; never overlap both players. */
    fun takePlaybackHandoff(): WelcomeCuePlayback? = playbackSnapshot()?.also { stop() }

    fun prepare(alreadyPlayed: Boolean) {
        if (triggered || alreadyPlayed || activePlayer != null || resolveJob?.isActive == true) return
        if (!shouldPlayOnboardingWelcomeCue(readWelcomeCueEnvironment(context, triggered, alreadyPlayed))) {
            pendingStart = null
            return
        }
        resolveJob = scope.launch {
            try {
                val stream = withTimeoutOrNull(WELCOME_CUE_RESOLVE_TIMEOUT_MS) {
                    StreamResolver.resolveStream(ONBOARDING_WELCOME_VIDEO_ID)
                }
                if (stream == null) {
                    stop()
                    return@launch
                }
                if (!isActive) return@launch

                val upstream = OkHttpDataSource.Factory(Http.client)
                    .setDefaultRequestProperties(StreamResolver.mediaHeadersFor(stream.url))
                val source = ProgressiveMediaSource.Factory(ChunkedDataSource.Factory(upstream, WELCOME_CUE_CHUNK_BYTES))
                    .createMediaSource(MediaItem.fromUri(stream.url))
                val player = ExoPlayer.Builder(context).build()
                activePlayer = player
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    false, // Never take focus away from another audio app.
                )
                player.setHandleAudioBecomingNoisy(true)
                player.volume = 0f
                player.playWhenReady = false
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (activePlayer !== player) return
                        when (playbackState) {
                            Player.STATE_READY -> startPrepared(player)
                            Player.STATE_ENDED -> releasePlayer(player)
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (activePlayer !== player || !isPlaying || triggered) return
                        val request = pendingStart ?: return
                        pendingStart = null
                        triggered = true
                        _startedAt.value = SystemClock.elapsedRealtime()
                        request.onMarkPlayed()
                        ramp(player, WELCOME_CUE_TARGET_VOLUME, WELCOME_CUE_FADE_IN_MILLIS)
                    }

                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        // A noisy-route event (e.g. unplugging headphones) must
                        // also dismiss the foreground continuation control.
                        if (!playWhenReady && triggered && !_paused.value && activePlayer === player) {
                            releasePlayer(player)
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        releasePlayer(player)
                    }
                })
                player.setMediaSource(source, ONBOARDING_WELCOME_START_MS)
                player.prepare()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Offline, unavailable or unseekable tracks must never block onboarding.
                stop()
            }
        }
    }

    fun startOnce(alreadyPlayed: () -> Boolean, onMarkPlayed: () -> Unit) {
        if (triggered || pendingStart != null) return
        if (!shouldPlayOnboardingWelcomeCue(readWelcomeCueEnvironment(context, triggered, alreadyPlayed()))) {
            stop()
            return
        }
        pendingStart = StartRequest(alreadyPlayed, onMarkPlayed)
        prepare(alreadyPlayed = false)
        activePlayer?.let(::startPrepared)
    }

    private fun startPrepared(player: ExoPlayer) {
        val request = pendingStart ?: return
        if (activePlayer !== player || player.playbackState != Player.STATE_READY || player.playWhenReady) return
        // Check again after buffering: music or DND may have changed in the meantime.
        if (!shouldPlayOnboardingWelcomeCue(readWelcomeCueEnvironment(context, triggered, request.alreadyPlayed()))) {
            releasePlayer(player)
            return
        }
        // A seekable recording is required; don't play the wrong point on a live stream.
        if (!player.isCurrentMediaItemSeekable ||
            (player.duration != C.TIME_UNSET && player.duration <= ONBOARDING_WELCOME_START_MS)
        ) {
            releasePlayer(player)
            return
        }
        player.volume = WELCOME_CUE_TARGET_VOLUME / WELCOME_CUE_FADE_STEPS
        player.play()
    }

    private fun ramp(player: ExoPlayer, target: Float, duration: Long, stopAfter: Boolean = false) {
        playJob?.cancel()
        val initial = player.volume
        playJob = scope.launch {
            for (step in 1..WELCOME_CUE_FADE_STEPS) {
                delay(duration / WELCOME_CUE_FADE_STEPS)
                if (!isActive || activePlayer !== player) return@launch
                player.volume = initial + (target - initial) * (step.toFloat() / WELCOME_CUE_FADE_STEPS)
            }
            if (stopAfter) releasePlayer(player)
        }
    }

    fun fadeOutAndStop() {
        if (fadingOut) return
        val player = activePlayer
        if (!triggered || player == null || !player.isPlaying) {
            stop()
            return
        }
        fadingOut = true
        ramp(player, 0f, WELCOME_CUE_FADE_OUT_MILLIS, stopAfter = true)
    }

    fun stop() {
        resolveJob?.cancel()
        resolveJob = null
        playJob?.cancel()
        playJob = null
        pendingStart = null
        activePlayer?.let(::releasePlayer)
    }

    private fun releasePlayer(player: ExoPlayer) {
        if (activePlayer !== player) return
        activePlayer = null
        pendingStart = null
        fadingOut = false
        _paused.value = false
        _startedAt.value = null
        runCatching { player.release() }
    }
}
