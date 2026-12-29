package moe.susil.sonora.ui.tv.player

import moe.susil.sonora.ui.tv.theme.LocalTvReducedMotion
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import moe.susil.sonora.data.LikeState
import moe.susil.sonora.data.model.LikeStatus
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.settings.TvSettings
import moe.susil.sonora.playback.PlayerState
import moe.susil.sonora.playback.toggleAutoplay
import moe.susil.sonora.playback.toggleShuffle
import moe.susil.sonora.ui.MainViewModel
import moe.susil.sonora.ui.tv.dialogs.TvSongActionMenuDialog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


/** One D-pad press on the scrubber. */
private const val ScrubStepMs = 10_000L

/** How long the scrubber waits for more presses before it actually seeks. */
private const val ScrubCommitDelayMs = 650L

private enum class PlayerSheet { Menu }

/**
 * Now Playing, as Apple Music has it on Apple TV.
 *
 * The screen is the song: the artwork-coloured backdrop, the cover and — when
 * there are lyrics — the lyrics beside it. The transport (title, buttons and
 * scrubber) rises on any press and steps away after a few idle seconds. Down
 * from the scrubber opens Up Next. Back closes Up Next, then the transport,
 * then the player.
 *
 * The playhead is read only inside [TvScrubber]'s draw pass and its once-a-second
 * time labels, so playback ticks recompose nothing else on this screen.
 */
@Composable
fun TvNowPlayingScreen(
    viewModel: MainViewModel,
    mediaController: MediaController?,
    playerState: PlayerState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val song = playerState.song
    if (song == null) {
        BackHandler(onBack = onBack)
        TvNothingPlaying(onBrowse = onBack, modifier = modifier)
        return
    }

    val scope = rememberCoroutineScope()
    val isPlaying = playerState.isPlaying

    // Keep the TV awake (no screensaver) while a song plays on this screen.
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(isPlaying) {
        view.keepScreenOn = isPlaying
        onDispose { view.keepScreenOn = false }
    }
    val position = playerState.position
    val durationMs = playerState.durationMs

    val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()
    val lyricsChecked by viewModel.lyricsChecked.collectAsStateWithLifecycle()
    val likeOverrides by LikeState.overrides.collectAsStateWithLifecycle()
    val isLiked = likeOverrides[song.videoId] == LikeStatus.LIKE
    val shuffle by moe.susil.sonora.playback.QueueShuffle.enabled.collectAsStateWithLifecycle()
    val autoplay by AppSettings.autoplay.collectAsStateWithLifecycle()
    val delayChoice by TvSettings.hideDelay.collectAsStateWithLifecycle()
    val playerStyle by TvSettings.tvPlayerStyle.collectAsStateWithLifecycle()

    val syncEnabled by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val sources by AppSettings.lyricsSources.collectAsStateWithLifecycle()
    val order by AppSettings.lyricsSourceOrder.collectAsStateWithLifecycle()
    val syllables by AppSettings.prioritizeSyllableSync.collectAsStateWithLifecycle()
    LaunchedEffect(song.videoId, song.localUri, durationMs, syncEnabled, sources, order, syllables) {
        viewModel.loadTrackLyrics(song, durationMs)
    }

    var lyricsHidden by rememberSaveable { mutableStateOf(false) }
    val hasLyrics = !lyrics.isNullOrEmpty()
    val reduced = LocalTvReducedMotion.current
    val timed = remember(lyrics) { lyrics?.any { it.timeMs > 0L } == true }
    var singing by rememberSaveable(song.videoId) { mutableStateOf(false) }
    val karaoke = singing && timed
    val showLyrics = hasLyrics && (karaoke || !lyricsHidden)

    var controlsVisible by remember { mutableStateOf(true) }
    var upNextOpen by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<PlayerSheet?>(null) }
    var lastInput by remember { mutableLongStateOf(0L) }
    var flash by remember { mutableStateOf<TvFlash?>(null) }
    var flashTick by remember { mutableIntStateOf(0) }
    // A scrub in progress: where the playhead will go once the presses stop.
    var scrubTarget by remember(song.videoId, mediaController) { mutableStateOf<Long?>(null) }
    var scrubJob by remember(song.videoId) { mutableStateOf<Job?>(null) }
    DisposableEffect(song.videoId, mediaController) {
        onDispose { scrubJob?.cancel() }
    }

    val stageFocus = remember { FocusRequester() }
    val playButtonFocus = remember { FocusRequester() }
    val scrubberFocus = remember { FocusRequester() }
    val upNextFocus = remember { FocusRequester() }

    val togglePlay: () -> Unit = {
        mediaController?.let { if (it.isPlaying) it.pause() else it.play() }
    }
    val showFlash: (TvFlash) -> Unit = {
        flash = it
        flashTick++
    }
    val canSkipNext = mediaController?.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM) == true
    val canSkipPrevious = mediaController?.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS) == true
    val skipNext: () -> Unit = {
        if (canSkipNext) {
            scrubJob?.cancel()
            scrubTarget = null
            mediaController?.seekToNextMediaItem()
            if (!controlsVisible) showFlash(TvFlash.Next)
        }
    }
    val skipPrevious: () -> Unit = {
        if (canSkipPrevious) {
            scrubJob?.cancel()
            scrubTarget = null
            mediaController?.seekToPrevious()
            if (!controlsVisible) showFlash(TvFlash.Previous)
        }
    }
    val commitScrub: () -> Unit = {
        scrubJob?.cancel()
        if (durationMs > 0L) scrubTarget?.let { mediaController?.seekTo(it.coerceAtMost(durationMs)) }
        scrubTarget = null
    }
    val scrubBy: (Long) -> Unit = scrub@{ delta ->
        if (durationMs <= 0L || mediaController?.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM) != true) return@scrub
        val from = scrubTarget ?: position.positionMs
        scrubTarget = (from + delta).coerceIn(0L, durationMs.coerceAtLeast(0L))
        scrubJob?.cancel()
        val mediaId = mediaController?.currentMediaItem?.mediaId
        scrubJob = scope.launch {
            delay(ScrubCommitDelayMs)
            if (mediaId != null && mediaId == mediaController?.currentMediaItem?.mediaId) commitScrub()
            else scrubTarget = null
        }
    }
    val revealControls: () -> Unit = { controlsVisible = true }
    val hideControls: () -> Unit = {
        upNextOpen = false
        controlsVisible = false
    }

    // The transport steps away after a few idle seconds — never while Up Next
    // or a sheet is open, a scrub is pending, or the music is paused.
    LaunchedEffect(delayChoice, controlsVisible, lastInput, upNextOpen, sheet, isPlaying, scrubTarget) {
        if (controlsVisible && !upNextOpen && sheet == null && isPlaying && scrubTarget == null) {
            delay(moe.susil.sonora.ui.tv.screens.tvTimeout(delayChoice))
            hideControls()
        }
    }
    // Focus follows what's on screen: Play/Pause when the transport rises,
    // the stage (which takes the remote's presses) when it goes.
    LaunchedEffect(controlsVisible, sheet, upNextOpen) {
        if (sheet != null || upNextOpen) return@LaunchedEffect
        delay(60)
        runCatching {
            when {
                !controlsVisible -> stageFocus.requestFocus()
                scrubTarget != null || mediaController == null -> scrubberFocus.requestFocus()
                else -> playButtonFocus.requestFocus()
            }
        }
    }
    LaunchedEffect(upNextOpen, sheet) {
        if (upNextOpen && sheet == null) {
            delay(60)
            runCatching { upNextFocus.requestFocus() }
        }
    }

    BackHandler(enabled = sheet == null) {
        when {
            upNextOpen -> {
                upNextOpen = false
            }
            controlsVisible -> hideControls()
            karaoke -> singing = false
            else -> onBack()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                lastInput = System.nanoTime()
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> {
                        if (event.nativeKeyEvent.repeatCount == 0) {
                            togglePlay()
                            if (!controlsVisible) showFlash(if (isPlaying) TvFlash.Pause else TvFlash.Play)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> { mediaController?.play(); true }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> { mediaController?.pause(); true }
                    KeyEvent.KEYCODE_MEDIA_NEXT -> { if (event.nativeKeyEvent.repeatCount == 0) skipNext(); true }
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { if (event.nativeKeyEvent.repeatCount == 0) skipPrevious(); true }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { revealControls(); scrubBy(ScrubStepMs); true }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> { revealControls(); scrubBy(-ScrubStepMs); true }
                    else -> false
                }
            },
    ) {
        TvPlayerBackground(artworkUrl = song.thumbnailUrl, style = playerStyle)

        // Left/right keep their seek behavior when the controls are hidden.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(stageFocus)
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || controlsVisible) return@onKeyEvent false
                    when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> { revealControls(); true }
                        KeyEvent.KEYCODE_DPAD_LEFT -> { revealControls(); scrubBy(-ScrubStepMs); true }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> { revealControls(); scrubBy(ScrubStepMs); true }
                        else -> false
                    }
                }
                .focusable(),
        )

        val dim by animateFloatAsState(if (upNextOpen) 0.12f else 1f, tween(if (reduced) 0 else 280), label = "stageDim")
        TvNowPlayingStage(
            song = song,
            isPlaying = isPlaying,
            position = position,
            lyrics = lyrics.orEmpty(),
            showLyrics = showLyrics,
            karaoke = karaoke,
            lyricsLoading = !lyricsChecked && lyrics == null && !lyricsHidden,
            controlsVisible = controlsVisible,
            onSeek = { mediaController?.seekTo(it) },
            modifier = Modifier.graphicsLayer { alpha = dim },
        )

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(if (reduced) 0 else 240)) + slideInVertically(tween(if (reduced) 0 else 320)) { it / 6 },
            exit = fadeOut(tween(if (reduced) 0 else 320)) + slideOutVertically(tween(if (reduced) 0 else 320)) { it / 6 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            TvTransport(
                song = song,
                isPlaying = isPlaying,
                isLoading = playerState.isLoading,
                position = position,
                durationMs = durationMs,
                scrubTarget = scrubTarget,
                isLiked = isLiked,
                lyricsAvailable = hasLyrics,
                lyricsOn = showLyrics,
                timed = timed,
                karaoke = karaoke,
                onSing = {
                    singing = !karaoke
                    if (singing) hideControls()
                },
                upNextOpen = upNextOpen,
                playButtonFocus = playButtonFocus,
                scrubberFocus = scrubberFocus,
                canSkipPrevious = canSkipPrevious,
                canSkipNext = canSkipNext,
                canTogglePlay = mediaController?.isCommandAvailable(Player.COMMAND_PLAY_PAUSE) == true,
                onPrevious = skipPrevious,
                onTogglePlay = togglePlay,
                onNext = skipNext,
                onScrub = scrubBy,
                onSelectOnScrubber = {
                    if (scrubTarget != null) commitScrub() else togglePlay()
                },
                onOpenUpNext = { upNextOpen = true },
                onToggleLike = { viewModel.toggleLike(song.videoId) },
                onToggleLyrics = { lyricsHidden = showLyrics; singing = false },
                onToggleUpNext = { upNextOpen = !upNextOpen },
                onMore = { sheet = PlayerSheet.Menu },
                upNext = {
                    TvUpNext(
                        queue = playerState.queue,
                        currentIndex = playerState.queueIndex,
                        shuffle = shuffle,
                        repeatMode = playerState.repeatMode,
                        autoplay = autoplay,
                        firstCardFocus = upNextFocus,
                        onJump = { index ->
                            mediaController?.seekToDefaultPosition(index)
                            mediaController?.play()
                        },
                        onToggleShuffle = { mediaController?.toggleShuffle() },
                        onCycleRepeat = {
                            mediaController?.let {
                                val next = when (it.repeatMode) {
                                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                    else -> Player.REPEAT_MODE_OFF
                                }
                                AppSettings.setRepeatMode(next)
                                it.repeatMode = next
                            }
                        },
                        onToggleAutoplay = { mediaController?.toggleAutoplay() },
                    )
                },
            )
        }

        TvFlashGlyph(
            flash = flash,
            tick = flashTick,
            modifier = Modifier.align(Alignment.Center),
        )
    }

    when (sheet) {
        PlayerSheet.Menu -> TvSongActionMenuDialog(
            song = song,
            isLiked = isLiked,
            viewModel = viewModel,
            mediaController = mediaController,
            onToggleLike = { viewModel.toggleLike(song.videoId) },
            onDismiss = { sheet = null },
        )
        null -> Unit
    }
}
