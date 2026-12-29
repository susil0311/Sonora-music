package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import moe.susil.sonora.R
import moe.susil.sonora.data.ArtistPortraits
import moe.susil.sonora.data.YtMusicRepository
import moe.susil.sonora.data.aifilter.AiSongs
import moe.susil.sonora.data.canvas.CanvasArtwork
import moe.susil.sonora.data.canvas.CanvasRepository
import moe.susil.sonora.data.canvas.CanvasSource
import moe.susil.sonora.data.innertube.InnertubeParser
import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.LikeStatus
import moe.susil.sonora.data.model.SearchFilter
import moe.susil.sonora.data.model.SearchResult
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.artworkAt
import moe.susil.sonora.data.preview.ItunesPreview
import moe.susil.sonora.data.preview.ItunesPreviews
import moe.susil.sonora.data.preview.LicensedPreviewVideo
import moe.susil.sonora.data.preview.LicensedPreviewVideoCatalog
import moe.susil.sonora.data.preview.matchLicensedPreviewVideo
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.ui.components.LocalAppBackdrop
import moe.susil.sonora.ui.components.backdrop.backdrops.layerBackdrop
import moe.susil.sonora.ui.components.backdrop.backdrops.rememberLayerBackdrop
import moe.susil.sonora.ui.components.isGlassSupported
import moe.susil.sonora.ui.components.liquidGlass
import moe.susil.sonora.ui.components.menuFrost
import moe.susil.sonora.ui.components.optimizedHazeEffect
import moe.susil.sonora.ui.icons.SonoraIcons
import moe.susil.sonora.ui.player.AndroidCanvasArtworkPlayer
import moe.susil.sonora.ui.player.CanvasContentMode
import moe.susil.sonora.ui.player.artistCredits
import androidx.compose.ui.platform.LocalView
import moe.susil.sonora.ui.rememberIsForeground
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.theme.brutalistHardShadow
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Isolated clip player interface used by Preview reels so previewing never
 * touches Sonora's main playback queue or listening history.
 */
interface ClipPlayer {
    fun play(url: String)
    fun prefetch(url: String)
    fun retainPrefetch(urls: Set<String>) = Unit
    fun ready(url: String)
    fun setPaused(paused: Boolean)
    fun setMuted(muted: Boolean)
    val positionMs: Long
    val ended: Boolean
    val failed: Boolean get() = false
    val activelyPlaying: Boolean get() = positionMs >= 0 && !ended && !failed
    fun release()
}

/** One Preview reel card: song metadata, optional motion Canvas clip, and iTunes 30s audio clip. */
internal class PreviewItem(val song: Song, val video: CanvasArtwork?, val preview: ItunesPreview)

/** Match the picture to the reel and honour the existing motion artwork preferences. */
internal fun previewMotionAllowed(
    animatedCanvas: Boolean,
    lightweightMotion: Boolean,
    metered: Boolean?,
    allowMetered: Boolean,
): Boolean = animatedCanvas && !lightweightMotion && (metered != true || allowMetered)

internal fun previewMotionAllowedNow(): Boolean = previewMotionAllowed(
    AppSettings.animatedCanvas.value,
    AppSettings.lightweightMotion.value,
    AppSettings.meteredConnection.value,
    AppSettings.canvasOverCellular.value,
)

internal fun CanvasArtwork.matchesPreview(song: Song, spotifyDisabled: Boolean): Boolean =
    !(spotifyDisabled && source == CanvasSource.SPOTIFY) &&
        matches(song.title, song.artist, song.albumName)

/** Keep discovery order within each group and never drop a playable audio preview. */
internal fun <T> previewVideoOrder(
    items: List<T>,
    preferMotion: Boolean,
    hasMotion: (T) -> Boolean,
): List<T> = if (preferMotion) items.sortedByDescending(hasMotion) else items

internal fun PreviewItem.hasPreviewMotion(): Boolean =
    video?.matchesPreview(song, AppSettings.disableSpotifyCanvas.value) == true

/** Use Sonora's existing matched artwork providers, not a Spotify-only lookup. */
internal suspend fun resolvePreviewCanvas(song: Song): CanvasArtwork? {
    if (!previewMotionAllowedNow()) return null
    return try {
        val result = CanvasRepository.cached(song)
            ?: withTimeoutOrNull(12_000) { CanvasRepository.canvasFor(song) }
        result?.takeIf {
            previewMotionAllowedNow() && it.matchesPreview(song, AppSettings.disableSpotifyCanvas.value)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

internal fun letterboxZoom(frame: ImageBitmap): Float? {
    val px = frame.toPixelMap()
    return letterboxZoom(px.width, px.height) { x, y -> px[x, y].let { maxOf(it.red, it.green, it.blue) } }
}

internal fun letterboxZoom(w: Int, h: Int, brightness: (Int, Int) -> Float): Float? {
    fun dark(y: Int) = (0 until w).all { x -> brightness(x, y) < 0.08f }
    val top = (0 until h).firstOrNull { !dark(it) } ?: return null
    val bottom = h - 1 - (h - 1 downTo 0).first { !dark(it) }
    val bar = minOf(top, bottom)
    return (h.toFloat() / (h - 2 * bar)).coerceIn(1f, 1.8f)
}

private val noPreviewAudio = ConcurrentHashMap<String, Boolean>()

internal suspend fun previewItem(song: Song): PreviewItem? {
    if (noPreviewAudio.containsKey(song.videoId)) return null
    val preview = ItunesPreviews.find(song)
    if (preview == null) {
        noPreviewAudio[song.videoId] = true
        return null
    }
    // Audio is ready without waiting for artwork providers. The warmer and
    // the visible reel resolve motion separately; cached art may appear at once.
    val canvas = CanvasRepository.cached(song)?.takeIf {
        previewMotionAllowedNow() && it.matchesPreview(song, AppSettings.disableSpotifyCanvas.value)
    }
    return PreviewItem(song, canvas, preview)
}

/** Filters out AI-generated songs regardless of the global toggle; Preview never promotes AI slop. */
internal suspend fun withoutAi(songs: List<Song>): List<Song> {
    withTimeoutOrNull(8_000) { AiSongs.check(songs.map { it.videoId }) }
    return songs.filterNot { AiSongs.isAi(it.videoId) }
}

private const val READY_BEHIND = 1
private const val READY_AHEAD = 2

internal const val PREVIEW_SEEDS = 15
internal const val PER_SEED = 6

private val VARIANT = Regex("(?i)\\b(sped ?up|speed ?up|slowed|reverb|lo-?fi|nightcore|8d audio)\\b")
internal fun isVariant(song: Song): Boolean = VARIANT.containsMatchIn(song.title)

private const val RECENTS_SHELF = "Recents"

fun previewSongs(shelves: List<HomeShelf>): List<Song> =
    shelves.asSequence()
        .filter { it.title != RECENTS_SHELF }
        .flatMap { it.items.asSequence() }
        .mapNotNull { item ->
            item.videoId?.let { Song(it, item.title, InnertubeParser.artistFromSubtitle(item.subtitle), item.thumbnailUrl, isVideo = item.isVideo) }
        }
        .distinctBy { it.videoId }
        .toList()

/**
 * Full-screen vertical Preview reels ported from Laya:
 * - Matched motion artwork with letterbox zoom detection (falls back to 1000px art)
 * - Dual-player instant 30-second iTunes clip playback
 * - Double-tap heart pop animation to like
 * - Tap to pause/resume
 * - Collapsible multi-artist avatar stack with cached YouTube Music artist photos
 * - Preference-aware frosted, solid or Liquid Glass action rail
 */
@Composable
fun PreviewScreen(
    shelves: List<HomeShelf>,
    clips: ClipPlayer,
    appPlaying: Boolean,
    onPauseApp: () -> Unit,
    likeStatuses: Map<String, LikeStatus>,
    onPlayFull: (Song) -> Unit,
    onToggleLike: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onShare: (Song) -> Unit,
    onMore: (Song) -> Unit,
    onOpenArtist: (browseId: String?, name: String) -> Unit,
    onClose: () -> Unit,
) {
    DisposableEffect(Unit) {
        PreviewFeed.open(shelves)
        onDispose { PreviewFeed.close() }
    }
    val unseenAtOpen = remember {
        val back = PreviewFeed.resume.also { PreviewFeed.resume = null }
        listOfNotNull(back) + previewVideoOrder(
            PreviewFeed.unseen().filter { it.song.videoId != back?.song?.videoId },
            AppSettings.previewVideoFirst.value && previewMotionAllowedNow(),
            { it.hasPreviewMotion() },
        )
    }
    var feed by remember { mutableStateOf(unseenAtOpen) }
    LaunchedEffect(Unit) {
        val shownBefore = PreviewFeed.shownIds()
        val have = feed.mapTo(HashSet()) { it.song.videoId }
        PreviewFeed.found.collect { all ->
            val byId = all.associateBy { it.song.videoId }
            // A warmer may finish motion after the audio-only reel was added.
            // Update its picture without replacing the audio URL or its position.
            val updated = feed.map { item ->
                val canvas = byId[item.song.videoId]?.video
                if (canvas != null && canvas != item.video) PreviewItem(item.song, canvas, item.preview)
                else item
            }
            val more = all.filter { it.song.videoId !in shownBefore && have.add(it.song.videoId) }
            if (updated != feed || more.isNotEmpty()) feed = updated + more
        }
    }
    val exhausted by PreviewFeed.exhausted.collectAsStateWithLifecycle()
    val pager = rememberPagerState { feed.size }

    LaunchedEffect(pager.settledPage, feed) {
        feed.getOrNull(pager.settledPage)?.let { PreviewFeed.shown(it.song.videoId) }
        PreviewFeed.ahead.value = feed.size - pager.settledPage - 1
    }

    var muted by rememberSaveable { mutableStateOf(false) }
    var userPaused by remember { mutableStateOf(false) }

    BackHandler(enabled = true, onBack = onClose)
    LockPortraitEffect()
    LaunchedEffect(muted) { clips.setMuted(muted) }

    val foreground = rememberIsForeground()
    val appWasQuiet = remember { booleanArrayOf(false) }
    LaunchedEffect(foreground, appPlaying) {
        if (!appPlaying) appWasQuiet[0] = true
        when {
            appPlaying && appWasQuiet[0] -> {
                userPaused = true
                clips.setPaused(true)
            }
            !userPaused -> clips.setPaused(!foreground || pager.isScrollInProgress)
        }
    }

    KeepScreenOnEffect(enabled = foreground && !userPaused && feed.isNotEmpty())
    DisposableEffect(clips) { onDispose { clips.release() } }

    val inView = feed.getOrNull(pager.settledPage)?.song?.videoId
    var audioStarted by remember(inView) { mutableStateOf(false) }
    val previewPaused = userPaused || !foreground || pager.isScrollInProgress
    val previewPausedNow by rememberUpdatedState(previewPaused)
    val foregroundNow by rememberUpdatedState(foreground)
    LaunchedEffect(inView, previewPaused) {
        if (inView != null) clips.setPaused(previewPaused)
    }
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val instantTransition by rememberUpdatedState(reduceMotion)
    val previewMetered by AppSettings.meteredConnection.collectAsStateWithLifecycle()
    val previewLightweight by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    // The standby deck owns the next clip. At most one further speculative
    // cache writer runs, never while paused, backgrounded or on metered data.
    val prefetchUrl = feed.getOrNull(pager.settledPage + 2)?.preview?.clipUrl
    LaunchedEffect(inView, prefetchUrl, previewPaused, previewMetered, previewLightweight) {
        val target = prefetchUrl?.takeIf { !previewPaused && previewMetered != true && !previewLightweight }
        clips.retainPrefetch(setOfNotNull(target))
        target?.let(clips::prefetch)
    }
    LaunchedEffect(inView) {
        val page = pager.settledPage
        val item = feed.getOrNull(page) ?: return@LaunchedEffect
        userPaused = appPlaying && appWasQuiet[0]
        if (AiSongs.isAi(item.song.videoId)) {
            if (page + 1 < feed.size) pager.scrollToPage(page + 1)
            return@LaunchedEffect
        }
        clips.play(item.preview.clipUrl)
        clips.setPaused(userPaused || !foreground || pager.isScrollInProgress)
        if (foreground && !userPaused && !previewLightweight && previewMetered != true) {
            feed.getOrNull(page + 1)?.preview?.clipUrl?.let(clips::ready)
        }
        var waited = 0L
        while (clips.positionMs < 0 && !clips.ended && !clips.failed && waited < 10_000) {
            delay(40)
            if (!previewPausedNow) waited += 40
        }
        val played = clips.positionMs >= 0
        audioStarted = played
        var heardMs = 0L
        var lastPosition = clips.positionMs
        var completed = false
        try {
            if (played) {
                while (!clips.ended && !clips.failed) {
                    delay(200)
                    val position = clips.positionMs
                    // Position advances only with actual media. Discard jumps
                    // and any interval spent dragging, paused or backgrounded.
                    if (!previewPausedNow && (clips.activelyPlaying || clips.ended) && lastPosition >= 0 && position >= 0) {
                        heardMs += (position - lastPosition).coerceIn(0L, 1_000L)
                    }
                    lastPosition = position
                }
                completed = clips.ended && !clips.failed
            }
        } finally {
            // A lifecycle exit or failed clip is neutral. Only an actual swipe
            // or natural completion is a preference signal.
            val skipped = pager.settledPage != page && foregroundNow
            if (played && (completed || skipped) && !clips.failed) {
                PreviewTaste.watched(item.song, heardMs, completed)
            }
        }
        // Do not start an automatic swipe while the user is paused or dragging.
        while (previewPausedNow) delay(100)
        if (page + 1 < feed.size) {
            if (instantTransition || AppSettings.lightweightMotion.value) pager.scrollToPage(page + 1)
            else pager.animateScrollToPage(page + 1)
        }
    }

    // Preview is floating chrome over artwork, in either design style. Read
    // the actual preferences: the app-wide Liquid Glass local is deliberately
    // disabled for most Brutalist page controls.
    val glassRequested by AppSettings.liquidGlass.collectAsStateWithLifecycle()
    val reduceBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val chromeMode = previewChromeMode(glassRequested, reduceBlur, isGlassSupported())
    val canvasEnabled by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val metered by AppSettings.meteredConnection.collectAsStateWithLifecycle()
    val canvasOverCellular by AppSettings.canvasOverCellular.collectAsStateWithLifecycle()
    val spotifyDisabled by AppSettings.disableSpotifyCanvas.collectAsStateWithLifecycle()
    val spotifyFirst by AppSettings.effectivePrioritizeSpotifyCanvas.collectAsStateWithLifecycle()
    val motionAllowed = previewMotionAllowed(canvasEnabled, lightweightMotion, metered, canvasOverCellular)
    val videoFirst by AppSettings.previewVideoFirst.collectAsStateWithLifecycle()
    val musicVideoFolder by AppSettings.previewMusicVideoFolderUri.collectAsStateWithLifecycle()
    val licensedHlsCatalogUrl by AppSettings.previewLicensedHlsCatalog.collectAsStateWithLifecycle()
    val licensedHlsVideos by key(licensedHlsCatalogUrl) {
        produceState(emptyList<LicensedPreviewVideo>(), foreground, motionAllowed) {
            if (!motionAllowed || licensedHlsCatalogUrl.isBlank()) {
                value = emptyList()
            } else if (foreground) {
                value = LicensedPreviewVideoCatalog.load(licensedHlsCatalogUrl)
            }
        }
    }
    val context = LocalContext.current.applicationContext
    val musicVideos by key(musicVideoFolder) {
        produceState(emptyList<PreviewMusicVideoFile>(), foreground, motionAllowed) {
            value = if (foreground && motionAllowed) loadPreviewMusicVideos(context, musicVideoFolder) else emptyList()
        }
    }
    val upcoming = feed.drop(pager.settledPage + 1).take(if (metered == true) 1 else READY_AHEAD)
    LaunchedEffect(videoFirst, motionAllowed, foreground, spotifyDisabled, spotifyFirst, upcoming.map { it.song.videoId }) {
        if (videoFirst && motionAllowed && foreground) {
            // Resolve metadata ahead without creating another decoder or downloading
            // additional video files. Actual rendering remains on the settled reel.
            for (item in upcoming) PreviewFeed.prewarmMotion(item)
        }
    }
    val screenBackdrop = rememberLayerBackdrop()
    val screenHaze = remember { HazeState() }
    val screenChrome = PreviewChrome(chromeMode, screenHaze)
    var screenFrame by remember(inView, chromeMode, motionAllowed) { mutableStateOf<ImageBitmap?>(null) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // Record a Compose-only proxy for the header, not the pager's native
        // TextureView. Replaying a recorded TextureView can hide or stall video.
        // A small sampled frame follows the clip when frost/glass is in use.
        if (chromeMode != PreviewChromeMode.SOLID) {
            val item = feed.getOrNull(pager.settledPage)
            Box(
                Modifier.fillMaxSize().then(previewBackdropSource(chromeMode, screenBackdrop, screenHaze))
                    .background(Color.Black),
            ) {
                val frame = screenFrame
                if (frame != null) {
                    Image(frame, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else if (item != null) {
                    AsyncImage(
                        model = item.preview.artworkUrl ?: item.song.artworkAt(1200),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                PreviewScrim()
            }
        }
        VerticalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = maxOf(READY_BEHIND, READY_AHEAD),
            key = { feed[it].song.videoId },
        ) { page ->
            val item = feed[page]
            val song = item.song
            val directVideo = remember(musicVideos, song.videoId, song.title, song.artist, song.isVideo) {
                directPreviewMusicVideo(musicVideos, song)
            }
            val resolveVideoMetadata = foreground && motionAllowed && (
                page == pager.settledPage ||
                    (videoFirst && page > pager.settledPage && page <= pager.settledPage + (if (metered == true) 1 else READY_AHEAD))
                )
            val matchedFile by key(musicVideos, song.videoId, song.title, song.artist, song.isVideo, song.localUri) {
                produceState(directVideo, resolveVideoMetadata) {
                    if (resolveVideoMetadata) {
                        value = existingPreviewVideoDocument(context, song) ?: value
                            ?: resolvePreviewMusicVideo(musicVideos, song)
                    }
                }
            }
            val matchingMusicVideo = remember(matchedFile, song.title, song.artist, song.albumName) {
                matchedFile?.let {
                    CanvasArtwork(url = it.uri, title = song.title, artist = song.artist, album = song.albumName)
                }
            }
            val licensedHlsVideo = remember(licensedHlsVideos, song.videoId, song.title, song.artist, song.isVideo, matchedFile) {
                val verifiedVideoId = if (licensedHlsVideos.isEmpty() || song.isVideo) null else
                    YtMusicRepository.cachedVideoVersion(song.videoId)
                        ?.takeIf { previewVideoMetadataMatches(song, it) }?.videoId
                matchLicensedPreviewVideo(licensedHlsVideos, song, verifiedVideoId)
            }
            PreviewPage(
                song = song,
                video = item.video,
                musicVideo = matchingMusicVideo,
                licensedHlsVideo = licensedHlsVideo,
                artwork = item.preview.artworkUrl ?: song.artworkAt(1200),
                active = page == pager.settledPage,
                motionAllowed = motionAllowed,
                spotifyDisabled = spotifyDisabled,
                spotifyFirst = spotifyFirst,
                userPaused = userPaused || !foreground,
                motionPaused = previewPaused || !audioStarted,
                chromeMode = chromeMode,
                onMotionFrame = { frame ->
                    if (page == pager.settledPage) screenFrame = frame
                },
                liked = likeStatuses[song.videoId] == LikeStatus.LIKE,
                onTap = {
                    userPaused = !userPaused
                    if (!userPaused) onPauseApp()
                    clips.setPaused(userPaused)
                },
                onPlayFull = { PreviewTaste.reacted(song, 4.0); onPlayFull(song) },
                onToggleLike = {
                    PreviewTaste.reacted(song, if (likeStatuses[song.videoId] == LikeStatus.LIKE) -2.0 else 3.0)
                    onToggleLike(song)
                },
                onAddToPlaylist = { PreviewTaste.reacted(song, 3.0); onAddToPlaylist(song) },
                onShare = { PreviewTaste.reacted(song, 3.0); onShare(song) },
                onMore = { onMore(song) },
                onOpenArtist = { id, name ->
                    PreviewTaste.reacted(song, 2.0)
                    PreviewFeed.resume = item
                    onOpenArtist(id, name)
                },
            )
        }

        if (feed.isEmpty() && !exhausted) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(color = Color.White)
                Text(stringResource(R.string.preview_loading), color = Color.White.copy(alpha = 0.78f), fontSize = 14.sp)
            }
        } else if (feed.isEmpty()) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(voiceText(VoiceLine.PREVIEW_EMPTY, stringResource(R.string.preview_empty)), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(voiceText(VoiceLine.PREVIEW_EMPTY_HINT, stringResource(R.string.preview_empty_hint)), color = Color.White.copy(alpha = 0.68f), fontSize = 13.sp)
            }
        }

        CompositionLocalProvider(LocalAppBackdrop provides screenBackdrop) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), onClose, screenChrome)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.preview_tab), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.preview_swipe_hint),
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RoundButton(
                    if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    stringResource(if (muted) R.string.preview_unmuted else R.string.preview_muted),
                    onClick = { muted = !muted },
                    chrome = screenChrome,
                )
            }
        }
    }
}

@Composable
private fun PreviewPage(
    song: Song,
    video: CanvasArtwork?,
    musicVideo: CanvasArtwork?,
    licensedHlsVideo: LicensedPreviewVideo?,
    artwork: String?,
    active: Boolean,
    motionAllowed: Boolean,
    spotifyDisabled: Boolean,
    spotifyFirst: Boolean,
    userPaused: Boolean,
    motionPaused: Boolean,
    chromeMode: PreviewChromeMode,
    onMotionFrame: (ImageBitmap?) -> Unit,
    liked: Boolean,
    onTap: () -> Unit,
    onPlayFull: () -> Unit,
    onToggleLike: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShare: () -> Unit,
    onMore: () -> Unit,
    onOpenArtist: (String?, String) -> Unit,
) {
    val pageBackdrop = rememberLayerBackdrop()
    val pageHaze = remember { HazeState() }
    val pageChrome = PreviewChrome(chromeMode, pageHaze)
    var resolvedVideo by remember(song.videoId, motionAllowed, spotifyDisabled, spotifyFirst) {
        mutableStateOf<CanvasArtwork?>(null)
    }
    val preparedVideo = video?.takeIf { it.matchesPreview(song, spotifyDisabled) }
    var canvasLookupComplete by remember(song.videoId, motionAllowed, spotifyDisabled, spotifyFirst) {
        mutableStateOf(false)
    }
    val licensedArtwork = remember(licensedHlsVideo, song.title, song.artist, song.albumName) {
        licensedHlsVideo?.let {
            CanvasArtwork(url = it.hlsUrl, title = song.title, artist = song.artist, album = song.albumName)
        }
    }
    LaunchedEffect(active, motionAllowed, spotifyDisabled, spotifyFirst, song.videoId, song.albumName, preparedVideo, musicVideo?.url, licensedArtwork?.url) {
        if (active && motionAllowed) {
            resolvedVideo = resolvedVideo ?: preparedVideo ?: if (musicVideo != null || licensedArtwork != null) {
                // A known playable fallback should not sit behind a slow catalogue lookup.
                withTimeoutOrNull(3_500L) { resolvePreviewCanvas(song) }
            } else resolvePreviewCanvas(song)
            canvasLookupComplete = true
        }
    }
    var rejectedUrls by remember(song.videoId, motionAllowed, spotifyDisabled, spotifyFirst) {
        mutableStateOf(emptySet<String>())
    }
    var heldMusicVideoUrl by remember(song.videoId, active) { mutableStateOf<String?>(null) }
    val canvas = (resolvedVideo ?: preparedVideo)
        ?.takeIf { it.matchesPreview(song, spotifyDisabled) && it.url !in rejectedUrls }
    val fallbacks = listOfNotNull(licensedArtwork, musicVideo).filter { it.url !in rejectedUrls }.distinctBy { it.url }
    val fallback = fallbacks.firstOrNull { it.url == heldMusicVideoUrl } ?: fallbacks.firstOrNull()
    // Canvas, licensed online video, selected local video, then still artwork.
    // Once a video has rendered, don't swap it midway through the reel.
    val motion = if (active && motionAllowed) {
        previewVisualChoice(canvas, fallback, canvasLookupComplete, fallback != null && heldMusicVideoUrl == fallback.url)
    } else null
    val playsLicensedHls = motion != null && motion.url == licensedArtwork?.url
    var renderedMotion by remember(motion?.url) { mutableStateOf(false) }
    LaunchedEffect(motion?.url, motionPaused, renderedMotion, fallback?.url) {
        // An unavailable Canvas must not permanently prevent the matched video.
        // Leave the existing Canvas timing unchanged when no alternative exists.
        if (motion != null && fallback != null && !motionPaused && !renderedMotion) {
            delay(6_000)
            if (!renderedMotion) rejectedUrls = rejectedUrls + motion.url
        }
    }
    var backdropFrame by remember(motion?.url, chromeMode) { mutableStateOf<ImageBitmap?>(null) }
    val reportFrame by rememberUpdatedState(onMotionFrame)
    LaunchedEffect(active, motion?.url, chromeMode) {
        if (active) reportFrame(null)
    }

    Box(Modifier.fillMaxSize().clipToBounds()) {
        // The source for frosted or glass controls contains still art / small
        // frame samples only. The actual TextureView is a sibling, never
        // recorded inside either the page or header's backdrop layer.
        Box(
            Modifier.fillMaxSize().then(previewBackdropSource(chromeMode, pageBackdrop, pageHaze))
                .background(Color.Black),
        ) {
            val frame = backdropFrame
            if (frame != null) {
                Image(frame, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                AsyncImage(
                    model = artwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (motion != null) {
            key(motion.url, playsLicensedHls) {
                var zoom by remember { mutableStateOf<Float?>(null) }
                var looks by remember { mutableIntStateOf(0) }
                val scale by animateFloatAsState(zoom ?: 1f, label = "previewZoom")
                val sampleBackdrop = chromeMode != PreviewChromeMode.SOLID
                AndroidCanvasArtworkPlayer(
                    canvas = motion,
                    isPlaying = !motionPaused,
                    // For non-now-playing artwork the renderer otherwise loops
                    // independently; Preview's pause should stop the motion too.
                    pausedForTransition = motionPaused,
                    contentMode = CanvasContentMode.CROP,
                    licensedPreviewHls = playsLicensedHls,
                    startPositionMs = if (playsLicensedHls) licensedHlsVideo?.startMs ?: 0L else 0L,
                    onRenderedChanged = { rendered ->
                        renderedMotion = rendered
                        if (rendered && fallbacks.any { it.url == motion.url }) heldMusicVideoUrl = motion.url
                        if (!rendered) {
                            backdropFrame = null
                            reportFrame(null)
                        }
                    },
                    onPlaybackFailed = {
                        rejectedUrls = rejectedUrls + motion.url
                        backdropFrame = null
                        reportFrame(null)
                    },
                    onFrameCaptured = { frame ->
                        if (looks < 4) {
                            looks++
                            letterboxZoom(frame)?.let { z -> zoom = minOf(zoom ?: z, z) }
                        }
                        if (sampleBackdrop) {
                            backdropFrame = frame
                            reportFrame(frame)
                        }
                    },
                    refreshFrameEveryMs = if (!motionPaused && (sampleBackdrop || looks < 4)) 2_000L else null,
                    frameCapturePx = 96,
                    modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale },
                )
            }
        }
        PreviewScrim()

        CompositionLocalProvider(LocalAppBackdrop provides pageBackdrop) {
            val hearts = remember { mutableStateListOf<HeartBurst>() }
            val tap by rememberUpdatedState(onTap)
            val isLiked by rememberUpdatedState(liked)
            val like by rememberUpdatedState(onToggleLike)
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    var next = 0
                    detectTapGestures(
                        onTap = { tap() },
                        onDoubleTap = { at ->
                            hearts += HeartBurst(next++, at, Random.nextInt(-15, 16).toFloat())
                            if (!isLiked) like()
                        },
                    )
                },
            )
            AnimatedVisibility(
                visible = active && userPaused,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(Modifier.size(64.dp).previewControlSurface(pageChrome), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, stringResource(R.string.play), tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            song.title,
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 32.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(10.dp))
                        PreviewArtists(song, onOpenArtist)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        RoundButton(
                            if (liked) SonoraIcons.HeartFilled else SonoraIcons.Heart,
                            stringResource(R.string.like),
                            onToggleLike,
                            pageChrome,
                            tint = if (liked) Color(0xFFFF375F) else Color.White,
                        )
                        RoundButton(Icons.Rounded.AddCircleOutline, stringResource(R.string.add_to_playlist), onAddToPlaylist, pageChrome)
                        RoundButton(Icons.Rounded.IosShare, stringResource(R.string.share), onShare, pageChrome)
                        RoundButton(Icons.Rounded.MoreHoriz, stringResource(R.string.more), onMore, pageChrome)
                    }
                }
                Spacer(Modifier.height(18.dp))
                val tokens = LocalDesignTokens.current
                val ctaShape = if (tokens.isBrutalist) RoundedCornerShape(tokens.cardRadius) else RoundedCornerShape(28.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(ctaShape)
                        .background(Color.White)
                        .clickable(onClick = onPlayFull),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.preview_play_full),
                        color = Color.Black,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            hearts.forEach { burst -> key(burst.id) { HeartPop(burst) { hearts.remove(burst) } } }
        }
    }
}

@Composable
private fun PreviewScrim() {
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.55f),
                0.2f to Color.Transparent,
                0.55f to Color.Transparent,
                1f to Color.Black.copy(alpha = 0.82f),
            ),
        ),
    )
}

private fun previewBackdropSource(
    mode: PreviewChromeMode,
    backdrop: moe.susil.sonora.ui.components.backdrop.backdrops.LayerBackdrop,
    haze: HazeState,
): Modifier = when (mode) {
    PreviewChromeMode.LIQUID_GLASS -> Modifier.layerBackdrop(backdrop)
    PreviewChromeMode.FROSTED -> Modifier.hazeSource(haze)
    PreviewChromeMode.SOLID -> Modifier
}

private class HeartBurst(val id: Int, val at: Offset, val tilt: Float)

@Composable
private fun HeartPop(burst: HeartBurst, onDone: () -> Unit) {
    val scale = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        scale.animateTo(1.2f, tween(140, easing = FastOutSlowInEasing))
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
        delay(220)
        launch { rise.animateTo(-90f, tween(320, easing = FastOutLinearInEasing)) }
        launch { scale.animateTo(0.6f, tween(320)) }
        alpha.animateTo(0f, tween(320))
        onDone()
    }
    val half = with(LocalDensity.current) { (HEART_SIZE / 2).roundToPx() }
    Icon(
        SonoraIcons.HeartFilled,
        contentDescription = null,
        tint = Color(0xFFFF375F),
        modifier = Modifier
            .offset { IntOffset(burst.at.x.roundToInt() - half, burst.at.y.roundToInt() - half) }
            .size(HEART_SIZE)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
                translationY = rise.value.dp.toPx()
                rotationZ = burst.tilt
            },
    )
}

private val HEART_SIZE = 110.dp

@Composable
private fun PreviewArtists(song: Song, onOpenArtist: (String?, String) -> Unit) {
    val credits = remember(song) { artistCredits(song.artist, song.artists, song.artistId) }
    if (credits.isEmpty()) return
    var open by remember(song.videoId) { mutableStateOf(false) }
    Column {
        AnimatedVisibility(open) {
            Column(Modifier.padding(bottom = 8.dp)) {
                credits.forEach { credit ->
                    Row(
                        Modifier.clickable { onOpenArtist(credit.browseId, credit.name) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArtistAvatar(credit.browseId, credit.name)
                        Spacer(Modifier.width(10.dp))
                        Text(credit.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        Row(
            Modifier.clickable {
                val only = credits.singleOrNull()
                if (only != null) onOpenArtist(only.browseId, only.name) else open = !open
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(!open) {
                Row {
                    Box {
                        credits.take(3).forEachIndexed { i, credit ->
                            ArtistAvatar(credit.browseId, credit.name, Modifier.offset(x = (i * 20).dp))
                        }
                    }
                    Spacer(Modifier.width((10 + 20 * (credits.take(3).size - 1)).dp))
                }
            }
            Text(
                credits.joinToString(", ") { it.name },
                color = Color.White.copy(alpha = 0.84f),
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (credits.size > 1) {
                Icon(
                    Icons.Rounded.KeyboardArrowUp,
                    null,
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(start = 6.dp).graphicsLayer { rotationZ = if (open) 180f else 0f },
                )
            }
        }
    }
}

private val foundPhotos = mutableMapOf<String, String>()

@Composable
private fun ArtistAvatar(browseId: String?, name: String, modifier: Modifier = Modifier) {
    val cached = remember(browseId, name) {
        browseId?.let { ArtistPortraits.cached(it) } ?: foundPhotos[name]
    }
    val photo by produceState(cached, name) {
        if (value == null) {
            value = runCatching {
                YtMusicRepository.search(name, SearchFilter.ARTISTS).getOrNull()
                    ?.filterIsInstance<SearchResult.Browse>()
                    ?.firstOrNull()?.item
                    ?.takeIf { it.title.equals(name, ignoreCase = true) }
                    ?.thumbnailUrl
            }.getOrNull()?.also { foundPhotos[name] = it }
        }
    }
    Box(
        modifier.size(32.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.5.dp, Color.Black.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.take(1).uppercase(),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        AsyncImage(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

internal enum class PreviewChromeMode { FROSTED, SOLID, LIQUID_GLASS }

internal fun previewChromeMode(
    glassRequested: Boolean,
    reduceBlur: Boolean,
    glassSupported: Boolean,
): PreviewChromeMode = when {
    reduceBlur -> PreviewChromeMode.SOLID
    glassRequested && glassSupported -> PreviewChromeMode.LIQUID_GLASS
    else -> PreviewChromeMode.FROSTED
}

private data class PreviewChrome(val mode: PreviewChromeMode, val haze: HazeState)

@Composable
private fun RoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    chrome: PreviewChrome,
    tint: Color = Color.White,
) {
    Box(
        Modifier.size(54.dp).previewControlSurface(chrome).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(25.dp))
    }
}

// White glyphs sit on dark chrome in every theme. A light-theme haze
// fallback must not be able to paint a white circle behind a white glyph.
private val PreviewControlFill = Color(0xFF242428)
private val PreviewControlEdge = Color.White.copy(alpha = 0.22f)
internal val PreviewControlScrim = PreviewControlFill.copy(alpha = 0.72f)

@OptIn(ExperimentalHazeApi::class)
@Composable
private fun Modifier.previewControlSurface(chrome: PreviewChrome): Modifier =
    clip(CircleShape).then(
        when (chrome.mode) {
            PreviewChromeMode.SOLID -> Modifier.background(PreviewControlFill)
            PreviewChromeMode.FROSTED -> Modifier.optimizedHazeEffect(
                chrome.haze,
                menuFrost(PreviewControlFill, alpha = 0.10f),
            ) {
                // Each page has its own source beside the rail, not around it.
                canDrawArea = { true }
            }.background(PreviewControlScrim)
            PreviewChromeMode.LIQUID_GLASS -> Modifier.liquidGlass(
                CircleShape,
                surfaceTint = Color.Transparent,
                floatingChrome = true,
            ).background(PreviewControlScrim)
        },
    ).border(1.dp, PreviewControlEdge, CircleShape)

/** Home screen banner card to jump directly into Preview reels. */
@Composable
fun PreviewHomeCard(previews: List<Song>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = LocalDesignTokens.current
    val scheme = MaterialTheme.colorScheme
    val shape = if (tokens.isBrutalist) RoundedCornerShape(tokens.cardRadius) else RoundedCornerShape(20.dp)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = if (tokens.isBrutalist) 16.dp else 20.dp, vertical = 8.dp)
            .then(
                if (tokens.isBrutalist) {
                    Modifier.brutalistHardShadow(tokens.hardShadowOffset * .65f, tokens.shadowColor(scheme.background), tokens.cardRadius)
                } else Modifier,
            )
            .clip(shape)
            .background(scheme.surfaceVariant.copy(alpha = if (tokens.isBrutalist) 1f else 0.55f))
            .border(
                width = if (tokens.isBrutalist) 1.5.dp else 0.75.dp,
                color = if (tokens.isBrutalist) scheme.outline else Color.White.copy(alpha = 0.12f),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val covers = previews.take(if (tokens.isMaterialYou) 3 else 2)
        if (covers.isNotEmpty()) {
            Box(Modifier.width((44 + 22 * (covers.size - 1)).dp).height(44.dp)) {
                covers.forEachIndexed { i, song ->
                    AsyncImage(
                        model = song.artworkAt(120),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .offset(x = (i * 22).dp)
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.5.dp, scheme.surface, RoundedCornerShape(10.dp)),
                    )
                }
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                stringResource(R.string.preview_home_card_title),
                color = scheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(R.string.preview_home_card_body),
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = if (tokens.isMaterialYou) 1 else 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(tokens.brandAccent(scheme.surfaceContainerLow)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun KeepScreenOnEffect(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        val previous = view.keepScreenOn
        if (enabled) view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }
}

@Composable
private fun LockPortraitEffect() {
    val context = LocalContext.current
    DisposableEffect(context) {
        val activity = context.findActivity()
        val previous = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose {
            if (previous != null) activity.requestedOrientation = previous
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
