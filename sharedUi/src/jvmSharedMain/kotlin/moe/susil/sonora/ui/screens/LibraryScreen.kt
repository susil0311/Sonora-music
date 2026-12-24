package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.theme.MidnightTokens
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.MutableInteractionSource
import moe.susil.sonora.ui.components.pressScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import moe.susil.sonora.ui.components.rememberFilteredPlaylists
import moe.susil.sonora.data.model.BrowseItem
import moe.susil.sonora.data.model.BrowseType
import moe.susil.sonora.data.model.inPlaylistOrder
import moe.susil.sonora.data.settings.LibraryViewType
import moe.susil.sonora.sharedui.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import moe.susil.sonora.ui.components.ShelfRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.data.YtMusicRepository
import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.LibraryPage
import moe.susil.sonora.data.model.ShelfItem
import moe.susil.sonora.data.model.UiState
import moe.susil.sonora.data.settings.LibrarySort
import moe.susil.sonora.ui.AppUi
import moe.susil.sonora.ui.icons.SonoraIcons
import moe.susil.sonora.ui.components.LIBRARY_GRID_SPACING
import moe.susil.sonora.ui.components.MessageState
import moe.susil.sonora.ui.components.PAGE_GUTTER
import moe.susil.sonora.ui.components.PullToRefresh
import moe.susil.sonora.ui.components.SHELF_CARD_WIDTH
import moe.susil.sonora.ui.components.libraryGrid
import moe.susil.sonora.ui.components.librarySkeleton

/**
 * The signed-in library: the saved collections, as shelves of cards.
 *
 * Deliberately only the collections. This page used to end with two runs of
 * track rows — "Liked Music" and "Songs" — which are two overlapping answers
 * to the same question and read as one list that couldn't make up its mind: a
 * track that stopped being liked didn't leave the page, it moved down it, into
 * a section most people had taken for more of the same. Liked Music is a
 * playlist, and it is reached the way every other playlist here is, by opening
 * its card.
 *
 * The liked list is still fetched — it is what the rest of the app reads a
 * track's rating off (see MainViewModel's `likeStatuses`); it just isn't a
 * second place to browse it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    signedIn: Boolean,
    state: UiState<LibraryPage>,
    listState: LazyListState,
    onShelfItemClick: (ShelfItem) -> Unit,
    onShelfItemLongPress: (ShelfItem) -> Unit,
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)? = null,
    /**
     * A shelf's "Show all" — every shelf's row here stops at five cards (see
     * [LibraryGridShelf]), so this is the only way to reach whatever didn't
     * fit.
     */
    onShowAll: (HomeShelf) -> Unit,
    /**
     * The way in to Replay at the head of the page — the row of Replay cards,
     * their placeholders while the history is read, or nothing at all.
     */
    replay: @Composable () -> Unit,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    /**
     * The device's folders — downloads, local files, the remote libraries this
     * build supports — drawn as a list under the Replay cards. Built by the
     * app, since which of those exist is the platform's business.
     */
    links: List<LibraryLink>,
    /**
     * The "On device" shelf under that list: the releases kept on this device
     * whole. Left off the page entirely while there are none.
     */
    deviceItems: List<ShelfItem>,
    /** The big "Library" heading; the desktop's pages carry none. */
    showTitle: Boolean = true,
    customPlaylistIds: List<String>? = null,
) {
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val onDevice = stringResource(Res.string.on_device)
    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            if (showTitle) {
                item(key = "library-title") {
                    Text(
                        text = stringResource(Res.string.library),
                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp)
                            .semantics { heading() },
                    )
                }
            }
            item(key = "replay") { replay() }
            if (links.isNotEmpty()) {
                item(key = "links") { LibraryLinkList(links = links, onClick = onShelfItemClick) }
            }
            if (deviceItems.isNotEmpty()) {
                item(key = "library-on-device") {
                    val onDeviceShelf = HomeShelf(title = onDevice, items = deviceItems)
                    LibraryGridShelf(
                        shelf = onDeviceShelf,
                        onItemClick = onShelfItemClick,
                        onItemLongPress = onShelfItemLongPress,
                        onShowAll = { onShowAll(onDeviceShelf) },
                    )
                }
            }
            if (!signedIn) {
                item(key = "shelf:$PLAYLISTS") {
                    val emptyPlaylists = HomeShelf(PLAYLISTS, emptyList())
                    PlaylistShelf(
                        shelf = emptyPlaylists,
                        onItemClick = onShelfItemClick,
                        onItemLongPress = onShelfItemLongPress,
                        onNewPlaylist = onNewPlaylist,
                        onImportSpotifyPlaylist = onImportSpotifyPlaylist,
                        onShowAll = { onShowAll(emptyPlaylists) },
                    )
                }
                item(key = "library-signed-out") {
                    MessageState(
                        message = stringResource(Res.string.library_sign_in_description),
                        actionLabel = stringResource(Res.string.sign_in),
                        onAction = onSignIn,
                    )
                }
                return@LazyColumn
            }
            when (state) {
                is UiState.Loading -> librarySkeleton()
                is UiState.Error -> item(key = "library-error") {
                    MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                }
                is UiState.Success -> {
                    // A fresh account has no Playlists shelf at all, and that
                    // is exactly the account most in need of the button that
                    // makes one — so the row is drawn either way, empty but
                    // for the tile that creates the first playlist.
                    val shelves = state.data.shelves
                    if (shelves.none { it.title == PLAYLISTS }) {
                        item(key = "shelf:$PLAYLISTS") {
                            val emptyPlaylists = HomeShelf(PLAYLISTS, emptyList())
                            PlaylistShelf(
                                shelf = emptyPlaylists,
                                onItemClick = onShelfItemClick,
                                onItemLongPress = onShelfItemLongPress,
                                onNewPlaylist = onNewPlaylist,
                                onImportSpotifyPlaylist = onImportSpotifyPlaylist,
                                onShowAll = { onShowAll(emptyPlaylists) },
                            )
                        }
                    }
                    val occurrences = mutableMapOf<String, Int>()
                    shelves.forEach { shelf ->
                        val occurrence = occurrences.getOrDefault(shelf.title, 0)
                        occurrences[shelf.title] = occurrence + 1
                        item(key = "library-shelf:$occurrence:${shelf.title}") {
                            if (shelf.title == PLAYLISTS) {
                                val displayed = remember(shelf, pinnedPlaylists, customPlaylistIds) {
                                    shelf.inLibraryOrder(pinnedPlaylists, LibrarySort.DEFAULT, customPlaylistIds)
                                }
                                PlaylistShelf(
                                    shelf = displayed,
                                    onItemClick = onShelfItemClick,
                                    onItemLongPress = onShelfItemLongPress,
                                    onNewPlaylist = onNewPlaylist,
                                    onImportSpotifyPlaylist = onImportSpotifyPlaylist,
                                    onShowAll = { onShowAll(displayed) },
                                    pinnedPlaylists = pinnedPlaylists,
                                )
                            } else {
                                LibraryGridShelf(
                                    shelf = shelf,
                                    onItemClick = onShelfItemClick,
                                    onItemLongPress = onShelfItemLongPress,
                                    onShowAll = { onShowAll(shelf) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One of the Library's folder rows: the page [item] opens, behind [icon]. */
/** [logo], when set, is drawn in place of [icon] — a service's own mark. */
data class LibraryLink(val item: ShelfItem, val icon: ImageVector, val logo: DrawableResource? = null)

/** Restrained category tint for each Library shortcut icon tile. */
private fun libraryLinkAccent(browseId: String?, fallback: Color, dark: Boolean): Color = when {
    browseId == YtMusicRepository.LIKED_MUSIC || browseId?.endsWith("liked") == true || browseId == "LM" ->
        if (dark) MidnightTokens.crimsonDark else MidnightTokens.crimsonLight
    browseId == "local:downloads" -> if (dark) Color(0xFF7FA8FF) else Color(0xFF2855A8)
    browseId == "local:all" -> if (dark) Color(0xFF7BC49B) else Color(0xFF2E6F4E)
    browseId == "local:cache" -> if (dark) Color(0xFFC29CD6) else Color(0xFF6B3E82)
    browseId == "app:playlists" -> if (dark) Color(0xFFE0B88A) else Color(0xFF7E572E)
    browseId == "app:artists" -> if (dark) Color(0xFF9AC8C3) else Color(0xFF336661)
    else -> fallback
}

/**
 * A compact group of Library destinations, aligned with the same card
 * treatment and row rhythm used in Settings.
 */
@Composable
private fun LibraryLinkList(links: List<LibraryLink>, onClick: (ShelfItem) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val haptics = rememberHaptics()
    val shape = RoundedCornerShape(MidnightTokens.cardRadius)
    Column(Modifier.padding(horizontal = PAGE_GUTTER).padding(top = 4.dp, bottom = MidnightTokens.shelfSpacing)
        .clip(shape).background(colors.surfaceContainerLow)
        .border(0.75.dp, colors.outlineVariant.copy(alpha = .75f), shape)) {
        links.forEachIndexed { index, link ->
            val iconTint = libraryLinkAccent(link.item.browseId, colors.primary, dark)
            val iconBg = if (link.logo != null) {
                colors.surfaceContainerHigh
            } else {
                iconTint.copy(alpha = if (dark) 0.16f else 0.12f)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
                    .clickable { haptics.play(Haptic.Tap); onClick(link.item) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Box(Modifier.size(38.dp).background(iconBg,
                    RoundedCornerShape(MidnightTokens.thumbnailRadius)), contentAlignment = Alignment.Center) {
                    if (link.logo != null) {
                        Icon(painter = painterResource(link.logo), contentDescription = null,
                            tint = colors.onSurface, modifier = Modifier.size(21.dp))
                    } else {
                        Icon(imageVector = link.icon, contentDescription = null,
                            tint = iconTint, modifier = Modifier.size(21.dp))
                    }
                }
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Text(link.item.title, style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (link.item.subtitle.isNotBlank()) {
                        Text(link.item.subtitle, style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Icon(SonoraIcons.ChevronRight, contentDescription = null,
                    tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
            if (index < links.lastIndex) HorizontalDivider(
                modifier = Modifier.padding(start = 65.dp, end = 14.dp),
                thickness = 0.5.dp, color = colors.outlineVariant.copy(alpha = 0.55f),
            )
        }
    }
}

/**
 * The one shelf on this page that can be written to: it leads with the tile
 * that creates a playlist, and holding a card gets rename and delete on top of
 * the queue actions every other shelf's menu offers.
 */
@Composable
private fun PlaylistShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)? = null,
    onShowAll: () -> Unit,
    pinnedPlaylists: List<String> = emptyList(),
) {
    val newPlaylistLabel = stringResource(Res.string.new_playlist)
    val newPlaylistSubtitle = stringResource(Res.string.saved_to_youtube_music)
    val importLabel = stringResource(Res.string.import_spotify)
    val importSubtitle = stringResource(Res.string.import_spotify_subtitle)
    val creationCards: List<Pair<String, @Composable () -> Unit>> = buildList {
        add("new-playlist" to {
            NewShelfCard(
                icon = SonoraIcons.Plus,
                label = newPlaylistLabel,
                subtitle = newPlaylistSubtitle,
                onClick = onNewPlaylist,
            )
        })
        if (onImportSpotifyPlaylist != null) {
            add("import-spotify" to {
                NewShelfCard(
                    icon = SonoraIcons.Download,
                    label = importLabel,
                    subtitle = importSubtitle,
                    onClick = onImportSpotifyPlaylist,
                    logo = Res.drawable.spotify_logo,
                )
            })
        }
    }

    val hasPlaylists = shelf.items.isNotEmpty()

    LibraryGridShelf(
        shelf = shelf,
        onItemClick = onItemClick,
        onItemLongPress = onItemLongPress,
        onShowAll = onShowAll,
        pinnedPlaylists = pinnedPlaylists,
        leadingCards = if (!hasPlaylists) creationCards else emptyList(),
        trailingCards = if (hasPlaylists) creationCards else emptyList(),
        alwaysShowAll = true,
    )
}

/** A Library shelf's preview row never swipes past this many cards. */
private const val LIBRARY_ROW_MAX_ITEMS = 5

/**
 * A Library shelf: a sideways-scrolling row of [SHELF_CARD_WIDTH] cards, the
 * same as every other shelf, but stopped at [LIBRARY_ROW_MAX_ITEMS] rather
 * than left to run the shelf's whole length — with a "Show all" beside the
 * title whenever there's more than that, opening the rest as a
 * vertically-scrolling grid instead. See [LibraryGridPage].
 */
@Composable
internal fun LibraryGridShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onShowAll: () -> Unit,
    leadingCards: List<Pair<String, @Composable () -> Unit>> = emptyList(),
    trailingCards: List<Pair<String, @Composable () -> Unit>> = emptyList(),
    alwaysShowAll: Boolean = false,
    pinnedPlaylists: List<String> = emptyList(),
) {
    val extraCount = leadingCards.size + trailingCards.size
    val visibleItems = remember(shelf.items, extraCount) {
        shelf.items.take((LIBRARY_ROW_MAX_ITEMS - extraCount).coerceAtLeast(0))
    }
    val cardKeys = remember(visibleItems) { shelfCardKeys(visibleItems) }
    Column(Modifier.padding(bottom = MidnightTokens.shelfSpacing)) {
        SectionHeader(
            title = shelf.title,
            subtitle = shelf.subtitle,
            onShowAll = onShowAll.takeIf { alwaysShowAll || shelf.items.size + extraCount > LIBRARY_ROW_MAX_ITEMS },
        )
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            flingBehavior = ScrollableDefaults.flingBehavior(),
        ) {
            leadingCards.forEach { (key, card) -> item(key = "leading:$key") { card() } }
            items(visibleItems.size, key = { cardKeys[it] }) { index ->
                val item = visibleItems[index]
                ShelfCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                )
            }
            trailingCards.forEach { (key, card) -> item(key = "trailing:$key") { card() } }
        }
    }
}

/**
 * One key per card in a shelf row, unique however the cards repeat. A lazy row
 * throws on a key it has seen twice, and two cards can share a browse id (a
 * shelf that lists one twice) or, with none, a title. Prefixed so no card's
 * key can be the row's "leading" or "trailing" card's.
 */
internal fun shelfCardKeys(items: List<ShelfItem>): List<String> {
    val seen = HashMap<String, Int>()
    return items.map { item ->
        val identity = item.browseId ?: item.videoId ?: item.title
        val base = "card:${identity.length}:$identity"
        val count = (seen[base] ?: 0) + 1
        seen[base] = count
        "$base:$count"
    }
}

@Composable
fun LibraryGridPage(
    shelf: HomeShelf,
    gridState: LazyGridState,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onNewPlaylist: (() -> Unit)? = null,
    searching: Boolean = false,
    viewType: LibraryViewType = LibraryViewType.GRID,
    customPlaylistIds: List<String>? = null,
    playlistScope: String? = null,
    onSetPins: ((List<String>) -> Unit)? = null,
    pinLimit: Int = 5,
) {
    var draftPins by remember(shelf.title, playlistScope, searching) { mutableStateOf<List<String>?>(null) }
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val librarySort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    val playlists = shelf.title == PLAYLISTS
    val albums = shelf.title.equals("Albums", ignoreCase = true)
    val gridView = (!playlists && !albums) || viewType == LibraryViewType.GRID
    val reduced by AppUi.reduceMotion.collectAsStateWithLifecycle()
    val layoutReveal = remember { Animatable(1f) }
    var previousGridView by remember { mutableStateOf(gridView) }
    LaunchedEffect(gridView, reduced) {
        val changed = previousGridView != gridView
        previousGridView = gridView
        if (reduced) layoutReveal.snapTo(1f)
        else if (changed) {
            // Keep one grid and its scroll state. Crossfading two grids would
            // compose two sets of image requests and briefly duplicate actions.
            layoutReveal.snapTo(0f)
            layoutReveal.animateTo(1f, tween(MidnightTokens.quickMotionMs))
        }
    }
    var query by rememberSaveable(shelf.title, playlistScope, searching) { mutableStateOf("") }
    val ordered = remember(shelf, pinnedPlaylists, librarySort, customPlaylistIds) {
        shelf.inLibraryOrder(pinnedPlaylists, librarySort, customPlaylistIds).items
    }
    val visible = if (playlists || albums) {
        rememberFilteredPlaylists(ordered, query) { "${it.title} ${it.subtitle}" }
    } else ordered
    val cardKeys = remember(visible) { shelfCardKeys(visible) }
    val canCreate = onNewPlaylist != null && query.isBlank()

    BoxWithConstraints(modifier.fillMaxSize()) {
        val grid = libraryGrid(maxWidth - PAGE_GUTTER * 2)
        Column {
            val manage = playlists && onSetPins != null && !searching && ordered.isNotEmpty()
            if (manage) {
                Row(Modifier.fillMaxWidth().padding(top = contentPadding.calculateTopPadding())
                    .padding(horizontal = PAGE_GUTTER), verticalAlignment = Alignment.CenterVertically) {
                    val pins = draftPins
                    if (pins == null) {
                        androidx.compose.material3.TextButton(onClick = { draftPins = pinnedPlaylists }) { Text(stringResource(Res.string.library_manage_pins)) }
                    } else {
                        Text(stringResource(Res.string.library_pin_count, pins.size, pinLimit), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        androidx.compose.material3.TextButton(onClick = { draftPins = null }) { Text(stringResource(Res.string.cancel)) }
                        androidx.compose.material3.TextButton(onClick = { onSetPins?.invoke(pins); draftPins = null }) { Text(stringResource(Res.string.library_save_pins)) }
                    }
                }
            }
            if (searching) {
                LibraryFilterField(
                    query = query,
                    onQueryChange = { query = it },
                    albums = albums,
                    modifier = Modifier.fillMaxWidth()
                        .padding(top = contentPadding.calculateTopPadding(), bottom = 8.dp)
                        .padding(horizontal = PAGE_GUTTER),
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (gridView) grid.columns else 1),
                state = gridState,
                contentPadding = if (searching || manage) PaddingValues(bottom = contentPadding.calculateBottomPadding()) else contentPadding,
                horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
                verticalArrangement = Arrangement.spacedBy(if (gridView) 20.dp else 0.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = 0.78f + layoutReveal.value * 0.22f
                    translationY = 4.dp.toPx() * (1f - layoutReveal.value)
                }.then(if (gridView) Modifier.padding(horizontal = PAGE_GUTTER) else Modifier),
            ) {
                if (playlists && ordered.isEmpty() && canCreate && draftPins == null) {
                    item(key = "first-playlist-hint", span = { GridItemSpan(maxLineSpan) }) {
                        Text(stringResource(Res.string.library_first_playlist_hint),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = if (gridView) 0.dp else PAGE_GUTTER, vertical = 8.dp),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (canCreate && onNewPlaylist != null && draftPins == null) {
                    item(key = "leading") {
                        if (gridView) {
                            NewShelfCard(
                                icon = SonoraIcons.Plus,
                                label = stringResource(Res.string.new_playlist),
                                subtitle = stringResource(Res.string.saved_to_youtube_music),
                                onClick = onNewPlaylist,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            val haptics = rememberHaptics()
                            val interaction = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .pressScale(interaction, targetScale = 0.985f)
                                    .clip(RoundedCornerShape(MidnightTokens.fieldRadius))
                                    .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current,
                                        onClick = { haptics.play(Haptic.Tap); onNewPlaylist() })
                                    .padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier.size(52.dp)
                                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(MidnightTokens.thumbnailRadius)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(SonoraIcons.Plus, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    text = stringResource(Res.string.new_playlist),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                    }
                }
                if (visible.isEmpty() && ((playlists && (shelf.items.isNotEmpty() || !canCreate)) || (albums && query.isNotBlank()))) {
                    item(key = "no-matches", span = { GridItemSpan(maxLineSpan) }) {
                        if (query.isNotBlank()) {
                            MessageState(
                                stringResource(if (albums) Res.string.search_no_matches else Res.string.library_playlist_no_matches),
                                actionLabel = stringResource(Res.string.clear_search),
                                onAction = { query = "" },
                            )
                        } else {
                            MessageState(stringResource(Res.string.no_playlists_in_filter))
                        }
                    }
                }
                items(visible.size, key = { cardKeys[it] }) { index ->
                    val item = visible[index]
                    val id = item.browseId
                    val pins = draftPins
                    fun toggle() {
                        if (pins == null || id == null) return
                        draftPins = when {
                            id in pins -> pins - id
                            pins.size < pinLimit -> pins + id
                            else -> pins
                        }
                    }
                    Box {
                        LibraryGridEntry(
                            item = item,
                            gridView = gridView,
                            browseType = if (albums) BrowseType.ALBUM else BrowseType.PLAYLIST,
                            isPinned = playlists && id != null && id in (pins ?: pinnedPlaylists),
                            onClick = { if (pins != null) toggle() else onItemClick(item) },
                            onLongPress = { if (pins != null) toggle() else onItemLongPress(item) },
                        )
                        if (!gridView && index < visible.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.align(Alignment.BottomCenter).padding(start = moe.susil.sonora.ui.components.ROW_DIVIDER_INSET),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            )
                        }
                        if (pins != null && id != null) androidx.compose.material3.Checkbox(
                            checked = id in pins, onCheckedChange = { toggle() },
                            enabled = id in pins || pins.size < pinLimit,
                            modifier = Modifier.align(Alignment.TopEnd).background(MaterialTheme.colorScheme.surface, CircleShape),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryGridEntry(
    item: ShelfItem,
    gridView: Boolean,
    browseType: BrowseType,
    isPinned: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    if (gridView) {
        ShelfCard(
            item = item,
            onClick = onClick,
            onLongPress = onLongPress,
            modifier = Modifier.fillMaxWidth(),
            isPinned = isPinned,
        )
    } else {
        BrowseRow(
            item = BrowseItem(
                browseId = item.browseId.orEmpty(),
                title = item.title,
                subtitle = item.subtitle,
                thumbnailUrl = item.thumbnailUrl,
                type = browseType,
            ),
            onClick = onClick,
            onLongPress = onLongPress,
            isPinned = isPinned,
        )
    }
}

@Composable
private fun LibraryFilterField(
    query: String,
    onQueryChange: (String) -> Unit,
    albums: Boolean,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    moe.susil.sonora.ui.components.SearchField(
        query = query,
        onQueryChange = onQueryChange,
        onSubmit = { keyboard?.hide() },
        focusRequester = focusRequester,
        placeholder = stringResource(if (albums) Res.string.search else Res.string.filter_playlists_hint),
        modifier = modifier,
    )
}

/**
 * Moves whichever of this shelf's cards are in [pinned] to the front, in the
 * order they were pinned, leaving everything else in its existing order behind
 * them.
 *
 * A no-op on any shelf that isn't Playlists: [pinned] only ever holds playlist
 * browse ids, so an album or artist shelf never has a card that matches.
 */
internal fun HomeShelf.pinnedFirst(pinned: List<String>): HomeShelf {
    if (pinned.isEmpty()) return this
    val byId = items.filter { it.browseId != null }.associateBy { it.browseId }
    val pinnedItems = pinned.mapNotNull { byId[it] }
    if (pinnedItems.isEmpty()) return this
    val pinnedSet = pinnedItems.toSet()
    return copy(items = pinnedItems + items.filter { it !in pinnedSet })
}

/**
 * A card's title is all a Library shelf carries, so [LibrarySort.DEFAULT] is
 * the only option that isn't alphabetical — everything else sorts on it.
 */
fun HomeShelf.inLibraryOrder(
    pinned: List<String>,
    sort: LibrarySort,
    customPlaylistIds: List<String>?,
): HomeShelf = if (customPlaylistIds == null) pinnedFirst(pinned).sortedForLibrary(sort)
else copy(items = items.inPlaylistOrder(customPlaylistIds))

internal fun HomeShelf.sortedForLibrary(sort: LibrarySort): HomeShelf = when (sort) {
    LibrarySort.DEFAULT -> this
    LibrarySort.TITLE_ASC -> copy(items = items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }))
    LibrarySort.TITLE_DESC -> copy(
        items = items.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title }),
    )
}

/** The library feed whose cards are the account's own — see [PlaylistShelf]. */
private const val PLAYLISTS = YtMusicRepository.PLAYLISTS_SHELF
