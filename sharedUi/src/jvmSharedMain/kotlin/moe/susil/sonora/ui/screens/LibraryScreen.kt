package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.theme.LocalNocturne
import moe.susil.sonora.ui.theme.Nocturne

import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import coil3.compose.AsyncImage
import moe.susil.sonora.data.model.artworkAt
import moe.susil.sonora.ui.components.contextClick
import moe.susil.sonora.ui.components.longPressMenuClickable
import moe.susil.sonora.ui.components.thumbnailBorder
import org.jetbrains.compose.resources.pluralStringResource

import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.theme.MidnightTokens
import moe.susil.sonora.ui.theme.brutalistHardShadow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import moe.susil.sonora.ui.theme.brutalistKeycap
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.fillMaxHeight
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
    onCollaborate: (() -> Unit)? = null,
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
                    BrowsePageHeading(stringResource(Res.string.library))
                }
            }
            if (links.isNotEmpty()) {
                item(key = "links", contentType = "library-shortcuts") {
                    LibraryLinkList(links = links, onClick = onShelfItemClick)
                }
            }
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
                        onCollaborate = onCollaborate,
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
                                onCollaborate = onCollaborate,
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
                                    onCollaborate = onCollaborate,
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
    val useBento = links.size >= 4
    val bentoLinks = if (useBento) links.take(4) else emptyList()
    val listLinks = if (useBento) links.drop(4) else links

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER)
            .padding(top = 4.dp, bottom = MidnightTokens.shelfSpacing),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (bentoLinks.isNotEmpty()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
                val columns = when {
                    maxWidth >= 640.dp * scale -> 4
                    maxWidth >= 260.dp * scale -> 2
                    else -> 1
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    bentoLinks.chunked(columns).forEachIndexed { rowIndex, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            row.forEachIndexed { colIndex, link ->
                                LibraryBentoTile(
                                    link = link,
                                    dark = dark,
                                    onClick = { haptics.play(Haptic.Tap); onClick(link.item) },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    colorIndex = rowIndex * columns + colIndex,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (listLinks.isNotEmpty()) {
            val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
            val shape = tokens.cardShape
            val borderColor = if (tokens.isBrutalist) colors.outline else colors.outlineVariant.copy(alpha = .75f)
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (tokens.isBrutalist) Modifier else Modifier
                        .clip(shape)
                        .background(colors.surfaceContainerLow)
                        .border(tokens.borderWidth, borderColor, shape)),
                verticalArrangement = if (tokens.isBrutalist) Arrangement.spacedBy(7.dp) else Arrangement.Top,
            ) {
                listLinks.forEachIndexed { index, link ->
                    val iconTint = libraryLinkAccent(link.item.browseId, colors.primary, dark)
                    val iconBg = if (link.logo != null) {
                        colors.surfaceContainerHigh
                    } else {
                        iconTint.copy(alpha = if (dark) 0.16f else 0.12f)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
                            .then(if (tokens.isBrutalist) Modifier.clip(shape)
                                .background(colors.surface)
                                .border(1.dp, borderColor, shape) else Modifier)
                            .clickable { haptics.play(Haptic.Tap); onClick(link.item) }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Box(Modifier.size(38.dp).background(iconBg, tokens.thumbnailShape), contentAlignment = Alignment.Center) {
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
                            Text(link.item.title, style = if (tokens.isBrutalist) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.titleMedium,
                                color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (link.item.subtitle.isNotBlank()) {
                                Text(link.item.subtitle, style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Icon(SonoraIcons.ChevronRight, contentDescription = null,
                            tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                    if (index < listLinks.lastIndex && !tokens.isBrutalist) HorizontalDivider(
                        modifier = Modifier.padding(start = 65.dp, end = 14.dp),
                        thickness = if (tokens.isBrutalist) 1.dp else 0.5.dp,
                        color = if (tokens.isBrutalist) colors.outline.copy(alpha = 0.35f) else colors.outlineVariant.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryBentoTile(
    link: LibraryLink,
    dark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colorIndex: Int = 0,
) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val shape = tokens.cardShape
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shadowColor = if (tokens.isBrutalist) tokens.brutalistShadowAt(colorIndex, colors.background) else tokens.shadowColor(colors.background)
    val accent = if (LocalNocturne.current) Nocturne.champagne else if (tokens.isBrutalist) tokens.brutalistAccentAt(colorIndex, colors.background) else libraryLinkAccent(link.item.browseId, colors.primary, dark)
    val material = tokens.isMaterialYou
    val ink = if (!material) colors.onSurface else when (colorIndex % 4) {
        0 -> colors.onPrimaryContainer
        1 -> colors.onSecondaryContainer
        2 -> colors.onTertiaryContainer
        else -> colors.onSurface
    }
    val cardFill = if (material) when (colorIndex % 4) {
        0 -> colors.primaryContainer
        1 -> colors.secondaryContainer
        2 -> colors.tertiaryContainer
        else -> colors.surfaceContainerHigh
    } else if (tokens.isBrutalist) tokens.brutalistCardFillAt(colorIndex, colors.background) else colors.surfaceContainerLow
    val borderColor = if (LocalNocturne.current) Nocturne.rim else if (material) Color.Transparent else if (tokens.isBrutalist) colors.outline else colors.outlineVariant.copy(alpha = 0.65f)
    val iconBg = when {
        material -> Color.Transparent
        tokens.isBrutalist -> if (dark) accent else cardFill
        link.logo != null -> colors.surfaceContainerHigh
        else -> accent.copy(alpha = if (dark) 0.18f else 0.12f)
    }
    val iconTint = if (tokens.isBrutalist) {
        tokens.brutalistOnAccent(iconBg)
    } else if (material) ink else accent
    Column(
        modifier = modifier
            .heightIn(min = 104.dp)
            .let { mod ->
                if (tokens.isBrutalist) {
                    mod.brutalistKeycap(tokens.hardShadowOffset, shadowColor, tokens.cardRadius, pressed)
                } else mod.pressScale(interaction, targetScale = .975f)
            }
            .clip(shape)
            .background(cardFill)
            .then(
                if (tokens.isBrutalist || material) {
                    Modifier
                } else {
                    Modifier.drawWithCache {
                        val wash = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = if (dark) .18f else .11f), Color.Transparent),
                            center = Offset(size.width * .94f, size.height * .84f),
                            radius = maxOf(size.width, size.height).coerceAtLeast(1f) * .85f,
                        )
                        onDrawBehind { drawRect(wash) }
                    }
                },
            )
            .border(tokens.borderWidth, borderColor, shape)
            .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(iconBg, tokens.thumbnailShape)
                    .then(if (tokens.isBrutalist) Modifier.border(1.5.dp, colors.outline, tokens.thumbnailShape) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (link.logo != null) {
                    Icon(
                        painter = painterResource(link.logo),
                        contentDescription = null,
                        tint = if (tokens.isBrutalist || material) iconTint else colors.onSurface,
                        modifier = Modifier.size(19.dp),
                    )
                } else {
                    Icon(
                        imageVector = link.icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            if (!tokens.isBrutalist) Icon(
                SonoraIcons.ChevronRight,
                contentDescription = null,
                tint = if (material) ink else colors.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = link.item.title,
                    style = if (tokens.isBrutalist) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.titleMedium,
                    color = ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (link.item.subtitle.isNotBlank()) {
                    Text(
                        text = link.item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (material) ink else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (tokens.isBrutalist) {
                Spacer(Modifier.width(6.dp))
                Icon(SonoraIcons.ChevronRight, contentDescription = null,
                    tint = colors.onSurface, modifier = Modifier.size(18.dp))
            }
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
    onCollaborate: (() -> Unit)? = null,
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
        if (onCollaborate != null) {
            add("collaborate" to {
                NewShelfCard(icon = SonoraIcons.Share, label = "Collaborate",
                    subtitle = "Make a playlist together", onClick = onCollaborate)
            })
        }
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
    val paired = LocalNocturne.current && extraCount == 0
    val limit = if (paired) 4 else LIBRARY_ROW_MAX_ITEMS
    val visibleItems = remember(shelf.items, extraCount, limit) {
        shelf.items.take((limit - extraCount).coerceAtLeast(0))
    }
    val cardKeys = remember(visibleItems) { shelfCardKeys(visibleItems) }
    Column(Modifier.padding(bottom = MidnightTokens.shelfSpacing)) {
        SectionHeader(
            title = shelf.title,
            subtitle = shelf.subtitle,
            onShowAll = onShowAll.takeIf { alwaysShowAll || shelf.items.size + extraCount > limit },
        )
        if (paired && visibleItems.size >= 2) {
            Column(Modifier.padding(horizontal = PAGE_GUTTER), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                visibleItems.chunked(2).forEachIndexed { row, pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING)) {
                        pair.forEachIndexed { col, item ->
                            androidx.compose.runtime.key(cardKeys[row * 2 + col]) {
                                ShelfCard(
                                    item = item,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onItemClick(item) },
                                    onLongPress = { onItemLongPress(item) },
                                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            flingBehavior = ScrollableDefaults.flingBehavior(),
        ) {
            leadingCards.forEach { (key, card) -> item(key = "leading:$key") { card() } }
            items(visibleItems.size, key = { cardKeys[it] }, contentType = { "library-card" }) { index ->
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

// Collection page layout adapted from GPL-3.0 BitChord's
// SpotifyStyleLibraryPage, with Sonora's pin editing and custom sort retained.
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
    viewType: LibraryViewType = LibraryViewType.LIST,
    customPlaylistIds: List<String>? = null,
    playlistScope: String? = null,
    onSetPins: ((List<String>) -> Unit)? = null,
    pinLimit: Int = 5,
    onSortChange: ((LibrarySort) -> Unit)? = null,
    onToggleView: (() -> Unit)? = null,
    customOrderLabel: String = "",
    editOrderLabel: String = "",
    onUseCustomOrder: (() -> Unit)? = null,
    onEditCustomOrder: (() -> Unit)? = null,
) {
    var draftPins by rememberSaveable(shelf.title, playlistScope) { mutableStateOf<List<String>?>(null) }
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val librarySort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    val playlists = shelf.title.trim().equals(PLAYLISTS, ignoreCase = true)
    val albums = shelf.title.trim().equals("Albums", ignoreCase = true)
    val collections = playlists || albums
    val gridView = !collections || viewType == LibraryViewType.GRID
    var query by rememberSaveable(shelf.title, playlistScope) { mutableStateOf("") }
    val ordered = remember(shelf, pinnedPlaylists, librarySort, customPlaylistIds) {
        shelf.inLibraryOrder(pinnedPlaylists, librarySort, customPlaylistIds).items
    }
    val visible = if (collections) {
        rememberFilteredPlaylists(ordered, query) { "${it.title} ${it.subtitle}" }
    } else ordered
    val cardKeys = remember(visible) { shelfCardKeys(visible) }
    val canCreate = onNewPlaylist != null && query.isBlank()
    val manageAvailable = playlists && onSetPins != null && ordered.isNotEmpty()
    val pins = draftPins

    BoxWithConstraints(modifier.fillMaxSize()) {
        val grid = libraryGrid(maxWidth - PAGE_GUTTER * 2)
        LazyVerticalGrid(
            columns = GridCells.Fixed(when {
                !gridView -> 1
                LocalNocturne.current && maxWidth in 320.dp..599.dp -> 2
                else -> grid.columns
            }),
            state = gridState,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(if (gridView) LIBRARY_GRID_SPACING else 0.dp),
            verticalArrangement = Arrangement.spacedBy(if (!collections && gridView) 20.dp else 0.dp),
            modifier = if (gridView) Modifier.padding(horizontal = PAGE_GUTTER) else Modifier,
        ) {
            if (collections && pins == null) {
                item(key = "library-search", span = { GridItemSpan(maxLineSpan) }) {
                    LibrarySearchField(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(Res.string.library_page_search_in, localizeShelfTitle(shelf.title)),
                        modifier = Modifier.padding(
                            horizontal = if (gridView) 0.dp else PAGE_GUTTER,
                            vertical = 8.dp,
                        ),
                    )
                }
                item(key = "library-controls", span = { GridItemSpan(maxLineSpan) }) {
                    LibrarySortViewRow(
                        sort = librarySort,
                        onSortChange = onSortChange,
                        count = visible.size,
                        gridView = gridView,
                        onToggleView = onToggleView,
                        custom = playlists && customPlaylistIds != null,
                        customOrderLabel = customOrderLabel,
                        editOrderLabel = editOrderLabel,
                        onUseCustomOrder = onUseCustomOrder,
                        onEditCustomOrder = onEditCustomOrder,
                        onManagePins = if (manageAvailable) {
                            { query = ""; draftPins = ArrayList(pinnedPlaylists) }
                        } else null,
                        modifier = Modifier.padding(horizontal = if (gridView) 0.dp else PAGE_GUTTER),
                    )
                }
            }
            if (pins != null) {
                item(key = "library-pins", span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = if (gridView) 0.dp else PAGE_GUTTER),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(Res.string.library_pin_count, pins.size, pinLimit),
                            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        androidx.compose.material3.TextButton(onClick = { draftPins = null }) {
                            Text(stringResource(Res.string.cancel))
                        }
                        androidx.compose.material3.TextButton(onClick = { onSetPins?.invoke(pins); draftPins = null }) {
                            Text(stringResource(Res.string.library_save_pins))
                        }
                    }
                }
            }
            if (playlists && ordered.isEmpty() && canCreate && pins == null) {
                item(key = "first-playlist-hint", span = { GridItemSpan(maxLineSpan) }) {
                    Text(voiceText(VoiceLine.LIBRARY_FIRST_PLAYLIST_HINT, stringResource(Res.string.library_first_playlist_hint)),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = if (gridView) 0.dp else PAGE_GUTTER, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (canCreate && pins == null) {
                item(key = "leading") {
                    if (gridView) {
                        Box(Modifier.padding(top = COLLECTION_GRID_ROW_GAP)) {
                            NewShelfCard(
                                icon = SonoraIcons.Plus,
                                label = stringResource(Res.string.new_playlist),
                                subtitle = stringResource(Res.string.saved_to_youtube_music),
                                onClick = onNewPlaylist,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        LibraryNewPlaylistRow(onClick = onNewPlaylist)
                    }
                }
            }
            if (visible.isEmpty() && query.isNotBlank()) {
                item(key = "no-matches", span = { GridItemSpan(maxLineSpan) }) { LibraryNoMatches(query) }
            } else if (visible.isEmpty() && playlists && !canCreate) {
                item(key = "empty-playlists", span = { GridItemSpan(maxLineSpan) }) {
                    MessageState(voiceText(VoiceLine.NO_PLAYLISTS_IN_FILTER, stringResource(Res.string.no_playlists_in_filter)))
                }
            }
            items(visible.size, key = { cardKeys[it] }, contentType = { if (gridView) "library-grid-card" else "library-list-row" }) { index ->
                val item = visible[index]
                val id = item.browseId
                fun toggle() {
                    val draft = draftPins ?: return
                    if (id == null) return
                    draftPins = when {
                        id in draft -> draft - id
                        draft.size < pinLimit -> draft + id
                        else -> draft
                    }
                }
                val isPinned = playlists && id != null && id in (pins ?: pinnedPlaylists)
                val click = { if (pins != null) toggle() else onItemClick(item) }
                val longPress = { if (pins != null) toggle() else onItemLongPress(item) }
                Box(Modifier.padding(top = if (collections && gridView) COLLECTION_GRID_ROW_GAP else 0.dp)) {
                    if (gridView) {
                        ShelfCard(item = item, onClick = click, onLongPress = longPress,
                            modifier = Modifier.fillMaxWidth(), isPinned = isPinned)
                    } else {
                        LibraryCollectionRow(
                            item = item,
                            kindLabel = stringResource(if (albums) Res.string.library_page_kind_album else Res.string.library_page_kind_playlist),
                            isPinned = isPinned,
                            onClick = click,
                            onLongPress = longPress,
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

/** A pill-shaped search field, as at the top of Spotify's library. */
@Composable
private fun LibrarySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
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
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(Res.string.clear),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun LibrarySortViewRow(
    sort: LibrarySort,
    onSortChange: ((LibrarySort) -> Unit)?,
    count: Int,
    gridView: Boolean,
    onToggleView: (() -> Unit)?,
    custom: Boolean,
    customOrderLabel: String,
    editOrderLabel: String,
    onUseCustomOrder: (() -> Unit)?,
    onEditCustomOrder: (() -> Unit)?,
    onManagePins: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val controlsHaptics = rememberHaptics()
    var menuOpen by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Box {
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clip(RoundedCornerShape(6.dp))
                    .heightIn(min = 48.dp)
                    .clickable(enabled = onSortChange != null || onManagePins != null, role = Role.Button) {
                        controlsHaptics.play(Haptic.Tap)
                        menuOpen = true
                    }
                    .padding(vertical = 6.dp, horizontal = 2.dp)) {
                Icon(Icons.Rounded.SwapVert, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (custom && customOrderLabel.isNotBlank()) customOrderLabel else sort.libraryPageLabel(),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp))
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                LibrarySort.entries.forEach { option ->
                    DropdownMenuItem(text = {
                        Text(option.libraryPageLabel(), color = if (!custom && option == sort)
                            MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }, onClick = { onSortChange?.invoke(option); menuOpen = false })
                }
                if (onUseCustomOrder != null) DropdownMenuItem(
                    text = { Text(customOrderLabel, color = if (custom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
                    onClick = { menuOpen = false; onUseCustomOrder() },
                )
                if (onEditCustomOrder != null) DropdownMenuItem(text = { Text(editOrderLabel) },
                    onClick = { menuOpen = false; onEditCustomOrder() })
                if (onManagePins != null) DropdownMenuItem(text = { Text(stringResource(Res.string.library_manage_pins)) },
                    onClick = { menuOpen = false; onManagePins() })
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(pluralStringResource(Res.plurals.library_page_item_count, count, count),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (onToggleView != null) Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.clip(RoundedCornerShape(6.dp))
                .size(48.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(role = Role.Button) {
                    controlsHaptics.play(Haptic.Select)
                    onToggleView()
                }
                .padding(vertical = 6.dp, horizontal = 2.dp),
        ) {
            Icon(if (gridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                stringResource(if (gridView) Res.string.library_page_view_list else Res.string.library_page_view_grid),
                tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun LibrarySort.libraryPageLabel(): String = when (this) {
    LibrarySort.DEFAULT -> stringResource(Res.string.library_page_sort_recents)
    LibrarySort.TITLE_ASC -> stringResource(Res.string.library_page_sort_alphabetical)
    LibrarySort.TITLE_DESC -> stringResource(Res.string.library_page_sort_alphabetical_desc)
}
private val ROW_ART = 64.dp

/** The gap above each row of grid cards, which the grid itself no longer adds. */
private val COLLECTION_GRID_ROW_GAP = 20.dp

/** One Spotify-style library row: square art, bold title, "Playlist • owner" beneath. */
@Composable
private fun LibraryCollectionRow(
    item: ShelfItem,
    kindLabel: String,
    isPinned: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .longPressMenuClickable(
                onClick = onClick,
                onLongClick = onLongPress,
                liftPadding = PaddingValues(horizontal = PAGE_GUTTER),
            )
            .contextClick(onLongPress)
            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(ROW_ART)
                .clip(RoundedCornerShape(4.dp))
                .thumbnailBorder(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = item.thumbnailUrl.artworkAt(ROW_ART_PX_LIB),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isPinned) {
                    Icon(
                        Icons.Rounded.PushPin,
                        contentDescription = stringResource(Res.string.pinned),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                val sub = localizeCardSubtitle(item.subtitle)
                val alreadyTyped = sub.startsWith(kindLabel, ignoreCase = true)
                Text(
                    text = when {
                        sub.isBlank() -> kindLabel
                        alreadyTyped -> sub
                        else -> "$kindLabel • $sub"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val ROW_ART_PX_LIB = 226

@Composable
private fun LibraryNewPlaylistRow(onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(ROW_ART)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.new_playlist),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(Res.string.saved_to_youtube_music),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LibraryNoMatches(query: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
    ) {
        RecordSearchMark()
        Spacer(Modifier.height(14.dp))
        Text(
            text = voiceText(VoiceLine.LIBRARY_PAGE_SEARCH_NO_MATCHES, stringResource(Res.string.library_page_search_no_matches, query.trim()), query.trim()),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = voiceText(VoiceLine.LIBRARY_PAGE_SEARCH_NO_MATCHES_HINT, stringResource(Res.string.library_page_search_no_matches_hint)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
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
