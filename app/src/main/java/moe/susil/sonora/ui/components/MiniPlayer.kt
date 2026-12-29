package moe.susil.sonora.ui.components

import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.unit.sp
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import moe.susil.sonora.ui.theme.MidnightTokens
import moe.susil.sonora.ui.theme.brutalistHardShadow
import moe.susil.sonora.R

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.ui.platform.LocalContext
import moe.susil.sonora.data.model.ROW_ART_PX
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.artworkAt
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.ui.components.thumbnailBorder
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.playback.MusicOnlyPlayback
import moe.susil.sonora.ui.player.PlayerDock
import moe.susil.sonora.ui.player.PlayerSkipGlyph
import moe.susil.sonora.ui.player.PlayerSkipMotion
import moe.susil.sonora.ui.player.rememberPlayerSkipMotion
import moe.susil.sonora.ui.player.PlaybackLoadingGlyph
import moe.susil.sonora.ui.player.shouldShowPlaybackLoading
import moe.susil.sonora.ui.player.PlayerPlayPauseGlyph
import moe.susil.sonora.ui.player.rememberPlayerPlayPauseMotion
import moe.susil.sonora.ui.player.AndroidMusicVideo
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.animateDpAsState
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

/** Standard touch targets for the expanded transport card. */
private val GLYPH_SLOT = MidnightTokens.miniPlayerControlSize

/** Keep the glyphs smaller than their 48dp touch targets. */
private val GLYPH_SIZE = 28.dp

/**
 * The gap between the two transport controls.
 */
private val TRANSPORT_GAP = 4.dp

/** Vertical space around the transport controls. */
private val ROW_PADDING_VERTICAL = 6.dp

/** Room for the artwork and trailing transport near the rounded card edges. */
private val ROW_PADDING_HORIZONTAL = 8.dp

/** Match the shared artwork treatment. */
private val ART_CORNER = MidnightTokens.thumbnailRadius

/** Distance that makes a horizontal drag an intentional track change. */
private val TRACK_SWIPE_THRESHOLD = 72.dp

internal fun trackSwipeDirection(distanceDp: Float, velocityDp: Float, thresholdDp: Float): Int {
    if (distanceDp * velocityDp < 0f && abs(velocityDp) >= 240f) return 0
    if (abs(distanceDp) < thresholdDp && !(abs(distanceDp) >= 24f && abs(velocityDp) >= 720f)) return 0
    return if (distanceDp < 0f) -1 else 1
}

/**
 * How much further a drag may go sideways than up and still be a pull. A
 * thumb swiping up from the bottom of the screen travels on an arc, and judged
 * level, 1:1, a good share of real pulls came out sideways — too short to skip
 * a track, so they did nothing at all. Steeper than about 34 degrees above
 * level is a pull.
 */
private const val PULL_BIAS = 1.5f

/**
 * The finger distance over which the bar's own rise slows to about half its
 * starting rate. It is the player that follows the finger; the bar gives a
 * little and then less, so the pull visibly takes hold of something before
 * the player has come up over it.
 */
private val PULL_LIFT_EASE = 72.dp

/** The bar's rise per pixel of finger as a pull starts. */
private const val PULL_LIFT_RATE = 0.5f

/**
 * How far the bar rises for [pulled] pixels of finger: [PULL_LIFT_RATE] of the
 * finger to begin with, slowing the further it goes — a rubber band with no
 * end to it, so the bar keeps creeping up for as long as the finger does
 * rather than meeting a ceiling. Its rate is RATE / sqrt(1 + pulled / ease).
 */
private fun pullLift(pulled: Float, ease: Float): Float =
    if (pulled <= 0f || ease <= 0f) {
        0f
    } else {
        PULL_LIFT_RATE * 2f * ease * (sqrt(1f + pulled / ease) - 1f)
    }

/**
 * Pulling the mini player up into the full player, the way the full player is
 * pulled back down into it: the player follows the finger the whole way, and
 * on release carries on to whichever end the gesture meant — open for a flick
 * upwards or for most of the way up, closed for anything less.
 *
 * Implemented by the host, which owns the player's sheet.
 */
interface MiniPlayerPull {
    /** The finger moved this far, in pixels — negative is upwards. */
    fun drag(delta: Float)

    /** The finger lifted, moving this fast in pixels a second. */
    fun release(velocity: Float)
}

/**
 * Both of the bar's drags, for both mini-player materials: sideways through
 * the queue — a left swipe advances, a right one goes back, matching the full
 * player's artwork — and up into the player through [pull].
 *
 * One detector rather than one per axis, so a gesture is decided once, by the
 * way it is heading as it passes the touch slop. Two detectors raced each
 * other to their own axis's slop, and the sideways one was asked first — see
 * [PULL_BIAS] for what that did to pulls. The tap to expand is left to the
 * clickable, and is cancelled by this consuming the drag, as it was before.
 *
 * Under a pull the bar itself rises with it, less and less ([pullLift]), so this goes
 * where the bar's own transforms start: the finger is read outside that lift,
 * so a rising bar doesn't take distance off the finger it is following.
 *
 * Track swipes wait until the finger lifts, so one long gesture never skips
 * more than one item.
 */
@Composable
internal fun Modifier.miniPlayerGestures(
    pull: MiniPlayerPull?,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    /** Listening in a party whose host holds the controls. Swipes say so instead of skipping. */
    locked: Boolean = false,
    onBlocked: () -> Unit = {},
): Modifier {
    // Playback state updates can recompose the bar while a finger is down.
    // Keep the gesture coroutine alive through those updates while still
    // dispatching to the latest controller callbacks when the drag finishes.
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val currentReduceMotion by rememberUpdatedState(reduceAnimation || lightweightMotion)
    val currentPull by rememberUpdatedState(pull)
    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    val currentLocked by rememberUpdatedState(locked)
    val currentOnBlocked by rememberUpdatedState(onBlocked)
    val scope = rememberCoroutineScope()
    // Read at draw only, in the layer below: a pull moves the bar without
    // recomposing it.
    val rebound = remember { arrayOfNulls<Job>(1) }
    val shift = remember { mutableFloatStateOf(0f) }
    val lift = remember { mutableFloatStateOf(0f) }
    val settle = remember { arrayOfNulls<Job>(1) }
    return pointerInput(Unit) {
        val maxThreshold = TRACK_SWIPE_THRESHOLD.toPx()
        val liftEase = PULL_LIFT_EASE.toPx()
        val maxVelocity = viewConfiguration.maximumFlingVelocity
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val pointer = down.id
            // Up to the slop: which way this is heading, or nothing at all.
            var start: PointerInputChange? = null
            var vertical = false
            while (start == null) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == pointer }
                    ?: return@awaitEachGesture
                // Lifted inside the slop is a tap, and the tap is the clickable's.
                if (!change.pressed || change.isConsumed) return@awaitEachGesture
                val moved = change.position - down.position
                if (moved.getDistance() < viewConfiguration.touchSlop) continue
                vertical = moved.y < 0f && abs(moved.x) < -moved.y * PULL_BIAS
                // Downwards has nothing to do on the bar, and nor has a pull
                // with no player to pull: left as they always were, a drag that
                // ends inside the bar still counts as its tap.
                if (!vertical && abs(moved.x) < abs(moved.y)) return@awaitEachGesture
                if (vertical && currentPull == null) return@awaitEachGesture
                change.consume()
                start = change
            }
            val slopped = start ?: return@awaitEachGesture

            if (!vertical) {
                rebound[0]?.cancel()
                val tracker = VelocityTracker()
                tracker.addPointerInputChange(down)
                tracker.addPointerInputChange(slopped)
                val threshold = (size.width * .18f).coerceIn(44.dp.toPx(), maxThreshold)
                var dragged = slopped.position.x - down.position.x
                val finished = try {
                    drag(pointer) { change ->
                        tracker.addPointerInputChange(change)
                        dragged += change.positionChange().x
                        if (!currentReduceMotion && !currentLocked) {
                            shift.floatValue = dragged.coerceIn(-threshold, threshold) * .18f
                        }
                        change.consume()
                    }
                } finally {
                    val from = shift.floatValue
                    if (currentReduceMotion || currentLocked || from == 0f) {
                        shift.floatValue = 0f
                    } else {
                        rebound[0] = scope.launch {
                            animate(from, 0f, animationSpec = spring(dampingRatio = .88f, stiffness = 520f)) { value, _ ->
                                shift.floatValue = value
                            }
                        }
                    }
                }
                if (!finished) return@awaitEachGesture
                val direction = trackSwipeDirection(dragged / density, tracker.calculateVelocity().x / density, threshold / density)
                when {
                    direction == 0 -> Unit
                    currentLocked -> currentOnBlocked()
                    direction < 0 -> currentOnNext()
                    else -> currentOnPrevious()
                }
                return@awaitEachGesture
            }

            val target = currentPull ?: return@awaitEachGesture
            settle[0]?.cancel()
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(down)
            tracker.addPointerInputChange(slopped)
            // The player gets all of it from the touch down, slop included, so
            // it starts out level with the finger. The bar starts from here,
            // from nothing: lifted by the slop as well, it jumped a few pixels
            // in one frame before it began to follow.
            target.drag(slopped.position.y - down.position.y)
            var pulled = 0f
            val finished = drag(pointer) { change ->
                val delta = change.positionChange().y
                change.consume()
                tracker.addPointerInputChange(change)
                pulled -= delta
                target.drag(delta)
                lift.floatValue = pullLift(pulled, liftEase)
            }
            target.release(
                if (finished) tracker.calculateVelocity().y.coerceIn(-maxVelocity, maxVelocity) else 0f,
            )
            // Let go, the bar springs home: under the player on its way up, or
            // in full view if the pull fell short and the player went back.
            val from = lift.floatValue
            if (currentReduceMotion) {
                lift.floatValue = 0f
                return@awaitEachGesture
            }
            settle[0] = scope.launch {
                animate(
                    initialValue = from,
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.86f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ) { value, _ -> lift.floatValue = value }
            }
        }
    }.graphicsLayer { translationY = -lift.floatValue; translationX = shift.floatValue }
}

/**
 * The mini player's cover as one end of the player opening and closing — see
 * [PlayerDock]. Shared by both mini-player materials.
 *
 * Reports where it is on being placed, and nothing more: the coordinates are
 * the same object for as long as the cover is on screen, and the player turns
 * them into a position only on the frames it is actually flying to them, so a
 * bar folding and unfolding on every scroll pays nothing for this.
 *
 * Stands aside while the player's own artwork is on its way to or from here.
 * Read at draw, off the sheet's offset — a layer property per frame of the
 * sheet's travel, never a recomposition of the bar.
 */
@Composable
internal fun Modifier.playerDockArt(dock: PlayerDock?, corner: Dp): Modifier {
    if (dock == null) return this
    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(dock) {
        onDispose { placed[0]?.let(dock::releaseMiniArt) }
    }
    return this
        .onPlaced { coordinates ->
            placed[0] = coordinates
            dock.reportMiniArt(coordinates, corner)
        }
        .graphicsLayer { alpha = if (dock.coversMiniArt) 0f else 1f }
}

/** The mini player's cover for a music video: 16:9 at the cover's 40dp height. */
private val VIDEO_ART_WIDTH = 71.dp

/** Frosted mini player that rides just above the floating tab bar. */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun MiniPlayer(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    hazeState: HazeState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    /** @see moe.susil.sonora.data.listentogether.ListenTogether.State.controlsLocked */
    controlsLocked: Boolean = false,
    onBlockedControl: () -> Unit = {},
    /** Where the player's artwork lands when it closes into this bar. */
    dock: PlayerDock? = null,
    /** Dragging the bar up into the player. */
    pull: MiniPlayerPull? = null,
    /** False while the expanded player covers this bar. */
    animationsActive: Boolean = true,
    modifier: Modifier = Modifier,
    autoMixArtwork: (@Composable (String?, Modifier) -> Unit)? = null,
    allowTransportWhileLoading: Boolean = true,
) {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val nextMotion = rememberPlayerSkipMotion(active = animationsActive, reduceMotion = reduceAnimation || lightweightMotion)
    val playPauseMotion = rememberPlayerPlayPauseMotion(
        isPlaying = isPlaying,
        active = animationsActive && !isLoading,
        reduceMotion = reduceAnimation || lightweightMotion,
    )
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val shape = if (tokens.isMaterialYou) tokens.chromeShape else tokens.pillShape
    val artCorner = if (tokens.isMaterialYou) tokens.thumbnailRadius else ART_CORNER
    val shadowColor = tokens.shadowColor(MaterialTheme.colorScheme.background)
    val scheme = MaterialTheme.colorScheme
    val borderColor = if (tokens.isBrutalist) scheme.outline else scheme.outline.copy(alpha = .38f)
    val playFill = when {
        tokens.isMaterialYou -> scheme.primary
        tokens.isBrutalist -> tokens.brutalistAccentAt(0, scheme.background)
        else -> Color.Transparent
    }
    val playInk = when {
        tokens.isMaterialYou -> scheme.onPrimary
        tokens.isBrutalist -> tokens.brutalistOnAccent(playFill)
        else -> scheme.onSurface
    }
    val borderWidth = if (tokens.isBrutalist) tokens.borderWidth else 0.5.dp
    Box(
        modifier = modifier
            .padding(horizontal = BAR_GUTTER)
            // Ahead of the surface, so a pull lifts the whole of it, frost and all.
            .miniPlayerGestures(
                pull = pull,
                onNext = {
                    haptics.play(Haptic.SkipNext)
                    onNext()
                },
                onPrevious = {
                    haptics.play(Haptic.SkipPrevious)
                    onPrevious()
                },
                locked = controlsLocked,
                onBlocked = onBlockedControl,
            )
            .let { mod ->
                if (tokens.isBrutalist) {
                    // The capsule's radius is half its height, not the card radius.
                    mod.brutalistHardShadow(tokens.hardShadowOffset, shadowColor, 999.dp)
                } else mod
            }
            .clip(shape)
            .then(
                if (reduceDynamicBlur || tokens.disableBlur) {
                    Modifier.background(if (tokens.isMaterialYou) androidx.compose.ui.graphics.lerp(
                        MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.primaryContainer, .38f,
                    ) else MaterialTheme.colorScheme.surface)
                } else {
                    Modifier.optimizedHazeEffect(
                        state = hazeState,
                        style = HazeMaterials.thin(MaterialTheme.colorScheme.surface),
                    )
                },
            )
            .then(if (tokens.isMaterialYou) Modifier else Modifier.border(borderWidth, borderColor, shape))
            // Deliberately silent: the whole bar is the target, so it catches
            // stray taps meant for the page behind it, and the sheet rising is
            // its own confirmation. The glyphs on it still buzz.
            .clickable(onClickLabel = stringResource(R.string.open_now_playing), onClick = onExpand),
    ) {
        val rowWidth = remember { mutableIntStateOf(0) }
        val density = LocalDensity.current
        val motionEnabled = animationsActive && !reduceAnimation && !lightweightMotion
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { rowWidth.intValue = it.width }
                .padding(
                    horizontal = ROW_PADDING_HORIZONTAL,
                    vertical = ROW_PADDING_VERTICAL,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // A music video plays here at its own 16:9, as the web player's
            // mini player does, rather than cropped into the square cover.
            val showsPicture = song.isVideo && MusicOnlyPlayback.showsPicture(song.videoId)
            val artWidth by animateDpAsState(
                targetValue = if (showsPicture && !VideoThumbnails.square) VIDEO_ART_WIDTH else MidnightTokens.miniPlayerArtworkSize,
                animationSpec = if (reduceAnimation || lightweightMotion || !animationsActive) snap() else tween(180),
                label = "miniArtWidth",
            )
            Box(
                modifier = Modifier
                    .size(width = artWidth, height = MidnightTokens.miniPlayerArtworkSize)
                    .playerDockArt(dock, artCorner)
                    .clip(RoundedCornerShape(artCorner))
                    .thumbnailBorder(RoundedCornerShape(artCorner))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                MiniPlayerArtwork(song, autoMixArtwork, reduceMotion = reduceAnimation || lightweightMotion)
                // A music video keeps playing in the cover's place, cropped to
                // it, as the web player's mini player does — the full player,
                // when it is up, takes the picture over.
                if (showsPicture) {
                    AndroidMusicVideo(
                        videoId = song.videoId,
                        fit = false,
                        onRenderedChanged = {},
                        modifier = Modifier.fillMaxSize(),
                        priority = 0,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            MiniTrackLines(
                song = song, modifier = Modifier.weight(1f), primary = scheme.onSurface,
                secondary = scheme.onSurfaceVariant,
                animateChanges = motionEnabled,
                timer = if (animationsActive) sleepTimerStatus()?.toString() else null,
            )
            // Reserve room for long titles, video covers and larger system type.
            val minimumWidth = with(density) {
                (artWidth + GLYPH_SLOT * 3 + 48.dp + 108.dp * fontScale.coerceAtLeast(1f)).roundToPx()
            }
            if (rowWidth.intValue >= minimumWidth) {
                MiniPreviousControl(controlsLocked, scheme.onSurface, motionEnabled, onPrevious)
            }
            val showLoading = shouldShowPlaybackLoading(isLoading, isPlaying, allowTransportWhileLoading)
            val transportEnabled = !isLoading || allowTransportWhileLoading
            val actionLabel = stringResource(if (isPlaying) R.string.pause else R.string.play)
            IconButton(
                onClick = {
                    haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                    if (!showLoading) playPauseMotion.onTap()
                    onPlayPause()
                },
                enabled = transportEnabled,
                modifier = Modifier.size(GLYPH_SLOT).then(
                    Modifier.background(playFill, if (tokens.isMaterialYou && isPlaying) tokens.fieldShape else tokens.pillShape),
                ),
            ) {
                if (showLoading) {
                    PlaybackLoadingGlyph(
                        tint = playInk,
                        size = 22.dp,
                        strokeWidth = 2.dp,
                        actionLabel = actionLabel.takeIf { transportEnabled },
                    )
                } else {
                    PlayerPlayPauseGlyph(
                        motion = playPauseMotion,
                        play = Icons.Rounded.PlayArrow,
                        pause = Icons.Rounded.Pause,
                        playPainter = rememberVectorPainter(Icons.Rounded.PlayArrow),
                        pausePainter = rememberVectorPainter(Icons.Rounded.Pause),
                        contentDescription = actionLabel,
                        tint = playInk,
                        modifier = Modifier.size(GLYPH_SIZE),
                    )
                }
            }
            Spacer(Modifier.width(TRANSPORT_GAP))
            // Faded and inert rather than removed while the host holds the
            // controls, so the bar keeps its shape — see [controlsLocked].
            IconButton(
                onClick = {
                    haptics.play(Haptic.SkipNext)
                    nextMotion.onTap()
                    onNext()
                },
                enabled = !controlsLocked,
                modifier = Modifier.size(GLYPH_SLOT),
            ) {
                MiniPlayerNextGlyph(
                    motion = nextMotion,
                    tint = MaterialTheme.colorScheme.onBackground
                        .copy(alpha = if (controlsLocked) 0.3f else 1f),
                )
            }
        }
    }
}

@Composable
internal fun MiniPlayerArtwork(
    song: Song,
    autoMixArtwork: (@Composable (String?, Modifier) -> Unit)?,
    reduceMotion: Boolean,
) {
    val model = rememberRemoteArtworkUrl(song)?.artworkAt(ROW_ART_PX)
    val modifier = Modifier.fillMaxSize()
    if (autoMixArtwork != null) {
        autoMixArtwork(model, modifier)
    } else {
        // Respect the loader's low-memory policy, and don't change the
        // image request just because the expanded player covers this bar.
        val context = LocalContext.current
        val request = remember(context, model, reduceMotion) {
            if (reduceMotion) ImageRequest.Builder(context).data(model).crossfade(false).build() else model
        }
        AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    }
}

/**
 * The full player's skip-forward glyph, at the mini player's scale.
 *
 * Sized against the play glyph beside it the way the full player sizes it
 * against its own play button — about half as wide again and two thirds as
 * tall — and squashed by the same 0.85, so the two players' next buttons
 * read as one glyph at two sizes. Shared with the glass bar's docked player.
 */
@Composable
internal fun MiniPlayerNextGlyph(tint: Color, motion: PlayerSkipMotion) {
    PlayerSkipGlyph(
        motion = motion,
        contentDescription = stringResource(R.string.widget_next),
        tint = tint,
        modifier = Modifier
            .size(NEXT_GLYPH_SIZE)
            .graphicsLayer { scaleY = 0.85f },
    )
}

private val NEXT_GLYPH_SIZE = 25.dp

/** Both floating and docked players keep a single artwork anchor for the sheet. */
@Composable
internal fun MiniTrackLines(
    song: Song,
    modifier: Modifier,
    primary: Color,
    secondary: Color,
    animateChanges: Boolean,
    compact: Boolean = false,
    timer: String? = null,
) {
    val titleStyle = MaterialTheme.typography.bodyMedium.copy(
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        fontSize = if (compact) 13.sp else 15.sp,
        lineHeight = if (compact) 18.sp else 20.sp,
    )
    val subtitleStyle = MaterialTheme.typography.bodySmall.copy(
        fontSize = if (compact) 12.sp else 13.sp,
        lineHeight = if (compact) 16.sp else 18.sp,
    )
    val lines: @Composable (Song) -> Unit = { track ->
        Column(Modifier.fillMaxWidth()) {
            ExplicitSongTitle(
                song = track, style = titleStyle, color = primary, badgeColor = secondary,
                fadeOverflow = true, fadeWidth = 16.dp,
            )
            val subtitle = remember(track.artist, track.albumName, compact) {
                val album = track.albumName.orEmpty().trim()
                when {
                    compact || album.isBlank() || album.equals(track.artist, ignoreCase = true) -> track.artist
                    track.artist.isBlank() -> album
                    else -> "${track.artist} · $album"
                }
            }
            if (timer != null || subtitle.isNotBlank()) {
                FadingLine(fadeWidth = 16.dp, style = subtitleStyle, color = secondary,
                    text = if (timer == null) subtitle else "☾ $timer  ·  $subtitle")
            }
        }
    }
    if (animateChanges) {
        AnimatedContent(
            targetState = song, contentKey = { it.videoId }, modifier = modifier,
            transitionSpec = {
                (fadeIn(tween(165)) + slideInVertically(tween(210)) { it / 4 }) togetherWith
                    (fadeOut(tween(100)) + slideOutVertically(tween(150)) { -it / 4 })
            },
            label = "Mini track",
        ) { track -> lines(track) }
    } else Box(modifier) { lines(song) }
}

@Composable
internal fun MiniPreviousControl(
    locked: Boolean, tint: Color, motionEnabled: Boolean, onPrevious: () -> Unit,
) {
    val haptics = rememberHaptics()
    val motion = rememberPlayerSkipMotion(active = motionEnabled, reduceMotion = !motionEnabled)
    IconButton(
        onClick = {
            haptics.play(Haptic.SkipPrevious)
            motion.onTap()
            onPrevious()
        },
        enabled = !locked,
        modifier = Modifier.size(GLYPH_SLOT),
    ) {
        PlayerSkipGlyph(
            motion = motion, contentDescription = stringResource(R.string.widget_previous),
            tint = if (locked) tint.copy(alpha = .3f) else tint,
            modifier = Modifier.size(NEXT_GLYPH_SIZE).graphicsLayer { scaleX = -1f; scaleY = .85f },
        )
    }
    Spacer(Modifier.width(TRANSPORT_GAP))
}
