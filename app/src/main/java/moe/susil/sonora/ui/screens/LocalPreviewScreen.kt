package moe.susil.sonora.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import moe.susil.sonora.R
import moe.susil.sonora.data.LocalMediaRepository
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.stats.ListeningStats
import moe.susil.sonora.data.stats.ReplayPeriod
import moe.susil.sonora.ui.icons.SonoraIcons

internal const val PREVIEW_LIMIT_MS = 30_000L

// A preview never resolves remote streaming URLs. Content URIs come from
// the local music library or documents explicitly selected by the listener.
internal fun isLocalPreviewUri(value: String?): Boolean =
    value?.startsWith("content://", ignoreCase = true) == true ||
        value?.startsWith("file://", ignoreCase = true) == true

@Composable
internal fun LocalPreviewScreen(
    contentPadding: PaddingValues,
    active: Boolean,
    liked: (Song) -> Boolean,
    onLike: (Song) -> Unit,
    onPlayFull: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onMore: (Song) -> Unit,
) {
    val context = LocalContext.current
    val taste = remember(context) { PreviewTasteStore(context.applicationContext) }
    var reload by remember { mutableIntStateOf(0) }
    var permitted by remember { mutableStateOf(LocalMediaRepository.hasStoragePermission(context)) }
    var videoUris by remember { mutableStateOf(taste.videoUris()) }
    var listening by remember { mutableStateOf(false) }
    var muted by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitted = LocalMediaRepository.hasStoragePermission(context)
        reload++
    }
    val videos = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        videoUris = taste.addVideos(uris)
    }
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val motion = !reduceAnimation && !lightweightMotion
    var music by remember { mutableStateOf<List<Song>?>(null) }
    var loadError by remember { mutableStateOf(false) }
    val currentLiked by rememberUpdatedState(liked)

    LaunchedEffect(active) { if (!active) listening = false }
    LaunchedEffect(reload, permitted, videoUris) {
        listening = false
        music = null
        loadError = false
        try {
            val audio = if (permitted) LocalMediaRepository.getLocalMusic(context) else emptyList()
            val imported = videoUris.mapNotNull { value ->
                try {
                    val uri = Uri.parse(value)
                    // Do not inspect an inaccessible/revoked document.
                    if (context.contentResolver.persistedUriPermissions.none {
                            it.uri == uri && it.isReadPermission
                        }) null
                    else LocalMediaRepository.songFromUri(context, uri).copy(
                        videoId = value, localUri = value, isVideo = false,
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) { null }
            }
            val historyAffinity = try {
                ListeningStats.summary(ReplayPeriod.THIS_MONTH).artists.take(40)
                    .mapIndexed { index, artist -> previewArtistKey(artist.title) to (8 - index / 5) }
                    .toMap()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) { emptyMap() }
            val learned = taste.affinity()
            val affinity = (historyAffinity.keys + learned.keys).associateWith {
                (historyAffinity[it] ?: 0) + (learned[it] ?: 0)
            }
            val candidates = imported + audio
            val likedUris = candidates.filter(currentLiked).mapNotNull { it.localUri }.toHashSet()
            music = withContext(Dispatchers.Default) {
                orderLocalPreviews(candidates, affinity = affinity) { it.localUri?.let(likedUris::contains) == true }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadError = true
            music = emptyList()
        }
    }

    Column(Modifier.fillMaxSize().padding(contentPadding).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.preview), style = MaterialTheme.typography.headlineLarge)
                Text(stringResource(R.string.preview_local_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (!permitted) IconButton(onClick = {
                listening = false
                permission.launch(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                else Manifest.permission.READ_EXTERNAL_STORAGE)
            }) {
                Icon(SonoraIcons.MusicNote, stringResource(R.string.auto_local_permission_title))
            }
            IconButton(onClick = { listening = false; reload++ }) {
                Icon(SonoraIcons.Shuffle, stringResource(R.string.shuffle))
            }
            IconButton(onClick = {
                listening = false
                videos.launch(arrayOf("video/*"))
            }) {
                Icon(SonoraIcons.Plus, stringResource(R.string.preview_import_video))
            }
        }
        val songs = music
        when {
            songs == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            songs.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!permitted) {
                        FilledTonalButton(onClick = {
                            permission.launch(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                            else Manifest.permission.READ_EXTERNAL_STORAGE)
                        }) { Text(stringResource(R.string.auto_local_permission_title)) }
                    } else if (!loadError) Text(stringResource(R.string.no_local_audio_found))
                    TextButton(onClick = { reload++ }) { Text(stringResource(R.string.retry)) }
                    TextButton(onClick = { videos.launch(arrayOf("video/*")) }) {
                        Text(stringResource(R.string.preview_import_video))
                    }
                }
            }
            else -> {
                val pager = rememberPagerState { songs.size }
                VerticalPager(
                    state = pager,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    beyondViewportPageCount = 1,
                    key = { songs[it].localUri ?: songs[it].videoId },
                ) { index ->
                    val song = songs[index]
                    val current = pager.settledPage == index && !pager.isScrollInProgress
                    val isVideo = song.localUri?.let { it in videoUris } == true
                    PreviewCard(
                        song = song,
                        video = isVideo,
                        allowed = active && current,
                        current = current,
                        listening = listening,
                        setListening = { listening = it },
                        muted = muted,
                        setMuted = { muted = it },
                        motion = motion,
                        liked = liked(song),
                        onLike = {
                            if (!liked(song)) taste.record(song.artist, 5)
                            onLike(song)
                        },
                        onEngaged = { taste.record(song.artist, 2) },
                        onSkipped = { taste.record(song.artist, -1) },
                        onPlayFull = { listening = false; onPlayFull(song) },
                        onAdd = { listening = false; onAddToPlaylist(song) },
                        onMore = { listening = false; onMore(song) },
                        onRemoveVideo = {
                            listening = false
                            song.localUri?.let { videoUris = taste.removeVideo(it) }
                        },
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PreviewCard(
    song: Song,
    video: Boolean,
    allowed: Boolean,
    current: Boolean,
    listening: Boolean,
    setListening: (Boolean) -> Unit,
    muted: Boolean,
    setMuted: (Boolean) -> Unit,
    motion: Boolean,
    liked: Boolean,
    onLike: () -> Unit,
    onEngaged: () -> Unit,
    onSkipped: () -> Unit,
    onPlayFull: () -> Unit,
    onAdd: () -> Unit,
    onMore: () -> Unit,
    onRemoveVideo: () -> Unit,
) {
    val context = LocalContext.current
    var ended by remember(song.localUri) { mutableStateOf(false) }
    var failed by remember(song.localUri) { mutableStateOf(false) }
    var position by remember(song.localUri) { mutableLongStateOf(0L) }
    var duration by remember(song.localUri) { mutableLongStateOf(PREVIEW_LIMIT_MS) }
    var player by remember(song.localUri) { mutableStateOf<ExoPlayer?>(null) }
    var videoRatio by remember(song.localUri) { mutableFloatStateOf(1f) }
    var firstFrame by remember(song.localUri) { mutableStateOf(false) }
    var credited by remember(song.localUri) { mutableStateOf(false) }
    var started by remember(song.localUri) { mutableStateOf(false) }
    var pop by remember { mutableIntStateOf(0) }
    var showPop by remember { mutableStateOf(false) }
    val reportEngaged by rememberUpdatedState(onEngaged)
    val reportSkipped by rememberUpdatedState(onSkipped)
    val setCurrentListening by rememberUpdatedState(setListening)
    val shouldPlay = allowed && listening && !ended && !failed

    if (shouldPlay) {
        DisposableEffect(song.localUri) {
            val owned = ExoPlayer.Builder(context.applicationContext).build()
            player = owned
            firstFrame = false
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY) {
                        duration = owned.duration.takeIf { it > 0 }?.coerceAtMost(PREVIEW_LIMIT_MS)
                            ?: PREVIEW_LIMIT_MS
                    }
                    if (state == Player.STATE_ENDED) {
                        position = duration
                        if (!credited && duration >= 8_000) { credited = true; reportEngaged() }
                        ended = true
                    }
                }
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) started = true
                }
                override fun onPlayerError(error: PlaybackException) { failed = true }
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (!playWhenReady && reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                        setCurrentListening(false)
                    }
                }
                override fun onVideoSizeChanged(size: VideoSize) {
                    if (size.width > 0 && size.height > 0) {
                        videoRatio = (size.width * size.pixelWidthHeightRatio / size.height)
                            .coerceIn(0.3f, 4f)
                    }
                }
                override fun onRenderedFirstFrame() { firstFrame = true }
            }
            owned.addListener(listener)
            try {
                owned.setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
                owned.setHandleAudioBecomingNoisy(true)
                owned.volume = if (muted) 0f else 1f
                owned.setMediaItem(
                    MediaItem.Builder().setUri(Uri.parse(requireNotNull(song.localUri)))
                        .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
                            .setEndPositionMs(PREVIEW_LIMIT_MS).build()).build(),
                    position.coerceIn(0, (duration - 1).coerceAtLeast(0)),
                )
                owned.prepare()
                owned.play()
            } catch (_: Exception) { failed = true }
            onDispose {
                if (!ended) position = owned.currentPosition.coerceIn(0, PREVIEW_LIMIT_MS)
                owned.removeListener(listener)
                if (video) owned.clearVideoSurface()
                player = null
                owned.release()
            }
        }
    }
    LaunchedEffect(player, muted) { player?.volume = if (muted) 0f else 1f }
    LaunchedEffect(player) {
        val owned = player ?: return@LaunchedEffect
        while (player === owned) {
            if (owned.isPlaying) {
                position = owned.currentPosition.coerceIn(0, PREVIEW_LIMIT_MS)
                if (position >= 8_000 && !credited) {
                    credited = true
                    reportEngaged()
                }
            }
            delay(250)
        }
    }
    // Update taste only after a real preview was played, not when a user
    // merely browses the silent feed or leaves the screen for another reason.
    LaunchedEffect(current) {
        if (!current && started && !credited && position in 1L..3_000L) {
            credited = true
            reportSkipped()
        }
    }
    LaunchedEffect(pop) {
        if (pop > 0) {
            showPop = true
            delay(if (motion) 700 else 350)
            showPop = false
        }
    }
    val scale by animateFloatAsState(
        targetValue = if (motion && shouldPlay && !video) 1.07f else 1f,
        animationSpec = tween(if (motion && shouldPlay) 8_000 else 200),
        label = "previewArtworkMotion",
    )
    val toggle = {
        if (allowed) {
            if (shouldPlay) setListening(false)
            else {
                if (ended || failed) position = 0L
                ended = false
                failed = false
                setListening(true)
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF17181B))
                .pointerInput(song.localUri, liked, shouldPlay, allowed) {
                    detectTapGestures(
                        onTap = { toggle() },
                        onDoubleTap = {
                            if (!liked) onLike()
                            pop++
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(SonoraIcons.MusicNote, null, Modifier.size(60.dp), tint = Color.White.copy(alpha = .38f))
            song.thumbnailUrl?.takeIf(::isLocalPreviewUri)?.let { art ->
                AsyncImage(model = art, contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale })
            }
            val rendering = player
            if (video && rendering != null) {
                key(rendering) {
                    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val width = minOf(maxWidth, maxHeight * videoRatio)
                        val height = width / videoRatio
                        AndroidView(
                            factory = { ctx ->
                                TextureView(ctx).apply { rendering.setVideoTextureView(this) }
                            },
                            modifier = Modifier.size(width, height).graphicsLayer {
                                alpha = if (firstFrame) 1f else 0f
                            },
                        )
                    }
                }
            }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = .38f), Color.Transparent, Color.Black.copy(alpha = .78f))
            )))
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { setMuted(!muted) }) {
                    Icon(if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                        stringResource(if (muted) R.string.preview_unmute else R.string.preview_mute),
                        tint = Color.White)
                }
                if (video) IconButton(onClick = onRemoveVideo) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.preview_remove_video), tint = Color.White)
                }
            }
            PreviewLikePop(visible = showPop, motion = motion)
            if (!shouldPlay && !showPop) {
                FilledTonalIconButton(onClick = toggle, enabled = allowed) {
                    Icon(SonoraIcons.Play, stringResource(R.string.play))
                }
            }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp)) {
                Text(song.title, style = MaterialTheme.typography.titleLarge, color = Color.White,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(song.artist, style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = .8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        LinearProgressIndicator(progress = { (position.toFloat() / duration.coerceAtLeast(1)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(3.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onLike) {
                Icon(if (liked) SonoraIcons.StarFilled else SonoraIcons.Star,
                    stringResource(if (liked) R.string.remove_from_liked else R.string.like))
            }
            IconButton(onClick = toggle, enabled = allowed) {
                Icon(if (shouldPlay) Icons.Rounded.Pause else SonoraIcons.Play,
                    stringResource(if (shouldPlay) R.string.pause else R.string.play))
            }
            IconButton(onClick = onAdd) { Icon(SonoraIcons.Plus, stringResource(R.string.add_to_playlist)) }
            IconButton(onClick = onMore) { Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.more)) }
        }
        if (!allowed && current) Text(stringResource(R.string.preview_busy),
            style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (failed && allowed) TextButton(onClick = toggle) { Text(stringResource(R.string.retry)) }
        Button(onClick = onPlayFull, enabled = current, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.preview_play_full), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Keep the unscoped animation separate from the nested Column/Box DSL receivers. */
@Composable
private fun PreviewLikePop(visible: Boolean, motion: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = if (motion) scaleIn(initialScale = .6f) + fadeIn() else fadeIn(tween(0)),
        exit = if (motion) scaleOut(targetScale = 1.2f) + fadeOut() else fadeOut(tween(0)),
    ) {
        Icon(SonoraIcons.HeartFilled, null, modifier = Modifier.size(76.dp), tint = Color.White)
    }
}
