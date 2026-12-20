package moe.susil.sonora.ui.onboarding

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal const val ONBOARDING_WELCOME_CUE_ASSET = "onboarding_welcome_cue.mp3"
internal const val WELCOME_CUE_TARGET_VOLUME = 0.28f
private const val WELCOME_CUE_FADE_IN_MILLIS = 120L
private const val WELCOME_CUE_FADE_OUT_MILLIS = 240L
private const val WELCOME_CUE_FADE_STEPS = 8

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
 * Self-contained MediaPlayer controller for the bundled onboarding welcome cue.
 * Never requests audio focus and never touches Sonora's playback queue.
 */
internal class OnboardingWelcomeCueController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val assetName: String = ONBOARDING_WELCOME_CUE_ASSET,
) {
    private var playJob: Job? = null
    private var activePlayer: MediaPlayer? = null
    private var prepared = false
    private var startWhenPrepared: ((MediaPlayer) -> Unit)? = null
    private var triggered = false
    private var fadingOut = false
    private var volume = 0f

    // Emitted only after MediaPlayer.start succeeds. A visual accent can
    // follow the real audio start without waiting for audio preparation.
    private val _startedAt = MutableStateFlow<Long?>(null)
    val startedAt: StateFlow<Long?> = _startedAt.asStateFlow()

    val isPlaying: Boolean
        get() = runCatching { activePlayer?.isPlaying == true }.getOrDefault(false)

    fun prepare(alreadyPlayed: Boolean) {
        if (triggered || alreadyPlayed || activePlayer != null) return
        val player = runCatching { MediaPlayer() }.getOrNull() ?: return
        activePlayer = player
        runCatching {
            player.setOnPreparedListener { ready ->
                if (activePlayer === ready) {
                    prepared = true
                    val start = startWhenPrepared
                    startWhenPrepared = null
                    start?.invoke(ready)
                }
            }
            player.setOnCompletionListener(::releasePlayer)
            player.setOnErrorListener { failed, _, _ ->
                releasePlayer(failed)
                true
            }
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            context.assets.openFd(assetName).use { afd ->
                player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            player.setVolume(0f, 0f)
            player.prepareAsync()
        }.onFailure { releasePlayer(player) }
    }

    fun startOnce(alreadyPlayed: () -> Boolean, onMarkPlayed: () -> Unit) {
        if (triggered || startWhenPrepared != null) return
        if (!shouldPlayOnboardingWelcomeCue(readWelcomeCueEnvironment(context, triggered, alreadyPlayed()))) {
            stop()
            return
        }
        prepare(alreadyPlayed = false)
        val player = activePlayer ?: return
        if (prepared) {
            playPrepared(player, alreadyPlayed, onMarkPlayed)
        } else {
            startWhenPrepared = { ready -> playPrepared(ready, alreadyPlayed, onMarkPlayed) }
        }
    }

    private fun playPrepared(player: MediaPlayer, alreadyPlayed: () -> Boolean, onMarkPlayed: () -> Unit) {
        if (activePlayer !== player) return
        if (!shouldPlayOnboardingWelcomeCue(readWelcomeCueEnvironment(context, triggered, alreadyPlayed()))) {
            releasePlayer(player)
            return
        }

        val firstLevel = WELCOME_CUE_TARGET_VOLUME / WELCOME_CUE_FADE_STEPS
        if (runCatching {
                player.setVolume(firstLevel, firstLevel)
                player.start()
            }.isFailure
        ) {
            releasePlayer(player)
            return
        }
        triggered = true
        volume = firstLevel
        _startedAt.value = SystemClock.elapsedRealtime()
        onMarkPlayed()
        playJob = scope.launch {
            val stepDelay = WELCOME_CUE_FADE_IN_MILLIS / WELCOME_CUE_FADE_STEPS
            for (step in 2..WELCOME_CUE_FADE_STEPS) {
                delay(stepDelay)
                if (!isActive || activePlayer !== player) break
                val level = WELCOME_CUE_TARGET_VOLUME * (step.toFloat() / WELCOME_CUE_FADE_STEPS)
                runCatching { player.setVolume(level, level) }.onSuccess { volume = level }
            }
        }
    }

    fun fadeOutAndStop() {
        val player = activePlayer ?: return
        if (fadingOut) return
        if (!triggered) {
            stop()
            return
        }

        fadingOut = true
        playJob?.cancel()
        val startVolume = volume
        playJob = scope.launch {
            val stepDelay = WELCOME_CUE_FADE_OUT_MILLIS / WELCOME_CUE_FADE_STEPS
            for (step in 1..WELCOME_CUE_FADE_STEPS) {
                delay(stepDelay)
                if (!isActive || activePlayer !== player) return@launch
                val level = startVolume * (1f - step.toFloat() / WELCOME_CUE_FADE_STEPS)
                if (runCatching { player.setVolume(level, level) }.isFailure) break
            }
            releasePlayer(player)
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        activePlayer?.let(::releasePlayer)
    }

    private fun releasePlayer(player: MediaPlayer) {
        if (activePlayer !== player) return
        activePlayer = null
        prepared = false
        startWhenPrepared = null
        fadingOut = false
        volume = 0f
        _startedAt.value = null
        runCatching { player.release() }
    }
}
