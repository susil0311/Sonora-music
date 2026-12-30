// AutoPlaylistScreen.kt

package moe.susil.sonora.ui.screens.playlist

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachReversed
import androidx.compose.ui.util.fastSumBy
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import moe.susil.sonora.LocalPlayerAwareWindowInsets
import moe.susil.sonora.LocalPlayerConnection
import moe.susil.sonora.R
import moe.susil.sonora.constants.LastPlayedLikedSongsTimeKey
import moe.susil.sonora.constants.LikedSongSortDescendingKey
import moe.susil.sonora.constants.LikedSongSortType
import moe.susil.sonora.constants.LikedSongSortTypeKey
import moe.susil.sonora.constants.SongSortDescendingKey
import moe.susil.sonora.constants.SongSortType
import moe.susil.sonora.constants.SongSortTypeKey
import moe.susil.sonora.constants.YtmSyncKey
import moe.susil.sonora.db.entities.Song
import moe.susil.sonora.extensions.toMediaItem
import moe.susil.sonora.importer.ImportSource
import moe.susil.sonora.playback.ExoDownloadService
import moe.susil.sonora.playback.queues.ListQueue
import moe.susil.sonora.ui.component.DefaultDialog
import moe.susil.sonora.ui.component.DraggableScrollbar
import moe.susil.sonora.ui.component.EmptyPlaceholder
import moe.susil.sonora.ui.component.LikedCover
import moe.susil.sonora.ui.component.LikedCoverColors
import moe.susil.sonora.ui.component.LocalMenuState
import moe.susil.sonora.ui.component.SongSwipeBox
import moe.susil.sonora.ui.component.librarySwipeAction
import moe.susil.sonora.ui.component.rememberLikedCoverColors
import moe.susil.sonora.ui.component.queueSwipeAction
import moe.susil.sonora.ui.component.detail.rememberFeaturedArtists
import moe.susil.sonora.ui.component.detail.FeaturedArtistsRow
import moe.susil.sonora.ui.component.detail.PlaylistDetailScaffold
import moe.susil.sonora.ui.component.detail.PlaylistEndOfLine
import moe.susil.sonora.ui.component.detail.PlaylistHeader
import moe.susil.sonora.ui.component.detail.PlaylistInset
import moe.susil.sonora.ui.component.detail.PlaylistSortControl
import moe.susil.sonora.ui.component.detail.PlaylistSearchBar
import moe.susil.sonora.ui.component.detail.PlaylistStatsStyle
import moe.susil.sonora.ui.component.detail.PlaylistTrackBones
import moe.susil.sonora.ui.component.detail.PlaylistModeBar
import moe.susil.sonora.ui.component.detail.PlaylistSelectTick
import moe.susil.sonora.ui.component.detail.PlaylistTrackRow
import moe.susil.sonora.ui.component.detail.playlistCoverHeight
import moe.susil.sonora.ui.component.rememberRevealSeenState
import moe.susil.sonora.ui.component.revealOnAppear
import moe.susil.sonora.ui.menu.AutoPlaylistMenu
import moe.susil.sonora.ui.menu.SelectionSongMenu
import moe.susil.sonora.ui.menu.SongMenu
import moe.susil.sonora.ui.screens.library.ImportSourceIcon
import moe.susil.sonora.ui.screens.setup.onboarding.SquircleShape
import moe.susil.sonora.ui.utils.AppMotion
import moe.susil.sonora.ui.utils.backToMain
import moe.susil.sonora.utils.dataStore
import moe.susil.sonora.utils.makeTimeString
import moe.susil.sonora.utils.rememberEnumPreference
import moe.susil.sonora.utils.rememberPreference
import moe.susil.sonora.viewmodels.AutoPlaylistViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AutoPlaylistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: AutoPlaylistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val downloadUtil = moe.susil.sonora.LocalDownloadUtil.current
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current ?: return
    // read playback states only inside the header and track rows so song or play flips never recompose the playlist screen
    val isPlayingState = playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadataState = playerConnection.mediaMetadata.collectAsState()
    val queueTitleState = playerConnection.queueTitle.collectAsState()
    val playlist = when (viewModel.playlist) {
        "liked" -> stringResource(R.string.liked)
        "uploaded" -> stringResource(R.string.uploaded_playlist)
        "downloaded" -> stringResource(R.string.offline)
        "local" -> stringResource(R.string.library_tab_local)
        "local_liked" -> stringResource(R.string.ui_local_liked_songs)
        "cached" -> stringResource(R.string.cached)
        "cached_liked" -> stringResource(R.string.ui_cached_liked_songs)
        "downloaded_liked" -> stringResource(R.string.lib_downloaded_liked)
        "songs" -> stringResource(R.string.lib_all_songs_title)
        "recently_added" -> stringResource(R.string.ui_recently_added)
        else -> viewModel.playlist
    }

    val content by viewModel.content.collectAsStateWithLifecycle()
    val songs = content?.songs
    val revealSeen = rememberRevealSeenState()
    // stage initial track rows by one frame so frame one only lays out the cover and header while the morph launches immediately
    var tracksReady by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!tracksReady) {
            androidx.compose.runtime.withFrameNanos { }
            tracksReady = true
        }
    }

    var isSearching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf(TextFieldValue()) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearching) {
        if (isSearching) {
            focusRequester.requestFocus()
        }
    }

    val (ytmSync) = rememberPreference(YtmSyncKey, true)

    val totalSeconds = content?.totalSeconds ?: 0

    val playlistType = when (viewModel.playlist) {
        "liked" -> PlaylistType.LIKE
        "downloaded" -> PlaylistType.DOWNLOAD
        "uploaded" -> PlaylistType.UPLOADED
        else -> PlaylistType.OTHER
    }

    var inSelectMode by rememberSaveable { mutableStateOf(false) }
    val selection = rememberSaveable(
        saver = listSaver<MutableList<String>, String>(
            save = { it.toList() },
            restore = { it.toMutableStateList() }
        )
    ) { mutableStateListOf() }
    val onExitSelectionMode = {
        inSelectMode = false
        selection.clear()
    }

    if (isSearching) {
        BackHandler {
            isSearching = false
            query = TextFieldValue()
        }
    } else if (inSelectMode) {
        BackHandler(onBack = onExitSelectionMode)
    }

    val (sortType, onSortTypeChange) = rememberEnumPreference(SongSortTypeKey, SongSortType.CREATE_DATE)
    val (sortDescending, onSortDescendingChange) = rememberPreference(SongSortDescendingKey, true)
    // Liked songs sorts on its own, with import order on top of the song sorts
    val (likedSortType, onLikedSortTypeChange) = rememberEnumPreference(LikedSongSortTypeKey, LikedSongSortType.CREATE_DATE)
    val (likedSortDescending, onLikedSortDescendingChange) = rememberPreference(LikedSongSortDescendingKey, true)

    // download ids are precomputed off the main thread in AutoPlaylistViewModel
    val downloadState = rememberSongsDownloadState(content?.downloadSongIds.orEmpty())

    LaunchedEffect(Unit) {
        if (ytmSync) {
            // let the opening cover morph settle before starting background sync and room writes
            delay(650)
            withContext(Dispatchers.IO) {
                if (playlistType == PlaylistType.LIKE) viewModel.syncLikedSongs()
                if (playlistType == PlaylistType.UPLOADED) viewModel.syncUploadedSongs()
            }
        }
    }

    var showRemoveDownloadDialog by remember { mutableStateOf(false) }

    if (showRemoveDownloadDialog) {
        DefaultDialog(
            onDismiss = { showRemoveDownloadDialog = false },
            content = {
                Text(
                    text = stringResource(R.string.remove_download_playlist_confirm, playlist),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            },
            buttons = {
                TextButton(onClick = { showRemoveDownloadDialog = false }) {
                    Text(text = stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        showRemoveDownloadDialog = false
                        songs?.forEach { song ->
                            DownloadService.sendRemoveDownload(
                                context,
                                ExoDownloadService::class.java,
                                song.song.id,
                                false,
                            )
                        }
                    },
                ) {
                    Text(text = stringResource(android.R.string.ok))
                }
            },
        )
    }

    val queryText = query.text
    // short-circuit empty search with zero copies and filter non-empty queries off the main thread
    val filteredResult by produceState(
        initialValue = (songs.orEmpty() to content?.sections.orEmpty()),
        content,
        queryText,
    ) {
        val currentSongs = content?.songs.orEmpty()
        val currentSections = content?.sections.orEmpty()
        if (queryText.isEmpty()) {
            value = currentSongs to currentSections
        } else {
            value = withContext(Dispatchers.Default) {
                fun matches(song: Song) =
                    song.matchesMetadata(queryText)
                val matchedSongs = currentSongs.filter(::matches)
                val matchedSections = if (currentSections.isEmpty()) {
                    emptyList()
                } else {
                    currentSections
                        .map { section -> section.copy(songs = section.songs.filter(::matches)) }
                        .filter { it.songs.isNotEmpty() }
                }
                matchedSongs to matchedSections
            }
        }
    }
    val filteredSongs = if (queryText.isEmpty()) songs.orEmpty() else filteredResult.first
    val filteredSections = if (queryText.isEmpty()) content?.sections.orEmpty() else filteredResult.second

    LaunchedEffect(filteredSongs) {
        if (selection.isEmpty()) return@LaunchedEffect
        val validIds = HashSet<String>(filteredSongs.size)
        filteredSongs.forEach { validIds.add(it.id) }
        selection.fastForEachReversed { songId ->
            if (songId !in validIds) {
                selection.remove(songId)
            }
        }
    }

    val featuredArtists = content?.featuredArtists.orEmpty()

    val state = rememberLazyListState()
    // each new search shows its matches from the first, not from wherever the last one was scrolled (#128)
    LaunchedEffect(query.text) {
        if (isSearching) state.scrollToItem(0)
    }
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val pullRefreshState = rememberPullToRefreshState()
    val refreshThreshold = with(LocalDensity.current) { PullToRefreshDefaults.PositionalThreshold.toPx() }
    val refreshPull = remember(pullRefreshState, refreshThreshold) {
        { pullRefreshState.distanceFraction * refreshThreshold }
    }
    val canRefresh = playlistType == PlaylistType.LIKE || playlistType == PlaylistType.UPLOADED
    val coverUrl = content?.coverUrl

    fun rememberLikedPlay() {
        if (viewModel.playlist == "liked") {
            coroutineScope.launch {
                context.dataStore.edit { it[LastPlayedLikedSongsTimeKey] = System.currentTimeMillis() }
            }
        }
    }

    fun playAll(items: List<Song>, startIndex: Int = 0) {
        rememberLikedPlay()
        playerConnection.playQueue(
            ListQueue(title = playlist, items = items.map { it.toMediaItem() }, startIndex = startIndex)
        )
    }

    val isLiked = viewModel.playlist == "liked"
    // the Local and Cached pages' liked songs wear the same cover as Liked songs, the one their cards show
    val hasLikedCover = isLiked || viewModel.playlist in setOf("local_liked", "cached_liked", "downloaded_liked")
    val likedCoverColors = if (hasLikedCover) rememberLikedCoverColors() else null
    val currentLikedColors = rememberUpdatedState(likedCoverColors)
    // keep the cover lambda stable across recompositions so the scaffold's static local never invalidates the whole playlist
    val likedCoverSlot: (@Composable (Modifier) -> Unit)? = remember(hasLikedCover) {
        if (hasLikedCover) {
            { mod ->
                LikedCover(
                    modifier = mod,
                    heartSize = 0.3f,
                    heartAlignment = BiasAlignment(0f, -0.28f),
                    colors = currentLikedColors.value,
                )
            }
        } else null
    }
    val likedThemeColor = remember(likedCoverColors) { likedCoverColors?.let(LikedCoverColors::theme) }

    PlaylistDetailScaffold(
        sharedElementKey = "playlist-${viewModel.playlist}",
        coverUrl = coverUrl,
        cover = likedCoverSlot,
        coverThemeColor = likedThemeColor,
        refreshPull = if (canRefresh && AppMotion.edgeBounce) refreshPull else null,
        lazyListState = state,
        onBackClick = { navController.navigateUp() },
        onBackLongClick = { navController.backToMain() },
        contentPadding = LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom).asPaddingValues(),
        modifier = if (canRefresh) {
            Modifier.pullToRefresh(
                state = pullRefreshState,
                isRefreshing = isRefreshing,
                onRefresh = viewModel::refresh
            )
        } else Modifier,
        onMoreClick = {
            val current = songs.orEmpty()
            menuState.show {
                AutoPlaylistMenu(
                    downloadState = downloadState,
                    onQueue = { playerConnection.addToQueue(current.map { it.toMediaItem() }) },
                    onDownload = {
                        when (downloadState) {
                            Download.STATE_COMPLETED -> showRemoveDownloadDialog = true
                            else -> toggleSongsDownload(downloadUtil, current, downloadState)
                        }
                    },
                    onDismiss = { menuState.dismiss() },
                    onSearch = { isSearching = true },
                    autoDownloadId = if (isLiked) moe.susil.sonora.playback.AutoDownloads.LikedId else null,
                )
            }
        },
        topBarOverride = if (isSearching) {
            {
                PlaylistSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = stringResource(R.string.search_in_playlist),
                    focusRequester = focusRequester,
                    onClose = {
                        isSearching = false
                        query = TextFieldValue()
                    },
                )
            }
        } else null,
        modeBar = if (inSelectMode) {
            PlaylistModeBar.Select(
                count = selection.size,
                allSelected = selection.size == filteredSongs.size && selection.isNotEmpty(),
                onToggleAll = {
                    val selectAll = selection.size != filteredSongs.size
                    selection.clear()
                    if (selectAll) selection.addAll(filteredSongs.map { it.id })
                },
                onMore = {
                    menuState.show {
                        SelectionSongMenu(
                            songSelection = filteredSongs.filter { it.id in selection },
                            onDismiss = menuState::dismiss,
                            clearAction = onExitSelectionMode,
                        )
                    }
                },
                onClose = onExitSelectionMode,
            )
        } else null,
        overlay = {
            if (tracksReady) {
                DraggableScrollbar(
                    modifier = Modifier
                        .padding(LocalPlayerAwareWindowInsets.current.asPaddingValues())
                        .align(Alignment.CenterEnd),
                    scrollState = state,
                    headerItems = if (isSearching) 0 else 1
                )
            }
            if (canRefresh) {
                Indicator(
                    isRefreshing = isRefreshing,
                    state = pullRefreshState,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(LocalPlayerAwareWindowInsets.current.asPaddingValues()),
                )
            }
        },
    ) {
        val current = songs
        if (current == null) {
            item(key = "loading_header") {
                Spacer(Modifier.height(playlistCoverHeight() * 0.975f))
            }
            item(key = "loading_tracks") {
                PlaylistTrackBones()
            }
            return@PlaylistDetailScaffold
        }

        if (current.isEmpty()) {
            item(key = "empty_placeholder") {
                EmptyPlaceholder(
                    icon = R.drawable.music_note,
                    text = stringResource(R.string.playlist_is_empty),
                )
            }
            return@PlaylistDetailScaffold
        }

        if (!isSearching) {
            item(key = "playlist_header") {
                val isThisQueue = queueTitleState.value == playlist
                PlaylistHeader(
                    onSearchClick = { isSearching = true },
                    title = playlist,
                    creators = emptyList(),
                    stats = playlistStats(
                        context.resources.getQuantityString(R.plurals.n_song, current.size, current.size),
                        totalSeconds,
                    ),
                    isPlaying = isThisQueue && isPlayingState.value,
                    onPlayClick = {
                        if (isThisQueue) playerConnection.togglePlayPause() else playAll(current)
                    },
                    onShuffleClick = { playAll(current.shuffled()) },
                    sortControl = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isLiked) {
                            PlaylistSortControl(
                                current = likedSortType,
                                descending = likedSortDescending,
                                options = LikedSongSortType.entries,
                                label = { type ->
                                    when (type) {
                                        LikedSongSortType.CREATE_DATE -> stringResource(R.string.sort_by_create_date)
                                        LikedSongSortType.IMPORT_ORDER -> stringResource(R.string.ui_import_order)
                                        LikedSongSortType.NAME -> stringResource(R.string.sort_by_name)
                                        LikedSongSortType.ARTIST -> stringResource(R.string.sort_by_artist)
                                        LikedSongSortType.PLAY_TIME -> stringResource(R.string.sort_by_play_time)
                                    }
                                },
                                onSelect = onLikedSortTypeChange,
                                onToggleDirection = { onLikedSortDescendingChange(!likedSortDescending) },
                            )
                        } else {
                            PlaylistSortControl(
                                current = sortType,
                                descending = sortDescending,
                                options = SongSortType.entries,
                                label = { type ->
                                    stringResource(
                                        when (type) {
                                            SongSortType.CREATE_DATE -> R.string.sort_by_create_date
                                            SongSortType.NAME -> R.string.sort_by_name
                                            SongSortType.ARTIST -> R.string.sort_by_artist
                                            SongSortType.PLAY_TIME -> R.string.sort_by_play_time
                                        }
                                    )
                                },
                                onSelect = onSortTypeChange,
                                onToggleDirection = { onSortDescendingChange(!sortDescending) },
                            )
                        }
                        }
                    },
                )
            }
        }

        val trackRow: @Composable LazyItemScope.(Int, Song) -> Unit = { index, song ->
            val onCheckedChange: (Boolean) -> Unit = {
                if (it) selection.add(song.id) else selection.remove(song.id)
            }
            val subtitle = remember(song.id, song.artists, song.song.duration) {
                "${song.artists.joinToString { it.name }} • ${makeTimeString(song.song.duration * 1000L)}"
            }

            SongSwipeBox(
                modifier = Modifier.animateItem(),
                enabled = !inSelectMode,
                library = { librarySwipeAction(song.song) },
                queue = { queueSwipeAction { song.toMediaItem() } },
            ) {
                val active = song.song.id == mediaMetadataState.value?.id
                PlaylistTrackRow(
                    thumbnailUrl = song.song.thumbnailUrl,
                    songId = song.id,
                    title = song.song.title,
                    subtitle = subtitle,
                    isActive = active,
                    isPlaying = active && isPlayingState.value,
                    modifier = Modifier.revealOnAppear(
                        key = "track_${song.id}",
                        seenState = revealSeen,
                        delayMillis = if (index < 9) index * 28 else 0,
                        skipNow = { state.isScrollInProgress },
                    ),
                    onClick = {
                        if (inSelectMode) {
                            onCheckedChange(song.id !in selection)
                        } else if (song.song.id == mediaMetadataState.value?.id) {
                            playerConnection.togglePlayPause()
                        } else {
                            val startAt = if (!isSearching && filteredSections.isEmpty() && index < current.size && current[index].id == song.id) {
                                index
                            } else {
                                current.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                            }
                            playAll(current, startIndex = startAt)
                        }
                    },
                    onLongClick = {
                        if (!inSelectMode) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            inSelectMode = true
                            onCheckedChange(true)
                        }
                    },
                    onMenuClick = {
                        menuState.show {
                            SongMenu(
                                originalSong = song,
                                navController = navController,
                                onDismiss = menuState::dismiss,
                            )
                        }
                    },
                    selected = inSelectMode && song.id in selection,
                    trailing = if (inSelectMode) {
                        { PlaylistSelectTick(checked = song.id in selection) }
                    } else null,
                )
            }
        }

        if (!tracksReady) return@PlaylistDetailScaffold

        if (filteredSections.isEmpty()) {
            itemsIndexed(
                items = filteredSongs,
                key = { _, song -> song.id },
                contentType = { _, _ -> "track" },
            ) { index, song -> trackRow(index, song) }
        } else {
            filteredSections.forEach { section ->
                item(key = "source_${section.source?.key ?: "mochy"}") {
                    LikedSourceSeparator(
                        source = section.source,
                        modifier = Modifier
                            .animateItem()
                            .revealOnAppear(key = "source_${section.source?.key ?: "mochy"}", seenState = revealSeen),
                    )
                }
                itemsIndexed(
                    items = section.songs,
                    key = { _, song -> song.id },
                    contentType = { _, _ -> "track" },
                ) { index, song -> trackRow(index, song) }
            }
        }

        if (!isSearching) {
            item(key = "end_of_line") {
                PlaylistEndOfLine(songCount = current.size, totalSeconds = totalSeconds)
            }
            if (featuredArtists.isNotEmpty()) {
                item(key = "featured_artists") {
                    FeaturedArtistsRow(
                        artists = featuredArtists,
                        onArtistClick = { navController.navigate("artist/${it.id}") },
                        modifier = Modifier.padding(top = 25.dp),
                    )
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(Modifier.height(50.dp))
        }
    }
}

// the small line above each service's songs in liked songs' import order with its app icon, its name and a hairline across, and the ones liked here get mochy's own
@Composable
private fun LikedSourceSeparator(source: ImportSource?, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = PlaylistInset, end = PlaylistInset, top = 14.dp, bottom = 4.dp),
    ) {
        if (source != null) {
            ImportSourceIcon(source, size = 14.dp)
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(14.dp)
                    .clip(SquircleShape)
                    .background(colorResource(R.color.ic_launcher_background)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mochy_mark),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(9.dp),
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = source?.label?.replaceFirstChar { it.uppercase() } ?: stringResource(R.string.app_name),
            style = PlaylistStatsStyle,
            color = Color.White.copy(alpha = 0.62f),
            maxLines = 1,
        )
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.08f)),
        )
    }
}

enum class PlaylistType {
    LIKE, DOWNLOAD, UPLOADED, OTHER
}
