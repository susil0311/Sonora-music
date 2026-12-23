package moe.susil.sonora.ui.player

import moe.susil.sonora.ui.theme.MidnightTokens

import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import moe.susil.sonora.playback.PlaybackPosition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImagePainter
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Scale
import coil3.size.Precision
import moe.susil.sonora.data.canvas.CanvasArtwork
import moe.susil.sonora.data.canvas.CanvasSource
import moe.susil.sonora.data.model.PLAYER_ART_MEMORY_CACHE_KEY_EXTRA
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.artworkAt
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The looping clip some releases publish alongside their cover, for [song], or
 * null — a miss is the normal answer.
 */
@Composable
fun rememberCanvasArtwork(song: Song, enabled: Boolean = true): CanvasArtwork? {
    val canvasEnabled by PlayerSettings.animatedCanvas.collectAsStateWithLifecycle()
    val canvasOverCellular by PlayerSettings.canvasOverCellular.collectAsStateWithLifecycle()
    val disableSpotifyCanvas by PlayerSettings.disableSpotifyCanvas.collectAsStateWithLifecycle()
    val prioritizeSpotifyCanvas by PlayerSettings.prioritizeSpotifyCanvas.collectAsStateWithLifecycle()
    val meteredConnection by PlayerSettings.meteredConnection.collectAsStateWithLifecycle()
    // The switch turns the feature off outright; this is the narrower "not
    // over cellular" case — see [PlayerSettings.canvasOverCellular] for why a
    // clip's own loop makes that worth guarding separately from a still image.
    val foreground = moe.susil.sonora.ui.rememberIsForeground()
    val canvasAllowedNow = enabled && foreground && canvasEnabled && (meteredConnection != true || canvasOverCellular)
    // Keyed on the song's identity rather than its videoId: a version switch
    // swaps the videoId for another cut of the *same* song, and a canvas is
    // searched for by title and artist — resetting here threw the clip out
    // mid-loop, blanked the player down to the still sleeve and restarted it,
    // which is the flicker. A different song keys differently and starts
    // clean; the same-titled-impostor case is guarded where the clip is
    // adopted, by [CanvasArtwork.matches].
    var canvas by remember(song.title, song.artist) { mutableStateOf<CanvasArtwork?>(null) }
    LaunchedEffect(song.videoId, song.albumName, canvasAllowedNow, prioritizeSpotifyCanvas, disableSpotifyCanvas) {
        if (!canvasAllowedNow) {
            canvas = null
            return@LaunchedEffect
        }
        // Anything already settled for this track paints immediately: a
        // reopened player, or a track coming round again in the queue.
        //
        // Across a version switch the clip found for the last cut is carried
        // over rather than dropped — same title and artist, so the same
        // search, so the same clip — and only while it still *answers* to
        // what is playing: [CanvasArtwork.matches] is what stops a preserved
        // clip from being a different song's that happens to share a title.
        canvas = PlayerPlatform.host.cachedCanvas(song)
            ?: canvas?.takeIf {
                (!disableSpotifyCanvas || it.source != CanvasSource.SPOTIFY) &&
                    it.matches(song.title, song.artist, song.albumName)
            }

        // The album name is looked up separately and lands a moment after the
        // player opens, and it is the field that makes the catalogue searches
        // match. Give it that moment: if it arrives, this effect restarts and
        // all that was spent waiting is the wait. If it never does — a track
        // with no album, or a lookup that failed — the search still goes out,
        // just a beat later, which is imperceptible for decoration.
        if (canvas == null && song.albumName == null) delay(ALBUM_SETTLE_MS)
        // Keep what an earlier pass found if this one comes back empty, rather
        // than pulling a playing clip out from under itself.
        canvas = PlayerPlatform.host.canvasFor(song) ?: canvas
    }

    return canvas?.takeIf { canvasAllowedNow && (!disableSpotifyCanvas || it.source != CanvasSource.SPOTIFY) }
}

/**
 * The full-size cover request, shared by the player and the AutoMix prepared cover so
 * a prepared decode is the entry the player then reads. Coil leaves size out of the
 * memory-cache key, and the blur and palette reads load the same URL at thumbnail
 * sizes; under a URL-only key their small decode could replace the full one, and the
 * next track's hold-over placeholder came up pixelated. The extra keeps the full-size
 * decode in its own slot; same-size widget requests use the same extra.
 */
internal fun playerCoverRequest(context: PlatformContext, artworkUrl: String?): ImageRequest.Builder =
    ImageRequest.Builder(context).data(artworkUrl).size(ART_PX)
        .scale(Scale.FILL).precision(Precision.INEXACT)
        // The player animates actual decoded layers, including memory-cache
        // hits. Never let the loader start a second arrival animation.
        .crossfade(false)
        .memoryCacheKeyExtra(PLAYER_ART_MEMORY_CACHE_KEY_EXTRA, ART_PX.toString())

/**
 * The player's cover: the one request every surface draws it from, whether it
 * has loaded, and the bounded retries after a failure.
 *
 * Everything here is keyed on the cover's [url] — see [rememberPlayerArtwork].
 */
@Stable
internal class PlayerArtwork(
    val url: String?,
    private val context: PlatformContext,
    /** The last track's cover, drawn in this one's place until it loads — see [lastCover]. */
    private val holdOver: MemoryCache.Key? = null,
    holdOverFrame: DecodedAutoMixCover? = null,
) {
    /** Keep the pixels themselves, not just a key which Coil may evict. */
    var previousFrame by mutableStateOf(holdOverFrame.takeIf { url != null })
        private set

    /** One animation owner above portrait, landscape and the collapsed sleeve. */
    val reveal = Animatable(if (previousFrame != null) 0f else 1f)

    private val hadHoldOverFrame = holdOverFrame != null
    private var holdOverExpired = url == null
    /**
     * Whether the cover is on screen. Keyed on the artwork rather than on the
     * track, because that is what it actually describes. A successful decode
     * (or an already displayed AutoMix promotion) latches it true.
     */
    var loaded by mutableStateOf(false)
        private set

    /**
     * Which go at this cover we are on, and the reason there is more than one.
     *
     * Coil does not retry: a request that fails is over, and the state it leaves
     * behind is the state this screen keeps until the model changes — which,
     * keyed on the cover, means until the next track. One dropped connection at
     * the wrong moment and the player showed its placeholder tile for a song it
     * would have drawn perfectly a second later, with the widget and the
     * notification both showing the cover from cache the whole time.
     *
     * Bounded and spaced, because the usual reason a cover fails is that there
     * is no network at all, and a retry per recomposition — which is what an
     * unremembered request effectively gave — is a spin, not a recovery.
     */
    var attempt by mutableIntStateOf(0)
        private set

    /** Latched on an error, and only upwards — cleared by the retry itself. */
    internal var failed by mutableStateOf(false)

    /** This cover's memory-cache entry, once it has been drawn. */
    private var shown: MemoryCache.Key? = null
    var decodedCover by mutableStateOf<DecodedAutoMixCover?>(null)
        private set
    private var decodedDuringMix: Long? = null

    fun decodedCoverBefore(generation: Long): DecodedAutoMixCover? =
        decodedCover?.takeIf { decodedDuringMix != generation }

    fun noteDisplayedCover(cover: DecodedAutoMixCover) {
        // AutoMix has already revealed this cover on the audio timeline.
        // Promote its actual pixels with no ordinary arrival fade.
        noteDecodedCover(cover, cover.cacheKey, duringMix = null)
        releaseHoldOver()
    }

    internal fun noteDecodedCover(cover: DecodedAutoMixCover?, cacheKey: MemoryCache.Key?, duringMix: Long?) {
        loaded = true
        failed = false
        shown = cacheKey
        decodedCover = cover
        decodedDuringMix = duringMix
    }

    val hasVisibleCover: Boolean get() = loaded || previousFrame != null

    /**
     * During rapid skips keep the dominant visible frame, not an incoming
     * picture that has barely appeared yet. No chain of old bitmaps is kept.
     */
    val frameForNext: DecodedAutoMixCover?
        get() = previousFrame?.takeIf { !loaded || reveal.value < 0.5f } ?: decodedCover

    internal fun releaseHoldOver() {
        previousFrame = null
        holdOverExpired = true
    }

    /**
     * What the next cover should stand on while it loads: this one, or, if it
     * never got as far as the screen — a track skipped straight past — the one
     * it was standing on itself.
     *
     * Without it every new cover started from an empty painter, and the
     * placeholder tile's music note showed between two perfectly good covers
     * for as long as the decode took. That is longest for local files: a
     * MediaStore album-art URI has no disk cache to come from.
     */
    val lastCover: MemoryCache.Key?
        get() {
            val frame = frameForNext
            return if (frame != null) frame.cacheKey
            else if (loaded) shown else holdOver.takeUnless { holdOverExpired }
        }

    /**
     * The one request for this cover, built once.
     *
     * Built once rather than inline at the sleeve, because Coil compares models
     * to decide whether to start a new load, and two separately built requests
     * are never equal — `ImageRequest` has no `equals`, and neither does the
     * size resolver `.size()` hands it. Inline, *every recomposition* was a new
     * load. The player recomposes at least twice a second off the position
     * tick, and each pass pushed the painter back through Loading before it
     * settled on Success again, which is exactly the [loaded] this screen hangs
     * the full-bleed banner, the sleeve's shadow and its placeholder icon on.
     *
     * Remembered on the cover and the attempt, so it changes when the picture
     * changes and when a retry is deliberately asked for, and at no other time.
     */
    val request: ImageRequest by derivedStateOf {
        val attempt = attempt
        playerCoverRequest(context, url)
            // Not part of the cache key, so the AutoMix prepared cover still shares it.
            // Do not show a cache placeholder on top of retained pixels.
            .placeholderMemoryCacheKey(holdOver.takeIf { url != null && !hadHoldOverFrame && !holdOverExpired })
            // What makes a retry a new request as far as Coil's model comparison
            // is concerned. Only from the second go onwards, so the ordinary
            // request keeps the memory-cache identity of the AutoMix prepared cover
            // and of a same-size widget request. The disk key is unaffected either way.
            .apply { if (attempt > 0) memoryCacheKeyExtra("attempt", attempt.toString()) }
            .build()
    }

    /** Fed from each painter drawing [request]. */
    fun onState(state: AsyncImagePainter.State) {
        // Once a decode has landed, remounting a painter for the same
        // artwork (e.g. opening the queue) must not reset the cover.
        // Only the failure is latched, and only upwards: the retry that clears
        // it is [failed]'s own effect, and clearing it from a Loading state here
        // would cancel that effect's wait every time the painter passed back
        // through Loading.
        if (state is AsyncImagePainter.State.Success) {
            noteDecodedCover(
                state.result.decodedAutoMixCover(),
                state.result.memoryCacheKey,
                PlayerPlatform.host.autoMixVisualState?.value?.takeIf { it.mixActive }?.generation,
            )
        }
        if (state is AsyncImagePainter.State.Error && !loaded) failed = true
    }

    internal fun retry() {
        failed = false
        attempt++
    }
}

@Composable
internal fun rememberPlayerArtwork(remoteArt: String?, reduceMotion: Boolean): PlayerArtwork {
    val context = LocalPlatformContext.current
    val artUrl = remoteArt?.takeIf { it.isNotBlank() }?.artworkAt(ART_PX)
    val last = remember { arrayOfNulls<PlayerArtwork>(1) }
    val art = remember(context, artUrl) {
        PlayerArtwork(
            artUrl, context, last[0]?.lastCover, last[0]?.frameForNext,
        ).also { last[0] = it }
    }
    LaunchedEffect(artUrl, art.failed) {
        // A track with no artwork at all fails immediately and would fail
        // identically three more times: there is no request to make, so there is
        // nothing a second go could do differently.
        if (!art.failed) return@LaunchedEffect
        if (artUrl == null || art.attempt >= ART_RETRIES) {
            // Missing art should not leave somebody else's cover on screen.
            art.releaseHoldOver()
            return@LaunchedEffect
        }
        delay(ART_RETRY_DELAY_MS)
        art.retry()
    }
    // Keep transitions seamless, but never leave another track's art on a stalled request.
    LaunchedEffect(art, art.loaded) {
        if (!art.loaded && art.previousFrame != null) {
            delay(2_500L)
            if (!art.loaded) art.releaseHoldOver()
        }
    }
    LaunchedEffect(art, art.loaded, art.previousFrame != null, reduceMotion) {
        if (!art.loaded || art.previousFrame == null) return@LaunchedEffect
        if (reduceMotion) art.reveal.snapTo(1f)
        else art.reveal.animateTo(1f, tween(durationMillis = MidnightTokens.standardMotionMs, easing = FastOutSlowInEasing))
        art.releaseHoldOver()
    }
    return art
}

/**
 * A cancellable, one-cover read-ahead using the same full-size cache key as
 * the actual sleeve. Delay while the current stream is starting; skip on
 * metered or low-memory devices rather than compete with audio resolution.
 */
@Composable
internal fun PrefetchNextPlayerArtwork(currentUrl: String?, next: Song?, enabled: Boolean) {
    val context = LocalPlatformContext.current
    val metered by PlayerSettings.meteredConnection.collectAsStateWithLifecycle()
    val foreground = moe.susil.sonora.ui.rememberIsForeground()
    val nextUrl = remember(next?.thumbnailUrl) {
        next?.thumbnailUrl?.takeIf { it.isNotBlank() }?.artworkAt(ART_PX)
    }
    LaunchedEffect(context, currentUrl, nextUrl, enabled, metered, foreground) {
        if (!foreground || !enabled || metered == true || nextUrl == null || nextUrl == currentUrl) return@LaunchedEffect
        delay(500L)
        try {
            SingletonImageLoader.get(context).execute(playerCoverRequest(context, nextUrl).build())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Speculative art must not fail playback or the screen. The
            // foreground request retains its ordinary retry policy.
        }
    }
}

/**
 * The seek bar's own state: a drag in progress, and where the handle was
 * dropped until the player's position catches up with it.
 */
@Stable
internal class PlayerScrub {
    var scrubbing by mutableStateOf(false)
        private set
    var value by mutableFloatStateOf(0f)
        private set

    /**
     * After releasing the scrubber the player needs to buffer before it
     * reports the new position. Kept showing where the user dropped it so the
     * handle doesn't snap back and then jump forward once loading finishes.
     */
    internal var pendingSeek by mutableStateOf<Float?>(null)

    /** Where the handle is drawn. */
    fun shown(positionMs: Long, durationMs: Long): Float {
        val fraction = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f
        return when {
            scrubbing -> value
            pendingSeek != null -> pendingSeek!!
            else -> fraction.coerceIn(0f, 1f)
        }
    }

    fun drag(to: Float) {
        scrubbing = true
        value = to
    }

    fun release(seekTo: (Float) -> Unit) {
        pendingSeek = value
        seekTo(value)
        scrubbing = false
    }
}

@Composable
internal fun rememberPlayerScrub(trackId: String, position: PlaybackPosition, durationMs: Long): PlayerScrub {
    val scrub = remember { PlayerScrub() }
    var pendingSeek by scrub::pendingSeek

    // Released as soon as the player's own position agrees with where the handle
    // was dropped — and unconditionally a few seconds later whether it agrees or
    // not.
    //
    // The agreement test alone is not enough, because it is the only thing that
    // ever cleared the override: if the position never passes close to the
    // target — a clamped or rejected seek, a rendition swapped underneath, a
    // progress sample that steps straight over the window — nothing releases it
    // and the handle sits frozen at the drop point for the rest of the track.
    // Audio and lyrics follow the real position perfectly throughout, so the
    // failure looks like a stuck seek bar on a track that is playing fine.
    //
    // Tolerance is absolute rather than a share of the duration: two percent is
    // a quarter-second on a jingle and twelve seconds on a long mix, and it is
    // the wall-clock gap that decides whether the handle appears to jump.
    //
    // Watched from inside the effect rather than keyed on the position, so the
    // screen that owns this does not have to read the playhead to drive it.
    LaunchedEffect(durationMs, pendingSeek) {
        val target = pendingSeek ?: return@LaunchedEffect
        if (durationMs <= 0) return@LaunchedEffect
        snapshotFlow { position.positionMs }.first { positionMs ->
            abs(positionMs - (target * durationMs).toLong()) < SEEK_SETTLE_TOLERANCE_MS
        }
        pendingSeek = null
    }
    LaunchedEffect(pendingSeek) {
        if (pendingSeek == null) return@LaunchedEffect
        delay(SEEK_SETTLE_TIMEOUT_MS)
        pendingSeek = null
    }
    LaunchedEffect(trackId) { pendingSeek = null }

    return scrub
}

/**
 * The volume bar's state: the system output level, tweened to whatever the
 * system reports, and followed exactly under a finger.
 */
@Stable
internal class PlayerVolume(
    private val system: SystemVolume,
    private val scope: CoroutineScope,
) {
    /**
     * Animatable rather than plain state: a hardware volume step is a jump of
     * 1/15th of the bar, which reads as a stutter unless it's tweened.
     */
    val level = Animatable(system.level.value)
    var dragging by mutableStateOf(false)
        private set

    fun drag(to: Float) {
        dragging = true
        // Follow the finger exactly; only external changes tween.
        scope.launch { level.snapTo(to) }
        system.set(to)
    }

    fun release() {
        dragging = false
    }
}

@Composable
internal fun rememberPlayerVolume(): PlayerVolume {
    val system = PlayerPlatform.host.volume
    val scope = rememberCoroutineScope()
    val volume = remember(system) { PlayerVolume(system, scope) }
    // Hardware volume keys and the system panel change the level behind our
    // back; the host follows them, and so does the bar.
    val systemVolume by system.level.collectAsStateWithLifecycle()

    // Glide to the level the system reports, but never fight the finger — a
    // drag writes the level, which calls straight back through here.
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    LaunchedEffect(systemVolume, reduceAnimation) {
        if (!volume.dragging) {
            if (reduceAnimation) volume.level.snapTo(systemVolume)
            else volume.level.animateTo(systemVolume, tween(durationMillis = MidnightTokens.quickMotionMs, easing = FastOutSlowInEasing))
        }
    }

    return volume
}

