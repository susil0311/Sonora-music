package moe.susil.sonora.ui.screens

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.SolidColor
import moe.susil.sonora.ui.components.rememberFilteredPlaylists
import moe.susil.sonora.data.model.BrowseItem
import moe.susil.sonora.data.model.BrowseType
import moe.susil.sonora.data.model.inPlaylistOrder
import moe.susil.sonora.data.settings.LibraryViewType
import moe.susil.sonora.sharedui.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.graphics.Color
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
    recentDownloads: (@Composable () -> Unit)? = null,
    hiddenLinks: Set<String> = emptySet(),
    onHiddenLinks: ((Set<String>) -> Unit)? = null,
) {
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val onDevice = stringResource(Res.string.on_device)
    var editing by rememberSaveable { mutableStateOf(false) }
    val visibleLinks = links.filterNot { it.item.browseId in hiddenLinks }
    if (editing && onHiddenLinks != null) {
        var draft by remember(hiddenLinks) { mutableStateOf(hiddenLinks) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Library shortcuts") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(links.size) { i ->
                        val link = links[i].item
                        val id = link.browseId
                        if (id != null) Row(
                            Modifier.fillMaxWidth().clickable { draft = if (id in draft) draft - id else draft + id }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.Checkbox(id !in draft, null)
                            Text(link.title, Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { onHiddenLinks(draft); editing = false }) { Text("Save") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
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
                item {
                    Row(Modifier.fillMaxWidth().padding(end = PAGE_GUTTER), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(Res.string.library),
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f).padding(start = PAGE_GUTTER, top = 8.dp, bottom = 8.dp),
                    )
                    if (onHiddenLinks != null) androidx.compose.material3.TextButton(onClick = { editing = true }) { Text("Edit") }
                    }
                }
            }
            if (visibleLinks.isNotEmpty()) {
                item(key = "links") { LibraryLinkList(links = visibleLinks, onClick = onShelfItemClick) }
            }
            if (recentDownloads != null) item(key = "recent-downloads") { recentDownloads() }
            item(key = "replay") { replay() }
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
                item {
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
                is UiState.Error -> item {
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
                                val displayed = shelf.inLibraryOrder(pinnedPlaylists, LibrarySort.DEFAULT, customPlaylistIds)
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

/**
 * The folders as a plain list — icon, name, chevron, hairlines between — the
 * way a music app's library has always opened, rather than as cards that all
 * look alike because none of them has artwork.
 */
@Composable
private fun LibraryLinkList(links: List<LibraryLink>, onClick: (ShelfItem) -> Unit) {
    Column(Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(22.dp))) {
        links.forEachIndexed { index, link ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .clickable { onClick(link.item) }
                    .padding(horizontal = PAGE_GUTTER),
            ) {
                if (link.logo != null) {
                    // A mark, not a glyph: white on dark, black on light, with
                    // its cut-outs left clear.
                    Icon(
                        painter = painterResource(link.logo),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(LINK_ICON_SIZE),
                    )
                } else {
                    Icon(
                        imageVector = link.icon,
                        contentDescription = null,
                        tint = listOf(MaterialTheme.colorScheme.primary, Color(0xFF9272EF), Color(0xFF239E9C), Color(0xFFDB7345))[index % 4],
                        modifier = Modifier.size(LINK_ICON_SIZE),
                    )
                }
                Spacer(Modifier.width(LINK_ICON_GAP))
                Text(
                    text = link.item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = SonoraIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .6f),
                    modifier = Modifier.size(20.dp),
                )
            }
            if (index < links.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = PAGE_GUTTER + LINK_ICON_SIZE + LINK_ICON_GAP),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

private val LINK_ICON_SIZE = 24.dp
private val LINK_ICON_GAP = 16.dp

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
    val creationCards: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING)) {
            NewShelfCard(
                icon = SonoraIcons.Plus,
                label = stringResource(Res.string.new_playlist),
                subtitle = stringResource(Res.string.saved_to_youtube_music),
                onClick = onNewPlaylist,
            )
            if (onImportSpotifyPlaylist != null) {
                NewShelfCard(
                    icon = SonoraIcons.Download,
                    label = stringResource(Res.string.import_spotify),
                    subtitle = stringResource(Res.string.import_spotify_subtitle),
                    onClick = onImportSpotifyPlaylist,
                    logo = Res.drawable.spotify_logo,
                )
            }
        }
    }

    val hasPlaylists = shelf.items.isNotEmpty()

    LibraryGridShelf(
        shelf = shelf,
        onItemClick = onItemClick,
        onItemLongPress = onItemLongPress,
        onShowAll = onShowAll,
        pinnedPlaylists = pinnedPlaylists,
        leadingCard = if (!hasPlaylists) creationCards else null,
        trailingCard = if (hasPlaylists) creationCards else null,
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
 *
 * [leadingCard], if given, occupies the first slot and counts against that
 * cap — see [PlaylistShelf].
 */
@Composable
internal fun LibraryGridShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onShowAll: () -> Unit,
    leadingCard: (@Composable () -> Unit)? = null,
    trailingCard: (@Composable () -> Unit)? = null,
    alwaysShowAll: Boolean = false,
    pinnedPlaylists: List<String> = emptyList(),
) {
    val extraCount = (if (leadingCard != null) 1 else 0) + (if (trailingCard != null) 1 else 0)
    val visibleItems = shelf.items.take((LIBRARY_ROW_MAX_ITEMS - extraCount).coerceAtLeast(0))
    val cardKeys = remember(visibleItems) { shelfCardKeys(visibleItems) }
    Column(Modifier.padding(bottom = 26.dp)) {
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
            leadingCard?.let { card -> item(key = "leading") { card() } }
            items(visibleItems.size, key = { cardKeys[it] }) { index ->
                val item = visibleItems[index]
                ShelfCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    shelfOrigin = "library/" + shelf.title,
                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                )
            }
            trailingCard?.let { card -> item(key = "trailing") { card() } }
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
        val base = "card:" + (item.browseId ?: item.videoId ?: item.title)
        val count = (seen[base] ?: 0) + 1
        seen[base] = count
        if (count == 1) base else "$base#$count"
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
    folderMenu: (@Composable ((Set<String>?) -> Unit) -> Unit)? = null,
) {
    var draftPins by remember(shelf.title, playlistScope, searching) { mutableStateOf<List<String>?>(null) }
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val librarySort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    val playlists = shelf.title == PLAYLISTS
    val gridView = !playlists || viewType == LibraryViewType.GRID
    var query by rememberSaveable(shelf.title, playlistScope, searching) { mutableStateOf("") }
    val ordered = remember(shelf, pinnedPlaylists, librarySort, customPlaylistIds) {
        shelf.inLibraryOrder(pinnedPlaylists, librarySort, customPlaylistIds).items
    }
    var folder by remember(playlistScope, searching) { mutableStateOf<Set<String>?>(null) }
    var columns by rememberSaveable(shelf.title) { mutableStateOf(0) }
    val filtered = remember(ordered, folder) {
        folder?.let { ids -> ordered.filter { it.browseId in ids } } ?: ordered
    }
    val visible = if (playlists) {
        rememberFilteredPlaylists(filtered, query) { "${it.title} ${it.subtitle}" }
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
                        androidx.compose.foundation.lazy.LazyRow {
                            item { folderMenu?.invoke { folder = it } }
                            item { androidx.compose.material3.TextButton(onClick = { draftPins = pinnedPlaylists }) { Text("Manage pins") } }
                            if (gridView) item {
                                androidx.compose.material3.TextButton(onClick = { columns = if ((if (columns == 0) grid.columns else columns) == 2) 3 else 2 }) {
                                    Text("Columns · " + (if (columns == 0) grid.columns else columns))
                                }
                            }
                        }
                    } else {
                        Text("Pinned ${pins.size}/$pinLimit", Modifier.weight(1f))
                        androidx.compose.material3.TextButton(onClick = { draftPins = null }) { Text("Cancel") }
                        androidx.compose.material3.TextButton(onClick = { onSetPins?.invoke(pins); draftPins = null }) { Text("Save") }
                    }
                }
            }
            if (searching) {
                LibraryFilterField(
                    query = query,
                    onQueryChange = { query = it },
                    modifier = Modifier.fillMaxWidth()
                        .padding(top = contentPadding.calculateTopPadding(), bottom = 8.dp)
                        .padding(horizontal = PAGE_GUTTER),
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (!gridView) 1 else if (columns > 0) columns else grid.columns),
                state = gridState,
                contentPadding = if (searching || manage) PaddingValues(bottom = contentPadding.calculateBottomPadding()) else contentPadding,
                horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
                verticalArrangement = Arrangement.spacedBy(if (gridView) 20.dp else 0.dp),
                modifier = if (gridView) Modifier.padding(horizontal = PAGE_GUTTER) else Modifier,
            ) {
                if (canCreate && onNewPlaylist != null) {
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
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clickable(onClick = onNewPlaylist)
                                    .padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier.size(52.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(SonoraIcons.Plus, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
                if (playlists && visible.isEmpty() && (shelf.items.isNotEmpty() || !canCreate)) {
                    item(key = "no-matches", span = { GridItemSpan(maxLineSpan) }) {
                        MessageState(stringResource(Res.string.no_playlists_in_filter))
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
                            isPinned = id != null && id in (pins ?: pinnedPlaylists),
                            onClick = { if (pins != null) toggle() else onItemClick(item) },
                            onLongPress = { if (pins != null) toggle() else onItemLongPress(item) },
                        )
                        if (pins != null && id != null) androidx.compose.material3.Checkbox(
                            checked = id in pins, onCheckedChange = { toggle() },
                            enabled = id in pins || pins.size < pinLimit,
                            modifier = Modifier.align(Alignment.TopEnd).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp)),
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
                type = BrowseType.PLAYLIST,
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
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .border(
                0.5.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = SonoraIcons.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(Res.string.filter_playlists_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onBackground,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(Res.string.clear_search),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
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
