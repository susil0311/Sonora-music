package moe.susil.sonora.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import moe.susil.sonora.data.home.DialEntry
import moe.susil.sonora.data.home.SpeedDial
import moe.susil.sonora.data.home.dialId
import moe.susil.sonora.data.model.CARD_ART_PX
import moe.susil.sonora.data.model.ShelfItem
import moe.susil.sonora.data.model.artworkAt
import moe.susil.sonora.ui.components.SearchPlayingBars
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.theme.brutalistHardShadow

/** Data is dealt outside the lazy Home item, so scrolling cannot reshuffle it. */
data class HomeDialPresentation(
    val entries: List<DialEntry>,
    val artists: List<DialEntry>,
    val luckyPool: List<ShelfItem>,
    val showSpeedDial: Boolean,
    val rows: Int,
    val mood: Boolean,
)

private sealed interface DialCell {
    data class Item(val entry: DialEntry) : DialCell
    data object History : DialCell
    data object Surprise : DialCell
}

/** Three-column pages with Sonora's original card treatment, pinning and song actions. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeDialSection(
    data: HomeDialPresentation,
    speedDialTitle: String,
    artistsTitle: String,
    newBadgeLabel: String,
    historyLabel: String,
    surpriseLabel: String,
    emptyLabel: String,
    pageLabel: @Composable (Int, Int) -> String,
    onItemClick: (ShelfItem) -> Unit,
    onHistory: () -> Unit,
    onItemMore: (ShelfItem) -> Unit,
    pinLabel: String,
    unpinLabel: String,
    removeLabel: String,
    moreLabel: String,
    onTogglePin: (String) -> Unit,
    onRemove: (String) -> Unit,
    currentId: String? = null,
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (!data.showSpeedDial && data.artists.isEmpty()) return
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    var artistSelected by remember(data.mood) { mutableStateOf(false) }
    val artistsPage = data.artists.isNotEmpty() && (artistSelected || !data.showSpeedDial)
    val cells = remember(data, artistsPage) {
        buildList<DialCell> {
            if (artistsPage) {
                addAll(data.artists.map { DialCell.Item(it) })
            } else if (data.showSpeedDial) {
                if (!data.mood) {
                    add(DialCell.History)
                    if (data.luckyPool.isNotEmpty()) add(DialCell.Surprise)
                }
                addAll(data.entries.map { DialCell.Item(it) })
            }
        }
    }
    val pages = remember(cells, data.rows) { cells.chunked(data.rows.coerceIn(2, 4) * SpeedDial.COLUMNS) }
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (data.showSpeedDial && data.artists.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !artistsPage, onClick = { artistSelected = false; haptics.play(Haptic.Select) },
                    label = { Text(speedDialTitle, maxLines = 1) }, shape = tokens.fieldShape)
                FilterChip(selected = artistsPage, onClick = { artistSelected = true; haptics.play(Haptic.Select) },
                    label = { Text(artistsTitle, maxLines = 1) }, shape = tokens.fieldShape)
            }
        } else {
            Text(
                if (artistsPage) artistsTitle else speedDialTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = if (tokens.isBrutalist) FontWeight.ExtraBold else FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            )
        }
        if (!artistsPage && !data.mood && data.entries.isEmpty()) {
            Text(emptyLabel, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        }
        if (pages.isNotEmpty()) {
            // Separate pager state for artist/music pages; a shorter page never keeps an invalid index.
            key(artistsPage, data.mood) {
                val pager = rememberPagerState(pageCount = { pages.size })
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.widthIn(max = 510.dp).fillMaxWidth(),
                    pageSpacing = 12.dp,
                    verticalAlignment = Alignment.Top,
                ) { page ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        pages.getOrNull(page).orEmpty().chunked(SpeedDial.COLUMNS).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { cell ->
                                    when (cell) {
                                        is DialCell.Item -> key(cell.entry.item.dialId) {
                                            val entry = cell.entry
                                            DialTrackCard(
                                                entry = entry,
                                                artist = artistsPage,
                                                current = entry.item.videoId != null && entry.item.videoId == currentId,
                                                isPlaying = isPlaying,
                                                newBadgeLabel = newBadgeLabel,
                                                pinLabel = pinLabel, unpinLabel = unpinLabel,
                                                removeLabel = removeLabel, moreLabel = moreLabel,
                                                onClick = { onItemClick(entry.item) },
                                                onMore = { onItemMore(entry.item) },
                                                onPin = if (artistsPage || data.mood) null else ({ onTogglePin(entry.item.dialId) }),
                                                onRemove = { onRemove(entry.item.dialId) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        DialCell.History -> DialActionCard(historyLabel, Icons.Rounded.History, onHistory, Modifier.weight(1f))
                                        DialCell.Surprise -> DialActionCard(surpriseLabel, Icons.Rounded.Shuffle,
                                            { data.luckyPool.randomOrNull()?.let(onItemClick) }, Modifier.weight(1f))
                                    }
                                }
                                repeat(SpeedDial.COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                if (pages.size > 1) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(pages.size) { index ->
                            Box(Modifier.padding(horizontal = 3.dp).size(if (index == pager.currentPage) 8.dp else 5.dp)
                                .background(if (index == pager.currentPage) colors.primary else colors.outlineVariant, CircleShape))
                        }
                        Text(pageLabel(pager.currentPage.coerceIn(0, pages.lastIndex) + 1, pages.size),
                            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialTrackCard(
    entry: DialEntry,
    artist: Boolean,
    current: Boolean,
    isPlaying: Boolean,
    newBadgeLabel: String,
    pinLabel: String,
    unpinLabel: String,
    removeLabel: String,
    moreLabel: String,
    onClick: () -> Unit,
    onMore: () -> Unit,
    onPin: (() -> Unit)?,
    onRemove: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalDesignTokens.current
    val shape = tokens.cardShape
    val haptics = rememberHaptics()
    var menu by remember(entry.item.dialId) { mutableStateOf(false) }
    val accent = tokens.brandAccent(colors.surfaceContainerHigh)
    Column(
        modifier = modifier
            .then(if (tokens.isBrutalist) Modifier.brutalistHardShadow(tokens.hardShadowOffset,
                tokens.shadowColor(colors.background), tokens.cardRadius) else Modifier)
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .border(if (current || entry.pinned) 2.dp else tokens.borderWidth,
                if (current || entry.pinned) accent else if (tokens.isBrutalist) colors.outline else colors.outlineVariant, shape)
            .combinedClickable(onClick = { haptics.play(Haptic.Tap); onClick() },
                onLongClick = { haptics.play(Haptic.Select); menu = true })
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val artShape = if (artist && !tokens.isBrutalist) CircleShape else tokens.thumbnailShape
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(artShape).background(colors.surfaceVariant),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, null, tint = colors.onSurfaceVariant)
            AsyncImage(model = entry.item.thumbnailUrl.artworkAt(CARD_ART_PX), contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (current && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
            if (entry.isNewRelease || entry.pinned) {
                Text(if (entry.pinned) "★" else newBadgeLabel,
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                    color = colors.onSecondaryContainer,
                    modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).clip(tokens.fieldShape)
                        .background(colors.secondaryContainer).padding(horizontal = 5.dp, vertical = 2.dp))
            }
        }
        Text(entry.item.title, style = MaterialTheme.typography.labelMedium, color = colors.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp))
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            onPin?.let { pin ->
                DropdownMenuItem(text = { Text(if (entry.pinned) unpinLabel else pinLabel) },
                    onClick = { menu = false; pin() })
            }
            DropdownMenuItem(text = { Text(removeLabel) }, onClick = { menu = false; onRemove() })
            DropdownMenuItem(text = { Text(moreLabel) }, onClick = { menu = false; onMore() })
        }
    }
}

@Composable
private fun DialActionCard(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier) {
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    Column(
        modifier = modifier.clip(tokens.cardShape).background(colors.secondaryContainer)
            .border(tokens.borderWidth, if (tokens.isBrutalist) colors.outline else colors.outlineVariant, tokens.cardShape)
            .clickable { haptics.play(Haptic.Tap); onClick() }.padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(tokens.thumbnailShape).background(colors.primaryContainer),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = colors.onPrimaryContainer, modifier = Modifier.size(36.dp))
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSecondaryContainer,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp))
    }
}
