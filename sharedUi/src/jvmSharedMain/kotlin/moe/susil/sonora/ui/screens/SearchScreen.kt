package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.components.pressScale
import androidx.compose.foundation.interaction.MutableInteractionSource
import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.theme.brutalistHardShadow
import moe.susil.sonora.ui.components.trackArtSize
import androidx.compose.ui.layout.ContentScale
import moe.susil.sonora.data.model.toSong
import moe.susil.sonora.ui.components.SwipeToQueueBox
import moe.susil.sonora.ui.components.contextClick
import androidx.compose.ui.unit.Dp
import moe.susil.sonora.sharedui.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import moe.susil.sonora.ui.components.PillSegmentedControl
import moe.susil.sonora.ui.components.longPressMenuClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.TextButton
import moe.susil.sonora.data.model.MusicSearch
import moe.susil.sonora.ui.theme.rememberArtworkAccent
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.ui.AppUi
import moe.susil.sonora.ui.icons.SonoraIcons
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import coil3.compose.AsyncImage
import moe.susil.sonora.data.model.BrowseItem
import moe.susil.sonora.data.model.BrowseType
import moe.susil.sonora.data.model.ROW_ART_PX
import moe.susil.sonora.data.model.SearchFilter
import moe.susil.sonora.data.model.artworkAt
import moe.susil.sonora.data.model.SearchResult
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.playingRowMatcher
import moe.susil.sonora.data.model.UiState
import moe.susil.sonora.data.sources.SourceTrackKeys
import moe.susil.sonora.data.model.SearchHistoryEntity
import moe.susil.sonora.data.model.EntityType
import moe.susil.sonora.ui.components.MessageState
import moe.susil.sonora.ui.components.PAGE_GUTTER
import moe.susil.sonora.ui.components.RowMoreButton
import moe.susil.sonora.ui.components.ROW_DIVIDER_INSET
import moe.susil.sonora.ui.components.SearchField
import moe.susil.sonora.ui.components.SongRow
import moe.susil.sonora.ui.components.SearchPlayingBars
import moe.susil.sonora.ui.components.thumbnailBorder
import moe.susil.sonora.ui.components.songListSkeleton
import java.util.Locale

/** A record under a magnifier. Shared by empty search and library results. */
@Composable
internal fun RecordSearchMark() {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalDesignTokens.current
    val accent = tokens.brandAccent(colors.background)
    androidx.compose.foundation.Canvas(Modifier.size(76.dp)) {
        val disc = Offset(size.width * .43f, size.height * .43f)
        val radius = size.minDimension * .38f
        drawCircle(colors.onSurface, radius, disc)
        repeat(4) {
            drawCircle(colors.surface.copy(alpha = .28f), radius * (.48f + it * .12f), disc,
                style = Stroke(1.dp.toPx()))
        }
        drawCircle(accent, radius * .36f, disc)
        drawCircle(colors.surface, 2.dp.toPx(), disc)
        val lens = Offset(size.width * .66f, size.height * .65f)
        drawLine(colors.onSurface, lens, Offset(size.width * .94f, size.height * .93f),
            strokeWidth = 6.dp.toPx(), cap = if (tokens.isBrutalist) StrokeCap.Square else StrokeCap.Round)
        drawCircle(colors.surface, radius * .51f, lens)
        drawCircle(accent, radius * .42f, lens, style = Stroke(4.dp.toPx()))
    }
}

@Composable
private fun SearchPrompt(message: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RecordSearchMark()
        Text(message, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp))
    }
}

@Composable
fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    filter: SearchFilter,
    currentSong: Song?,
    isPlaying: Boolean,
    onFilterChange: (SearchFilter) -> Unit,
    results: UiState<List<SearchResult>>?,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
    listState: LazyListState,
    scrollResetTrigger: Int,
    onSongClick: (List<Song>, Int) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onSongSwipe: (Song) -> Unit,
    onTopResultPlay: (Song) -> Unit,
    onTopResultPlaylist: (Song) -> Unit,
    onBrowseClick: (BrowseItem) -> Unit,
    /**
     * Holding an album or playlist hit rather than tapping it — the same menu
     * the shelves open, so a release found by searching can go on the queue
     * without a trip through its page.
     */
    onBrowseLongPress: ((BrowseItem) -> Unit)? = null,
    history: List<SearchHistoryEntity>,
    suggestions: List<String>,
    typeaheadResults: List<SearchResult>,
    onSubmit: () -> Unit,
    onSuggestionClick: (String) -> Unit,
    onHistoryClick: (SearchHistoryEntity) -> Unit,
    onHistoryRemove: (String) -> Unit,
    onHistoryClear: () -> Unit,
    /** Long-press handler for typeahead rows — opens the song actions sheet. */
    onTypeaheadLongPress: ((Song) -> Unit)? = null,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    /**
     * Room above the search field. The phone's frosted bar floats over the top
     * of the tab, so the field has to clear it; the desktop has no such bar.
     */
    topPadding: Dp,
    /**
     * Whether the page draws its own search field. The desktop's sidebar has
     * the one search box the window needs, so the page there is results only.
     */
    showField: Boolean = true,
    /**
     * Whether the page is searching the device's Local Music folder instead of
     * YouTube. The phone's top bar flips this; the desktop never does.
     */
    searchingLibrary: Boolean = false,
    /** Whether the page is showing the enabled addons' combined results; see [addonResults]. */
    searchingAddons: Boolean = false,
    /** The Addons source's tracks for the submitted query; null until one is submitted. */
    addonResults: UiState<List<Song>>? = null,
    /**
     * Addon rows the connection's quality setting won't play. Shown dimmed,
     * kept out of the queue a tap builds, and answered by [onBlockedSongClick]
     * instead of being played.
     */
    isBlocked: (Song) -> Boolean = { false },
    onBlockedSongClick: (Song) -> Unit = {},
    /** Words searched in the Addons tab before, newest first; shown while the field is empty. */
    addonHistory: List<String> = emptyList(),
    onAddonHistoryClick: (String) -> Unit = {},
    onAddonHistoryRemove: (String) -> Unit = {},
    onAddonHistoryClear: () -> Unit = {},
    /** The Library source's tracks for [query]; null while nothing is typed. */
    libraryResults: UiState<List<Song>>? = null,
    /** Files on the device are a running order to play through, not a station seed. */
    onLibrarySongClick: (List<Song>, Int) -> Unit = onSongClick,
    /**
     * The YouTube / Library switcher, full width at the head of the page. Up
     * only while the field is empty: once something is typed the page is
     * about the results, and the switcher would just push them down.
     */
    sourceSwitcher: (@Composable () -> Unit)? = null,
    /**
     * Optional discovery surface (e.g. audio recognition card) shown at the
     * top of the idle YouTube search state, above recent searches or the empty
     * message.
     */
    discoveryHeader: (@Composable () -> Unit)? = null,
    pageError: String? = null,
    onRetryPage: () -> Unit = {},
    sourceWarning: String? = null,
    onRetrySource: () -> Unit = {},
    onHistoryRemoveEntity: ((SearchHistoryEntity) -> Unit)? = null,
    onToggleCurrent: (() -> Unit)? = null,
    alternatives: List<String> = emptyList(),
    addonLabel: (Song) -> String? = { null },
) {
    val tokens = LocalDesignTokens.current
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    // Search keeps one list state while its contents change. Reset it for each
    // new request so choosing a recent search cannot inherit the history's
    // previous scroll position (or a previous result page's position).
    LaunchedEffect(scrollResetTrigger) {
        if (scrollResetTrigger > 0) listState.scrollToItem(0)
    }
    // A non-empty suggestion list means the field is mid-edit — see
    // MainViewModel.suggestions. Nothing below it is worth showing while it is
    // up: the results are for whatever was searched before this edit began,
    // and so are the filter tabs above them.
    val suggesting = suggestions.isNotEmpty() && !searchingLibrary && !searchingAddons
    // Live media results arrive from the parallel typeahead pipeline; show
    // them only while the user is still typing (suggestions visible), so they
    // appear as a dropdown beneath the text completions rather than floating
    // after the search has committed.
    val showTypeahead = typeaheadResults.isNotEmpty() && suggesting
    val playPreview: (Song) -> Unit = { song ->
        focusManager.clearFocus()
        keyboardController?.hide()
        if (song.videoId == currentSong?.videoId && onToggleCurrent != null) onToggleCurrent()
        else onTopResultPlay(song)
    }
    val allRows = (results as? UiState.Success)?.data.orEmpty()
    var within by rememberSaveable(query, filter, searchingLibrary, searchingAddons) { mutableStateOf<String?>(null) }
    val refining = !within.isNullOrBlank()
    LaunchedEffect(within) {
        if (within != null) listState.scrollToItem(0)
    }
    val resultRows = remember(allRows, within) {
        if (within.isNullOrBlank()) allRows else {
            val match = MusicSearch(within.orEmpty())
            allRows.filter { row ->
                when (row) {
                    is SearchResult.Browse -> match.matches(row.item.title + " " + row.item.subtitle)
                    is SearchResult.Track -> match.matches(row.song.title + " " + row.song.artist)
                    is SearchResult.TopTrack -> match.matches(row.song.title + " " + row.song.artist)
                }
            }
        }
    }
    val primaryArtist = remember(query, resultRows, filter) {
        if (filter != SearchFilter.ALL) null else {
            val match = MusicSearch(query)
            resultRows.filterIsInstance<SearchResult.Browse>().firstOrNull {
                it.item.type == BrowseType.ARTIST && match.exact(it.item.title)
            }
        }
    }
    val tracks = remember(resultRows) {
        resultRows.mapNotNull { row ->
            when (row) {
                is SearchResult.TopTrack -> row.song
                is SearchResult.Track -> row.song
                is SearchResult.Browse -> null
            }
        }
    }
    val topResult = remember(query, resultRows, filter) {
        if (filter != SearchFilter.ALL) null else {
            val promoted = resultRows.firstNotNullOfOrNull { it as? SearchResult.TopTrack }
            val first = resultRows.firstOrNull() as? SearchResult.Track
            promoted ?: first?.takeIf { MusicSearch(query).exact(it.song.title) }
                ?.let { SearchResult.TopTrack(it.song) }
        }
    }
    val sections = remember(resultRows, filter, primaryArtist, topResult) {
        val remaining = resultRows.filterNot {
            it == primaryArtist || (it is SearchResult.Track && it.song.videoId == topResult?.song?.videoId)
        }
        searchSections(remaining, filter)
    }
    val isCurrentRow = remember(tracks, currentSong) { playingRowMatcher(tracks, currentSong) }
    val reduceMotion by AppUi.reduceMotion.collectAsStateWithLifecycle()
    val lightweight by moe.susil.sonora.ui.player.PlayerPlatform.host.lightweightMotion.collectAsStateWithLifecycle()
    val reduced = reduceMotion || lightweight
    // Partition once per history change, preserving rank within each section.
    val recentGroups = remember(history) {
        history.partition { it.entityType == EntityType.ARTIST || it.entityType == EntityType.ALBUM }
    }
    val suggestionFeedback = rememberHaptics()
    // Only a deliberate drag dismisses the keyboard; resetting or restoring
    // the list position on a query change must not steal typing focus.
    LaunchedEffect(listState, focusManager, keyboardController) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                focusManager.clearFocus()
                keyboardController?.hide()
            }
        }
    }
    val loadMore = rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState, results, loadingMore, searchingLibrary, searchingAddons, suggesting, pageError, refining) {
        if (refining || results !is UiState.Success || searchingLibrary || searchingAddons || suggesting || pageError != null) return@LaunchedEffect
        snapshotFlow {
            val layout = listState.layoutInfo
            val total = layout.totalItemsCount
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            if (!loadingMore && total > 0 && lastVisible >= total - 4) total else 0
        }.collect { nearTailTotal ->
            if (nearTailTotal > 0) loadMore.value()
        }
    }
    Column(modifier = modifier.fillMaxSize()) {
        // Search field and filter tabs stay fixed at the top, outside the
        // scrolling list, so they're always reachable rather than scrolling
        // away with the results or recent searches beneath them.
        // The FrostedTopBar is visible on this tab (showing "Search"), so we
        // clear it fully — status bar inset + bar height + breathing gap — so
        // the search field sits cleanly below the bar instead of overlapping it.
        Column(modifier = Modifier.padding(top = topPadding)) {
            if (showField) {
                SearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    onSubmit = onSubmit,
                    focusRequester = focusRequester,
                    placeholder = if (searchingLibrary) {
                        stringResource(Res.string.search_library_hint)
                    } else if (searchingAddons) {
                        stringResource(Res.string.search_addons_hint)
                    } else {
                        stringResource(Res.string.search_hint)
                    },
                    modifier = Modifier.padding(start = PAGE_GUTTER, end = PAGE_GUTTER, bottom = 4.dp),
                )
            }
            if (sourceSwitcher != null) {
                Box(Modifier.padding(start = PAGE_GUTTER, end = PAGE_GUTTER, bottom = 4.dp)) {
                    sourceSwitcher()
                }
            }
            // The filters only mean something once there is a result set to narrow;
            // they stay up for an empty or failed search too, or picking a filter
            // that finds nothing would take away the control needed to leave it.
            // They are YouTube's categories, so the Library source has none.
            // The same selector as the sources above it and a folder's tabs, so
            // the app has one look for "pick one of these".
            if (results != null && !suggesting && !searchingLibrary && !searchingAddons) {
                Row(Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (within == null) {
                        PillSegmentedControl(
                            options = SearchFilter.entries.map { it.label },
                            selectedIndex = filter.ordinal,
                            onSelect = { onFilterChange(SearchFilter.entries[it]) },
                            separateBrutalistChips = true,
                            modifier = Modifier.weight(1f),
                        )
                        if (allRows.size >= 8) IconButton(onClick = { within = "" }) {
                            Icon(SonoraIcons.Search, stringResource(Res.string.search_refine))
                        }
                    } else {
                        val localFocus = remember { FocusRequester() }
                        SearchField(query = within.orEmpty(), onQueryChange = { within = it },
                            onSubmit = { focusManager.clearFocus() }, focusRequester = localFocus,
                            placeholder = stringResource(Res.string.search_refine), modifier = Modifier.weight(1f))
                        LaunchedEffect(localFocus) { localFocus.requestFocus() }
                        IconButton(onClick = { within = null; focusManager.clearFocus() }) {
                            Icon(Icons.Rounded.Close, stringResource(Res.string.search_refine_close))
                        }
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
        ) {
            when {
                searchingLibrary || searchingAddons -> librarySearchResults(
                    query = query.trim(),
                    results = if (searchingAddons) addonResults else libraryResults,
                    addons = searchingAddons,
                    addonLabel = addonLabel,
                    addonHistory = addonHistory,
                    onAddonHistoryClick = onAddonHistoryClick,
                    onAddonHistoryRemove = onAddonHistoryRemove,
                    onAddonHistoryClear = onAddonHistoryClear,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    onSongClick = onLibrarySongClick,
                    onSongLongPress = onSongLongPress,
                    onSongSwipe = onSongSwipe,
                    isBlocked = if (searchingAddons) isBlocked else { _ -> false },
                    onBlockedSongClick = onBlockedSongClick,
                    reduced = reduced,
                    warning = sourceWarning,
                    onRetry = onRetrySource,
                )
                suggesting -> {
                    searchSuggestions(
                        suggestions = suggestions,
                        preview = typeaheadResults.firstOrNull(),
                        onPreviewSong = playPreview,
                        onPreviewBrowse = { item -> focusManager.clearFocus(); onBrowseClick(item) },
                        onLongPress = onTypeaheadLongPress,
                        onSwipe = onSongSwipe,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        reduced = reduced,
                        // Picking one is done typing, so the keyboard comes down
                        // with it and the results get the whole screen.
                        onClick = { term ->
                            suggestionFeedback.play(Haptic.Select)
                            onSuggestionClick(term)
                            focusManager.clearFocus()
                        },
                        onFill = { term -> suggestionFeedback.play(Haptic.Tap); onQueryChange(term) },
                    )
                    if (query.trim().contains(' ') && !query.trim().endsWith(" lyrics", ignoreCase = true)) {
                        item(key = "search:lyrics") {
                            TextButton(onClick = {
                                focusManager.clearFocus()
                                onSuggestionClick(query.trim() + " lyrics")
                            }, modifier = Modifier.padding(horizontal = PAGE_GUTTER)) {
                                Text(stringResource(Res.string.search_lyrics_phrase))
                            }
                        }
                    }
                    if (showTypeahead && typeaheadResults.size > 1) {
                        searchTypeaheadDropdown(
                            typeaheadResults = typeaheadResults.drop(1),
                            onSongClick = playPreview,
                            onSongLongPress = onTypeaheadLongPress,
                            onSongSwipe = onSongSwipe,
                            onBrowseClick = { item ->
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                onBrowseClick(item)
                            },
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                        )
                    }
                }
                results == null -> {
                    item(key = "search:title") {
                        Text(stringResource(Res.string.search),
                            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp).semantics { heading() })
                    }
                    if (discoveryHeader != null) {
                        item(key = "search:discovery-header") {
                            discoveryHeader()
                        }
                    }
                    if (history.isEmpty()) {
                        item(key = "search:idle-empty") { SearchPrompt(voiceText(VoiceLine.SEARCH_EMPTY, stringResource(Res.string.search_empty))) }
                    } else {
                        recentSearches(
                            shortcuts = recentGroups.first,
                            rows = recentGroups.second,
                            reduced = reduced,
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                            onClick = { entity ->
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                onHistoryClick(entity)
                            },
                            onSongLongPress = onSongLongPress,
                            onRemove = onHistoryRemoveEntity ?: { onHistoryRemove(it.id) },
                            onClear = onHistoryClear,
                            onSongSwipe = onSongSwipe,
                        )
                    }
                }
                results is UiState.Loading -> songListSkeleton(circular = filter == SearchFilter.ARTISTS)
                results is UiState.Error -> item(key = "search:error") {
                    MessageState(results.message, actionLabel = stringResource(Res.string.retry), onAction = onSubmit)
                }
                results is UiState.Success -> {
                    if (resultRows.isEmpty()) {
                        item(key = "search:no-matches") {
                            SearchPrompt(if (refining) stringResource(Res.string.search_no_local_matches)
                                else voiceText(VoiceLine.SEARCH_NO_MATCHES, stringResource(Res.string.search_no_matches)))
                        }
                        if (!refining && alternatives.isNotEmpty()) {
                            item(key = "search:try") { SearchHeading(stringResource(Res.string.search_try_also)) }
                            items(alternatives) { term ->
                                SuggestionRow(term, false, { onQueryChange(term) }, { onSuggestionClick(term) })
                            }
                        }
                    }
                    if (primaryArtist != null) {
                        item(key = "search:artist:" + primaryArtist.item.browseId) {
                            BrowseRow(primaryArtist.item, { onBrowseClick(primaryArtist.item) },
                                onBrowseLongPress?.let { { it(primaryArtist.item) } })
                        }
                    }
                    if (filter == SearchFilter.ALL && topResult != null) {
                        item(key = "search:top-result:${topResult.song.videoId}") {
                            SwipeToQueueBox(
                                onSwipeToQueue = { onSongSwipe(topResult.song) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (reduced) Modifier else Modifier.animateItem()),
                            ) {
                                TopResultCard(
                                    song = topResult.song,
                                    isCurrent = isCurrentRow(topResult.song),
                                    isPlaying = onToggleCurrent != null && isPlaying && isCurrentRow(topResult.song),
                                    onPlay = {
                                        if (isCurrentRow(topResult.song) && onToggleCurrent != null) onToggleCurrent()
                                        else onTopResultPlay(topResult.song)
                                    },
                                    onPlaylist = { onTopResultPlaylist(topResult.song) },
                                    onLongPress = { onSongLongPress(topResult.song) },
                                )
                            }
                        }
                    }
                    sections.forEachIndexed { sectionIndex, section ->
                        section.titleRes?.let { titleRes ->
                            item(key = "search-section:$sectionIndex") {
                                Text(
                                    text = stringResource(titleRes),
                                    modifier = Modifier
                                        .padding(
                                            start = PAGE_GUTTER,
                                            end = PAGE_GUTTER,
                                            top = 20.dp,
                                            bottom = 8.dp,
                                        )
                                        .then(if (reduced) Modifier else Modifier.animateItem())
                                        .semantics { heading() },
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = if (tokens.isBrutalist) FontWeight.ExtraBold else FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                        if (filter == SearchFilter.ALL &&
                            (section.titleRes == Res.string.artists || section.titleRes == Res.string.albums)) {
                            item(key = "search:shelf:$sectionIndex:$query") {
                                SearchShelf(remember(section.rows) { section.rows.filterIsInstance<SearchResult.Browse>().map { it.item } },
                                    onBrowseClick, onBrowseLongPress)
                            }
                            return@forEachIndexed
                        }
                        itemsIndexed(
                            items = section.rows,
                            key = { index, row ->
                                when (row) {
                                    is SearchResult.TopTrack -> "top_${row.song.videoId}_${sectionIndex}_$index"
                                    is SearchResult.Track -> "track_${row.song.videoId}_${sectionIndex}_$index"
                                    is SearchResult.Browse -> "browse_${row.item.browseId}_${sectionIndex}_$index"
                                }
                            },
                            contentType = { _, row -> if (row is SearchResult.Browse) "browse" else "track" },
                        ) { index, row ->
                            Column(modifier = if (reduced) Modifier else Modifier.animateItem()) {
                                when (row) {
                                    is SearchResult.TopTrack -> Unit
                                    is SearchResult.Track -> SongRow(
                                        song = row.song,
                                        onClick = {
                                            onSongClick(tracks, tracks.indexOf(row.song).coerceAtLeast(0))
                                        },
                                        onLongPress = { onSongLongPress(row.song) },
                                        onSwipeToQueue = { onSongSwipe(row.song) },
                                        isCurrent = isCurrentRow(row.song),
                                        isPlaying = isPlaying && isCurrentRow(row.song),
                                        searchPlayingStyle = true,
                                    )
                                    is SearchResult.Browse -> BrowseRow(
                                        item = row.item,
                                        onClick = { onBrowseClick(row.item) },
                                        onLongPress = onBrowseLongPress?.let { { it(row.item) } },
                                    )
                                }
                                if (index < section.rows.lastIndex && !tokens.isBrutalist) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = ROW_DIVIDER_INSET),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                    )
                                }
                            }
                        }
                    }
                    if (pageError != null) {
                        item(key = "search:page-error") {
                            MessageState(pageError, actionLabel = stringResource(Res.string.retry), onAction = onRetryPage)
                        }
                    } else if (loadingMore) {
                        songListSkeleton(
                            count = 3,
                            keyPrefix = "skeleton:search:more",
                            circular = filter == SearchFilter.ARTISTS,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchHeading(title: String) {
    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 10.dp).semantics { heading() })
}

@Composable
private fun SearchShelf(
    entries: List<BrowseItem>,
    onOpen: (BrowseItem) -> Unit,
    onHold: ((BrowseItem) -> Unit)? = null,
    onRemove: ((BrowseItem) -> Unit)? = null,
) {
    val tokens = LocalDesignTokens.current
    val uniqueEntries = remember(entries) { entries.distinctBy { it.type to it.browseId } }
    LazyRow(
        contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(uniqueEntries, key = { "${it.type}:${it.browseId}" }) { entry ->
            val artist = entry.type == BrowseType.ARTIST
            val shape = if (artist) CircleShape else if (tokens.isBrutalist) tokens.thumbnailShape else RoundedCornerShape(16.dp)
            Column(Modifier.width(104.dp)
                .longPressMenuClickable(onClick = { onOpen(entry) },
                    onLongClick = onHold?.let { hold -> { hold(entry) } })
                .padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box {
                    AsyncImage(model = entry.thumbnailUrl.artworkAt(ROW_ART_PX),
                        contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(100.dp).clip(shape).thumbnailBorder(shape)
                            .background(MaterialTheme.colorScheme.surfaceVariant))
                    if (onRemove != null) {
                        IconButton(onClick = { onRemove(entry) }, modifier = Modifier.align(Alignment.TopEnd)) {
                            Icon(Icons.Rounded.Close, stringResource(Res.string.recent_search_remove, entry.title),
                                modifier = Modifier.background(MaterialTheme.colorScheme.surface, CircleShape)
                                    .padding(5.dp).size(16.dp))
                        }
                    }
                }
                Text(entry.title, style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp), maxLines = 2,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private data class SearchSection(val titleRes: org.jetbrains.compose.resources.StringResource?, val rows: List<SearchResult>)

/** The unfiltered page is useful only when its mixed result types are readable at a glance. */
private fun searchSections(rows: List<SearchResult>, filter: SearchFilter): List<SearchSection> {
    if (filter != SearchFilter.ALL) return listOf(SearchSection(null, rows.map {
        if (it is SearchResult.TopTrack) SearchResult.Track(it.song) else it
    }))
    // Group once rather than walking the accumulated list for each section.
    val songs = mutableListOf<SearchResult>()
    val artists = mutableListOf<SearchResult>()
    val albums = mutableListOf<SearchResult>()
    val playlists = mutableListOf<SearchResult>()
    val other = mutableListOf<SearchResult>()
    for (row in rows) {
        when (row) {
            is SearchResult.Track -> songs.add(row)
            is SearchResult.TopTrack -> Unit // Displayed in its own promoted card.
            is SearchResult.Browse -> when (row.item.type) {
                BrowseType.ARTIST -> artists.add(row)
                BrowseType.ALBUM -> albums.add(row)
                BrowseType.PLAYLIST -> playlists.add(row)
                BrowseType.OTHER -> other.add(row)
            }
        }
    }
    return listOf(
        SearchSection(Res.string.songs, songs),
        SearchSection(Res.string.artists, artists),
        SearchSection(Res.string.albums, albums),
        SearchSection(Res.string.playlists, playlists),
        SearchSection(Res.string.more, other),
    ).filter { it.rows.isNotEmpty() }
}

/**
 * The Library source's page: the Local Music folder's tracks that match, as
 * plain song rows. An artist or album hit needs no row of its own — every
 * track under that name matches too, so they are already here.
 */
private fun LazyListScope.librarySearchResults(
    query: String,
    results: UiState<List<Song>>?,
    addons: Boolean,
    addonLabel: (Song) -> String?,
    addonHistory: List<String>,
    onAddonHistoryClick: (String) -> Unit,
    onAddonHistoryRemove: (String) -> Unit,
    onAddonHistoryClear: () -> Unit,
    currentSong: Song?,
    isPlaying: Boolean,
    onSongClick: (List<Song>, Int) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onSongSwipe: (Song) -> Unit,
    isBlocked: (Song) -> Boolean,
    onBlockedSongClick: (Song) -> Unit,
    reduced: Boolean = false,
    warning: String? = null,
    onRetry: () -> Unit = {},
) {
    if (warning != null && results is UiState.Success) {
        item(key = "library:partial-error") {
            MessageState(warning, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
        }
    }
    when (results) {
        null -> if (addons && query.isEmpty() && addonHistory.isNotEmpty()) {
            recentAddonSearches(addonHistory, onAddonHistoryClick, onAddonHistoryRemove, onAddonHistoryClear)
        } else item(key = "library:empty") {
            SearchPrompt(
                if (addons) voiceText(VoiceLine.SEARCH_ADDONS_EMPTY, stringResource(Res.string.search_addons_empty))
                else voiceText(VoiceLine.SEARCH_LIBRARY_EMPTY, stringResource(Res.string.search_library_empty)),
            )
        }
        UiState.Loading -> songListSkeleton(keyPrefix = "skeleton:search:library")
        is UiState.Error -> item(key = "library:error") {
            MessageState(results.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
        }
        is UiState.Success -> if (results.data.isEmpty()) {
            item(key = "library:no-match") {
                SearchPrompt(
                    if (addons) {
                        voiceText(VoiceLine.SEARCH_ADDONS_NO_RESULTS, stringResource(Res.string.search_addons_no_results, query), query)
                    } else {
                        voiceText(VoiceLine.SEARCH_LIBRARY_NO_RESULTS, stringResource(Res.string.search_library_no_results, query), query)
                    },
                )
            }
        } else {
            val tracks = results.data
            // Lossless FLAC's lookup candidates retain their original keys,
            // rather than falsely presenting them as confirmed addon streams.
            val firstLookup = if (addons) tracks.indexOfFirst { SourceTrackKeys.parse(it.videoId) == null } else -1
            val isCurrentRow = playingRowMatcher(tracks, currentSong)
            itemsIndexed(
                tracks,
                key = { _, song -> "${if (addons) "addon" else "library"}_${song.videoId}" },
                contentType = { index, _ -> if (index == firstLookup) "lookup-track" else "library-track" },
            ) { index, song ->
                val blocked = isBlocked(song)
                Column(modifier = if (reduced) Modifier else Modifier.animateItem()) {
                    if (index == firstLookup) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                stringResource(Res.string.search_addons_lookup_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                stringResource(Res.string.search_addons_lookup_detail),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    SongRow(
                        song = song,
                        // Dimmed rather than hidden, so the listener can see the
                        // addon has the song and tap to learn why it won't play.
                        modifier = if (blocked) Modifier.alpha(BLOCKED_ROW_ALPHA) else Modifier,
                        onClick = {
                            if (blocked) {
                                onBlockedSongClick(song)
                            } else if (!addons) {
                                onSongClick(tracks, index)
                            } else {
                                // The queue skips blocked rows, or playing through
                                // it would stop at the first one with an error.
                                val playable = tracks.filterNot(isBlocked)
                                val playableIndex = playable.indexOfFirst { it === song }
                                if (playableIndex >= 0) onSongClick(playable, playableIndex)
                            }
                        },
                        onLongPress = { onSongLongPress(song) },
                        onSwipeToQueue = { if (blocked) onBlockedSongClick(song) else onSongSwipe(song) },
                        isCurrent = isCurrentRow(song),
                        isPlaying = isPlaying && isCurrentRow(song),
                        searchPlayingStyle = true,
                        showSourceQuality = addons,
                        trailing = if (addons) {
                            {
                                addonLabel(song)?.let { provider ->
                                    Text(provider, style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 76.dp))
                                }
                            }
                        } else null,
                    )
                    if (index < tracks.lastIndex && !LocalDesignTokens.current.isBrutalist) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = ROW_DIVIDER_INSET),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        )
                    }
                }
            }
        }
    }
}

/** The All response carries its highest-confidence music hit as a promoted card. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun TopResultCard(
    song: Song,
    onPlay: () -> Unit,
    onPlaylist: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
) {
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val tint = if (tokens.isMaterialYou || tokens.isBrutalist) colors.primary
        else rememberArtworkAccent(song.thumbnailUrl)
    val cardShape = if (tokens.isBrutalist) tokens.cardShape else RoundedCornerShape(18.dp)
    val thumbShape = if (tokens.isBrutalist) tokens.thumbnailShape else RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .padding(horizontal = PAGE_GUTTER, vertical = 10.dp),
    ) {
        Text(
            text = stringResource(Res.string.top_result),
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = if (tokens.isBrutalist) FontWeight.ExtraBold else FontWeight.SemiBold,
                letterSpacing = if (tokens.isBrutalist) androidx.compose.ui.unit.TextUnit(-0.2f, androidx.compose.ui.unit.TextUnitType.Sp) else androidx.compose.ui.unit.TextUnit.Unspecified,
            ),
            color = colors.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .let { mod ->
                    if (tokens.isBrutalist) {
                        mod.brutalistHardShadow(tokens.hardShadowOffset, tokens.shadowColor(colors.background), tokens.cardRadius)
                    } else mod
                }
                .clip(cardShape)
                .background(if (tokens.isBrutalist) colors.surface else colors.surfaceContainerLow)
                .then(if (tokens.isBrutalist || tokens.isMaterialYou) Modifier else Modifier.drawWithCache {
                    val wash = Brush.linearGradient(listOf(tint.copy(alpha = .19f), Color.Transparent))
                    onDrawBehind { drawRect(wash) }
                })
                .border(
                    width = if (tokens.isBrutalist) tokens.borderWidth else 0.75.dp,
                    color = when {
                        tokens.isBrutalist -> colors.outline
                        isCurrent -> colors.primary
                        tokens.isMaterialYou -> Color.Transparent
                        else -> colors.outlineVariant.copy(alpha = .65f)
                    },
                    shape = cardShape,
                )
                .longPressMenuClickable(onClick = onPlay, onLongClick = onLongPress)
                .contextClick(onLongPress)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            val stacked = maxWidth < 330.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
            val actions: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPlay, modifier = Modifier.size(48.dp)) {
                        Box(Modifier.size(38.dp).background(colors.primary, if (tokens.isBrutalist) tokens.fieldShape else CircleShape),
                            contentAlignment = Alignment.Center) {
                            Icon(if (isPlaying) Icons.Rounded.Pause else SonoraIcons.Play,
                                stringResource(if (isPlaying) Res.string.pause else Res.string.play),
                                modifier = Modifier.size(20.dp), tint = colors.onPrimary)
                        }
                    }
                    IconButton(onClick = onPlaylist, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(Res.string.playlist_action),
                            modifier = Modifier.size(23.dp), tint = colors.onSurface)
                    }
                    RowMoreButton(onClick = onLongPress, tint = colors.onSurfaceVariant,
                        iconSize = 22.dp, keepWithinRow = tokens.isBrutalist)
                }
            }
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.trackArtSize(52.dp, song.isVideo)) {
                        AsyncImage(
                            model = song.thumbnailUrl?.artworkAt(ROW_ART_PX),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .clip(thumbShape)
                                .then(
                                    if (tokens.isBrutalist) Modifier.border(tokens.borderWidth, colors.outline, thumbShape)
                                    else Modifier.thumbnailBorder(thumbShape),
                                )
                                .background(colors.surfaceVariant),
                        )
                        if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isCurrent) colors.primary else colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = song.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!stacked) actions()
                }
                if (stacked) Box(Modifier.align(Alignment.End).padding(top = 4.dp)) { actions() }
            }
        }
    }
}

internal fun searchCompletions(suggestions: List<String>): List<String> {
    val exact = suggestions.firstOrNull()?.trim().orEmpty()
    return suggestions.asSequence().drop(1).map { it.trim() }
        .filter { it.isNotEmpty() && !it.equals(exact, ignoreCase = true) }
        .distinctBy { it.lowercase() }.take(3).toList()
}

/**
 * What YouTube would complete the half-typed query to, in place of the results
 * while it is being typed.
 *
 * The first row is the text as typed, put there by the view model rather than
 * taken from YouTube's answer, so running exactly what was asked for is always
 * the nearest row to the keyboard rather than something the thumb has to aim
 * past.
 */
private fun LazyListScope.searchSuggestions(
    preview: SearchResult?,
    onPreviewSong: (Song) -> Unit,
    onPreviewBrowse: (BrowseItem) -> Unit,
    onLongPress: ((Song) -> Unit)?,
    onSwipe: (Song) -> Unit,
    currentSong: Song?,
    isPlaying: Boolean,
    reduced: Boolean,
    suggestions: List<String>,
    onClick: (String) -> Unit,
    onFill: (String) -> Unit,
) {
    // This is a list-level inset rather than padding hidden inside the first
    // row. It keeps the gap under the field stable even when that row changes
    // its text or icon treatment.
    item(key = "suggestions:top-inset") { Spacer(Modifier.height(8.dp)) }
    val exact = suggestions.firstOrNull()?.trim().orEmpty()
    if (exact.isNotEmpty()) item(key = "suggestions:query") {
        SuggestionRow(term = exact, isQueryAction = true, onFill = null, onClick = { onClick(exact) })
    }
    if (preview != null) {
        searchTypeaheadDropdown(listOf(preview), onPreviewSong, onLongPress, onSwipe, onPreviewBrowse,
            currentSong, isPlaying, dividerKey = "typeahead:best")
    }
    val choices = searchCompletions(suggestions).take(2)
    itemsIndexed(choices, key = { _, term -> "suggest:$term" }) { _, term ->
        SuggestionRow(
            term = term, isQueryAction = false, onFill = { onFill(term) }, onClick = { onClick(term) },
            modifier = if (reduced) Modifier else Modifier.animateItem(placementSpec = null),
        )
    }
}

/**
 * One typeahead row: tap the text to search it, or the arrow to put it in the
 * field and carry on typing — the pair YouTube, Google and every mobile
 * keyboard's own suggestion strip use, and the reason a longer completion
 * isn't a dead end when it's only nearly right.
 */
@Composable
private fun SuggestionRow(
    term: String,
    isQueryAction: Boolean,
    onFill: (() -> Unit)?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val press = remember { MutableInteractionSource() }
    Row(
        modifier = modifier.heightIn(min = 52.dp)
            .fillMaxWidth()
            .pressScale(press, targetScale = .985f)
            .clickable(interactionSource = press, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick)
            .padding(
                start = PAGE_GUTTER,
                end = 8.dp,
                top = 6.dp,
                bottom = 6.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            SonoraIcons.Search,
            contentDescription = null,
            tint = if (isQueryAction) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(36.dp)
                .background(if (isQueryAction) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                .padding(8.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            // The first row is the deliberate action to search the exact text
            // in the field, not a server-provided completion. Naming it makes
            // the otherwise duplicated wording read as intentional.
            text = if (isQueryAction) """${stringResource(Res.string.search)} "$term"""" else term,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (isQueryAction) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onFill != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onFill),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.NorthWest,
                    contentDescription = stringResource(Res.string.recent_search_edit, term),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            // Match the arrow button's full touch target, not only its width.
            // A width-only spacer made the first row shorter than the ones
            // below, so its vertical rhythm looked visibly uneven.
            Spacer(Modifier.size(48.dp))
        }
    }
}

/**
 * Hybrid dropdown shown beneath text suggestions while typing: a horizontal
 * divider, then live media rows (cover art + title + subtitle) that play on
 * tap and open the song menu on long-press.
 */
private fun LazyListScope.searchTypeaheadDropdown(
    typeaheadResults: List<SearchResult>,
    onSongClick: (Song) -> Unit,
    onSongLongPress: ((Song) -> Unit)?,
    onSongSwipe: (Song) -> Unit,
    onBrowseClick: (BrowseItem) -> Unit,
    currentSong: Song?,
    isPlaying: Boolean,
    dividerKey: String = "typeahead:divider",
) {
    val isCurrentRow = playingRowMatcher(
        typeaheadResults.mapNotNull { (it as? SearchResult.Track)?.song ?: (it as? SearchResult.TopTrack)?.song },
        currentSong,
    )
    item(key = dividerKey) {
        HorizontalDivider(
            modifier = Modifier.padding(start = PAGE_GUTTER, end = PAGE_GUTTER),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        )
    }
    items(typeaheadResults, key = { result ->
        when (result) {
            is SearchResult.Track -> "ta:track:${result.song.videoId}"
            is SearchResult.Browse -> "ta:browse:${result.item.browseId}"
            is SearchResult.TopTrack -> "ta:top:${result.song.videoId}"
        }
    }) { result ->
        when (result) {
            is SearchResult.Track -> TypeaheadSongRow(
                song = result.song,
                onClick = { onSongClick(result.song) },
                onLongPress = onSongLongPress?.let { { it(result.song) } },
                onSwipeToQueue = { onSongSwipe(result.song) },
                isCurrent = isCurrentRow(result.song),
                isPlaying = isPlaying && isCurrentRow(result.song),
            )
            is SearchResult.Browse -> BrowseRow(
                item = result.item,
                onClick = { onBrowseClick(result.item) },
            )
            is SearchResult.TopTrack -> TypeaheadSongRow(
                song = result.song,
                onClick = { onSongClick(result.song) },
                onLongPress = onSongLongPress?.let { { it(result.song) } },
                onSwipeToQueue = { onSongSwipe(result.song) },
                isCurrent = isCurrentRow(result.song),
                isPlaying = isPlaying && isCurrentRow(result.song),
            )
        }
    }
}

/**
 * A single media row inside the typeahead dropdown: 52dp cover art, title,
 * and artist/album subtitle. Tap plays the track; long-press opens the menu.
 */
@Composable
private fun TypeaheadSongRow(
    song: Song,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    onSwipeToQueue: () -> Unit,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
) {
    val artworkShape = LocalDesignTokens.current.thumbnailShape
    SwipeToQueueBox(onSwipeToQueue = onSwipeToQueue, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .longPressMenuClickable(
                    onClick = onClick,
                    onLongClick = onLongPress,
                    liftPadding = PaddingValues(horizontal = PAGE_GUTTER),
                )
                .contextClick(onLongPress)
                .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.trackArtSize(52.dp, song.isVideo)) {
                AsyncImage(
                    model = song.artworkAt(ROW_ART_PX),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .clip(artworkShape)
                        .thumbnailBorder(artworkShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = listOfNotNull(song.artist).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onLongPress != null) {
                RowMoreButton(onClick = onLongPress)
            }
        }
    }
}

/**
 * What was searched for before, shown in place of the results while the field
 * is empty — the same spot Spotify and Apple Music put it, and the reason the
 * blank search page isn't just a sentence any more.
 */
private fun LazyListScope.recentSearches(
    reduced: Boolean,
    shortcuts: List<SearchHistoryEntity>,
    rows: List<SearchHistoryEntity>,
    currentSong: Song?,
    isPlaying: Boolean,
    onClick: (SearchHistoryEntity) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onRemove: (SearchHistoryEntity) -> Unit,
    onClear: () -> Unit,
    onSongSwipe: (Song) -> Unit,
) {
    item(key = "recent:header") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PAGE_GUTTER, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.recent_searches),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .heightIn(min = 48.dp).clickable(onClick = onClear)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.clear),
                    style = MaterialTheme.typography.titleMedium,
                    color = LocalDesignTokens.current.brandAccent(MaterialTheme.colorScheme.background),
                )
            }
        }
    }
    if (shortcuts.isNotEmpty()) {
        item(key = "recent:shortcuts") {
            val entries = remember(shortcuts) {
                shortcuts.map {
                    BrowseItem(it.id, it.title, it.subtitle, it.artworkUrl,
                        if (it.entityType == EntityType.ARTIST) BrowseType.ARTIST else BrowseType.ALBUM)
                }
            }
            fun entity(item: BrowseItem) = shortcuts[entries.indexOf(item)]
            SearchShelf(entries, onOpen = { onClick(entity(it)) }, onRemove = { onRemove(entity(it)) })
        }
    }
    items(rows, key = { "recent:${it.entityType}:${it.id}" }) { entity ->
        // A recent track gets the same menu and swipe as a result row, so it can
        // be queued without interrupting what's playing. The ids an old build
        // saved as raw queries ("q:…") have no track behind them.
        val song = entity.toSong()
        Box(if (reduced) Modifier else Modifier.animateItem()) {
            RecentSearchEntityRow(
                entity = entity,
                isCurrent = entity.entityType == EntityType.TRACK && entity.id == currentSong?.videoId,
                isPlaying = isPlaying,
                onClick = { onClick(entity) },
                onLongPress = song?.let { { onSongLongPress(it) } },
                onRemove = { onRemove(entity) },
                onSwipeToQueue = song?.let { { onSongSwipe(it) } },
            )
        }
    }
}

/** The Addons tab's recents: just the words that were searched, no song behind them. */
private fun LazyListScope.recentAddonSearches(
    history: List<String>,
    onClick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
) {
    item(key = "addon-recent:header") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PAGE_GUTTER, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.recent_searches),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .heightIn(min = 48.dp).clickable(onClick = onClear)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.clear),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
    items(history, key = { "addon-recent:$it" }) { term ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick(term) }
                .padding(start = PAGE_GUTTER, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                SonoraIcons.Clock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = term,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { onRemove(term) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(Res.string.recent_search_remove, term),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Spotify-style entity row: square thumbnail, bold title, subtitle with type,
 * and a removal button. Tapping navigates to the entity or plays it directly;
 * holding a track opens its menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentSearchEntityRow(
    entity: SearchHistoryEntity,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    onRemove: () -> Unit,
    onSwipeToQueue: (() -> Unit)? = null,
) {
    SwipeToQueueBox(
        onSwipeToQueue = onSwipeToQueue,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .longPressMenuClickable(
                    onClick = onClick,
                    onLongClick = onLongPress,
                    liftPadding = PaddingValues(start = PAGE_GUTTER, end = 8.dp),
                )
                .contextClick(onLongPress)
                .padding(start = PAGE_GUTTER, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val artShape = if (entity.entityType == EntityType.ARTIST) {
                CircleShape
            } else {
                LocalDesignTokens.current.thumbnailShape
            }
            Box(Modifier.size(52.dp)) {
                if (entity.id.startsWith("q:")) {
                    Icon(SonoraIcons.Search, null, modifier = Modifier.align(Alignment.Center).size(22.dp))
                } else AsyncImage(
                    model = entity.artworkUrl.artworkAt(ROW_ART_PX),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(artShape)
                        .thumbnailBorder(artShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                if (isCurrent && isPlaying) {
                    SearchPlayingBars(Modifier.align(Alignment.Center))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = entity.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (entity.id.startsWith("q:")) stringResource(Res.string.search) else entity.subtitle.ifBlank { entity.entityType.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) } },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(Res.string.recent_search_remove, entity.title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BrowseRow(
    item: BrowseItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    isPinned: Boolean = false,
) {
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val artworkShape = if (item.type == BrowseType.ARTIST) CircleShape else tokens.thumbnailShape
    val shape = tokens.fieldShape
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tokens.isBrutalist) Modifier.padding(horizontal = PAGE_GUTTER, vertical = 4.dp)
                .clip(shape).background(colors.surface).border(1.dp, colors.outline, shape) else Modifier)
            .longPressMenuClickable(
                onClick = onClick,
                onLongClick = onLongPress,
                liftPadding = PaddingValues(horizontal = PAGE_GUTTER),
            )
            .contextClick(onLongPress)
            .padding(horizontal = if (tokens.isBrutalist) 8.dp else PAGE_GUTTER, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = item.thumbnailUrl.artworkAt(ROW_ART_PX),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(52.dp)
                .clip(artworkShape)
                .thumbnailBorder(artworkShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.subtitle.ifBlank { item.type.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) } },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isPinned) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = SonoraIcons.Pin,
                contentDescription = stringResource(Res.string.pinned),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** How far an addon row the quality setting won't play is dimmed; Material's disabled level. */
private const val BLOCKED_ROW_ALPHA = 0.38f
