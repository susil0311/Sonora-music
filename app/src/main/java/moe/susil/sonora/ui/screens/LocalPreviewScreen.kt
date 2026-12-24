package moe.susil.sonora.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import moe.susil.sonora.R
import moe.susil.sonora.data.LocalMediaRepository
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.ui.icons.SonoraIcons

internal const val PREVIEW_LIMIT_MS = 30_000L

// The preview player must never resolve streaming URLs or use the normal
// playback queue. Only files already accessible on this device qualify.
internal fun isLocalPreviewUri(value: String?): Boolean =
    value?.startsWith("content://", ignoreCase = true) == true ||
        value?.startsWith("file://", ignoreCase = true) == true

// A stable, diverse session order, with local favourites and their artists
// appearing earlier. No external recommendation service or history upload.
internal fun orderLocalPreviews(songs: List<Song>, liked: (Song) -> Boolean): List<Song> {
    val local = songs.filter { isLocalPreviewUri(it.localUri) }.distinctBy { it.localUri }
    val favouriteArtists = local.filter(liked).map { it.artist }.toSet()
    val groups = local.shuffled().sortedByDescending { liked(it) || it.artist in favouriteArtists }
        .groupBy { it.artist }.values.map { ArrayDeque(it) }.toMutableList()
    return buildList {
        while (groups.isNotEmpty()) {
            groups.forEach { add(it.removeFirst()) }
            groups.removeAll { it.isEmpty() }
        }
    }
}

@OptIn(UnstableApi::class)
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
    var reload by remember { mutableIntStateOf(0) }
    var permitted by remember { mutableStateOf(LocalMediaRepository.hasStoragePermission(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitted = LocalMediaRepository.hasStoragePermission(context)
        reload++
    }
    var music by remember { mutableStateOf<List<Song>?>(null) }
    var loadError by remember { mutableStateOf(false) }
    val currentLiked by rememberUpdatedState(liked)
    LaunchedEffect(reload, permitted) {
        music = null
        loadError = false
        if (permitted) {
            try {
                music = orderLocalPreviews(LocalMediaRepository.getLocalMusic(context), currentLiked)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                loadError = true
                music = emptyList()
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(contentPadding).padding(horizontal = 20.dp)) {
        Text(stringResource(R.string.preview), style = MaterialTheme.typography.headlineLarge)
        Text(
            stringResource(R.string.preview_local_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val songs = music
        when {
            !permitted -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                FilledTonalButton(onClick = {
                    permission.launch(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                    else Manifest.permission.READ_EXTERNAL_STORAGE)
                }) { Text(stringResource(R.string.auto_local_permission_title)) }
            }
            songs == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            songs.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!loadError) Text(stringResource(R.string.no_local_audio_found))
                    TextButton(onClick = { reload++ }) { Text(stringResource(R.string.retry)) }
                }
            }
            else -> {
                val pager = rememberPagerState { songs.size }
                // Explicit opt-in each visit. Pager precomposes neighbouring
                // artwork only; there is never more than one audio player.
                var listening by remember { mutableStateOf(false) }
                LaunchedEffect(active) { if (!active) listening = false }
                VerticalPager(
                    state = pager,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    beyondViewportPageCount = 1,
                    key = { songs[it].localUri ?: songs[it].videoId },
                ) { index ->
                    val song = songs[index]
                    val isCurrent = pager.settledPage == index && !pager.isScrollInProgress
                    var ended by remember(song.localUri) { mutableStateOf(false) }
                    var failed by remember(song.localUri) { mutableStateOf(false) }
                    val shouldPlay = active && isCurrent && listening && !ended && !failed
                    // The player is disposed synchronously as its card leaves
                    // or is covered, on backgrounding, and before full playback.
                    if (shouldPlay) {
                        DisposableEffect(song.localUri) {
                            val player = ExoPlayer.Builder(context.applicationContext).build()
                            val listener = object : Player.Listener {
                                override fun onPlaybackStateChanged(playbackState: Int) {
                                    if (playbackState == Player.STATE_ENDED) ended = true
                                }
                                override fun onPlayerError(error: PlaybackException) { failed = true }
                                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                                    if (!playWhenReady && reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                                        listening = false
                                    }
                                }
                            }
                            player.addListener(listener)
                            try {
                                player.setAudioAttributes(
                                    AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                                    true,
                                )
                                player.setHandleAudioBecomingNoisy(true)
                                player.setMediaItem(
                                    MediaItem.Builder().setUri(Uri.parse(requireNotNull(song.localUri)))
                                        .setClippingConfiguration(
                                            MediaItem.ClippingConfiguration.Builder()
                                                .setEndPositionMs(PREVIEW_LIMIT_MS).build(),
                                        ).build(),
                                )
                                player.prepare()
                                player.play()
                            } catch (_: Exception) {
                                failed = true
                            }
                            onDispose {
                                player.removeListener(listener)
                                player.release()
                            }
                        }
                    }
                    val isLiked = liked(song)
                    val togglePreview = {
                        if (active && isCurrent) {
                            if (shouldPlay) listening = false
                            else {
                                ended = false
                                failed = false
                                listening = true
                            }
                        }
                    }
                    Column(
                        Modifier.fillMaxSize().padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            Modifier.weight(1f).fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .pointerInput(song.localUri, isLiked, shouldPlay, active, isCurrent) {
                                    detectTapGestures(
                                        onTap = { togglePreview() },
                                        onDoubleTap = { if (!isLiked) onLike(song) },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(SonoraIcons.MusicNote, null, modifier = Modifier.size(56.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            val art = song.thumbnailUrl?.takeIf(::isLocalPreviewUri)
                            if (art != null) {
                                AsyncImage(model = art, contentDescription = null,
                                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                            }
                        }
                        Text(song.title, style = MaterialTheme.typography.titleLarge,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onLike(song) }) {
                                Icon(if (isLiked) SonoraIcons.StarFilled else SonoraIcons.Star,
                                    stringResource(if (isLiked) R.string.remove_from_liked else R.string.like))
                            }
                            FilledTonalIconButton(onClick = togglePreview, enabled = active && isCurrent) {
                                Icon(if (shouldPlay) Icons.Rounded.Pause else SonoraIcons.Play,
                                    stringResource(if (shouldPlay) R.string.pause else R.string.play))
                            }
                            IconButton(onClick = { listening = false; onAddToPlaylist(song) }) {
                                Icon(SonoraIcons.Plus, stringResource(R.string.add_to_playlist))
                            }
                            IconButton(onClick = { listening = false; onMore(song) }) {
                                Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.more))
                            }
                        }
                        if (!active) {
                            Text(stringResource(R.string.preview_busy), style = MaterialTheme.typography.labelSmall,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        } else if (failed) {
                            TextButton(onClick = togglePreview) { Text(stringResource(R.string.retry)) }
                        }
                        Button(
                            onClick = { listening = false; onPlayFull(song) },
                            enabled = isCurrent,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.preview_play_full), maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
