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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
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
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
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
    reduceMotion: Boolean = false,
    cachedPortrait: (String) -> String? = { null },
    portraitLookup: (suspend (String) -> String?)? = null,
) {
    if (!data.showSpeedDial && data.artists.isEmpty()) return
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val capacity = (if (data.rows == 0) 3 else data.rows.coerceIn(2, 4)) * SpeedDial.COLUMNS
    Column(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        for (artistsPage in listOf(false, true)) {
            if (artistsPage && data.artists.isEmpty() || !artistsPage && !data.showSpeedDial) continue
            key(artistsPage) {
                val pages = remember(data, capacity, artistsPage) {
                    buildList<DialCell> {
                        val items = if (artistsPage) data.artists else data.entries
                        addAll(items.map { DialCell.Item(it) })
                        if (!artistsPage && !data.mood) {
                            val dice = data.luckyPool.isNotEmpty()
                            val end = minOf(size, capacity - if (dice) 2 else 1)
                            add(end, DialCell.History)
                            if (dice) add(end + 1, DialCell.Surprise)
                        }
                    }.chunked(capacity)
                }
                Text(
                    if (artistsPage) artistsTitle else speedDialTitle,
                    color = colors.onSurface,
                    style = if (tokens.isMaterialYou) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                    fontWeight = if (tokens.isBrutalist) FontWeight.ExtraBold else FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().padding(start = 2.dp, top = 12.dp, bottom = 8.dp),
                )
                if (!artistsPage && !data.mood && data.entries.isEmpty()) {
                    Text(emptyLabel, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                }
                val renderCell: @Composable (DialCell, Modifier) -> Unit = { cell, tile ->
                    when (cell) {
                        is DialCell.Item -> key(cell.entry.item.dialId) {
                            val entry = cell.entry
                            DialTrackCard(
                                entry = entry,
                                artist = artistsPage,
                                cachedPortrait = cachedPortrait, portraitLookup = portraitLookup,
                                current = entry.item.videoId != null && entry.item.videoId == currentId,
                                isPlaying = isPlaying,
                                newBadgeLabel = newBadgeLabel,
                                pinLabel = pinLabel, unpinLabel = unpinLabel,
                                removeLabel = removeLabel, moreLabel = moreLabel,
                                onClick = { onItemClick(entry.item) },
                                onMore = { onItemMore(entry.item) },
                                onPin = if (artistsPage || data.mood) null else ({ onTogglePin(entry.item.dialId) }),
                                onRemove = { onRemove(entry.item.dialId) },
                                modifier = tile,
                            )
                        }
                        DialCell.History -> DialActionCard(historyLabel, Icons.Rounded.History, onHistory, tile, data.entries.take(4))
                        DialCell.Surprise -> LuckyTile(surpriseLabel, data.luckyPool, onItemClick,
                            reduceMotion, tile)
                    }
                }
                if (data.rows == 0 && !artistsPage && pages.isNotEmpty()) {
                    val columns = remember(pages) { pages.flatten().chunked(3) }
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val side = (maxWidth / 3.6f).coerceIn(64.dp, 144.dp)
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(columns.size) { index ->
                                Column(Modifier.width(side), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    columns[index].forEach { renderCell(it, Modifier.fillMaxWidth()) }
                                }
                            }
                        }
                    }
                } else if (pages.isNotEmpty()) {
                    // Separate pager state for artist/music pages; a shorter page never keeps an invalid index.
                    key(artistsPage, data.mood) {
                        val pager = rememberPagerState(pageCount = { pages.size })
                        HorizontalPager(
                            state = pager,
                            modifier = Modifier.widthIn(max = 510.dp).fillMaxWidth(),
                            pageSpacing = 6.dp,
                            verticalAlignment = Alignment.Top,
                        ) { page ->
                            Column(verticalArrangement = Arrangement.spacedBy(if (tokens.isBrutalist) 11.dp else 5.dp)) {
                                pages.getOrNull(page).orEmpty().chunked(SpeedDial.COLUMNS).forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (tokens.isBrutalist) 11.dp else 5.dp)) {
                                        row.forEach { cell -> renderCell(cell, Modifier.weight(1f)) }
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
                                    val target = if (index == pager.currentPage) 18.dp else 6.dp
                                    val width = if (reduceMotion) target else androidx.compose.animation.core.animateDpAsState(
                                        targetValue = target, label = "dialPageWidth",
                                    ).value
                                    Box(Modifier.padding(horizontal = 3.dp).size(width, 6.dp)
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
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialTrackCard(
    entry: DialEntry,
    artist: Boolean,
    cachedPortrait: (String) -> String?,
    portraitLookup: (suspend (String) -> String?)?,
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
    val shape = if (tokens.isMaterialYou) tokens.artworkShape else if (tokens.isBrutalist) tokens.cardShape else androidx.compose.foundation.shape.RoundedCornerShape(11.dp)
    val haptics = rememberHaptics()
    var menu by remember(entry.item.dialId) { mutableStateOf(false) }
    val accent = tokens.brandAccent(colors.surfaceContainerHigh)
    val strip = when {
        !tokens.isBrutalist -> Color.Transparent
        current -> tokens.brutalistAccentAt(0, colors.background)
        entry.pinned -> tokens.brutalistAccentAt(1, colors.background)
        else -> colors.surface
    }
    Box(
        modifier = modifier.aspectRatio(if (tokens.isBrutalist) .84f else 1f)
            .then(if (tokens.isBrutalist) Modifier.brutalistHardShadow(tokens.hardShadowOffset * .65f,
                tokens.shadowColor(colors.background), tokens.cardRadius) else Modifier)
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .border(if (current || entry.pinned) 2.dp else tokens.borderWidth,
                if (current || entry.pinned) accent else if (tokens.isMaterialYou) Color.Transparent else if (tokens.isBrutalist) colors.outline else colors.outlineVariant, shape)
            .combinedClickable(onClick = { haptics.play(Haptic.Tap); onClick() },
                onLongClick = { haptics.play(Haptic.Select); menu = true }),
        contentAlignment = Alignment.Center,
    ) {
        val id = entry.item.browseId
        val original = entry.item.thumbnailUrl?.takeIf { it.isNotBlank() }
        var fallback by remember(id, original, artist) {
            mutableStateOf(if (artist && id != null) cachedPortrait(id) else null)
        }
        var failed by remember(id, original) { mutableStateOf(false) }
        LaunchedEffect(id, original, failed) {
            if (artist && id != null && portraitLookup != null && fallback == null && (original == null || failed)) {
                fallback = portraitLookup(id)
            }
        }
        val model = rememberTileArtwork(fallback ?: original)
        Box(Modifier.fillMaxSize().padding(bottom = if (tokens.isBrutalist) 36.dp else 0.dp),
            contentAlignment = Alignment.Center) {
            if (artist) Text(entry.item.title.take(1).uppercase(), color = colors.onSurface, style = MaterialTheme.typography.headlineLarge)
            else Icon(Icons.Rounded.MusicNote, null, tint = colors.onSurfaceVariant)
            if (model != null) AsyncImage(model = model, contentDescription = null, onError = { failed = true },
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (!tokens.isBrutalist) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to Color.Transparent, 0.52f to Color.Transparent, 1f to Color.Black.copy(alpha = .83f))))
            if (current && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
            if (entry.isNewRelease || entry.pinned) {
                Text(if (entry.pinned) "★" else newBadgeLabel,
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                    color = colors.onSecondaryContainer,
                    modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).clip(tokens.fieldShape)
                        .background(colors.secondaryContainer).padding(horizontal = 5.dp, vertical = 2.dp))
            }
        }
        if (tokens.isBrutalist) {
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(strip)) {
                HorizontalDivider(thickness = tokens.borderWidth, color = colors.outline)
                Text(entry.item.title, style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold, color = tokens.brutalistOnAccent(strip),
                    minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
            }
        } else Text(entry.item.title, style = if (tokens.isMaterialYou) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Start,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(if (tokens.isMaterialYou) 10.dp else 6.dp))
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
private fun DialActionCard(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier, covers: List<DialEntry>) {
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    Box(modifier.aspectRatio(if (tokens.isBrutalist) .84f else 1f).then(if (tokens.isBrutalist) Modifier
        .brutalistHardShadow(tokens.hardShadowOffset * .65f, tokens.shadowColor(colors.background), tokens.cardRadius)
        .border(tokens.borderWidth, colors.outline, tokens.cardShape)
        .clip(tokens.cardShape)
        else Modifier.clip(if (tokens.isMaterialYou) tokens.artworkShape else tokens.thumbnailShape)).background(colors.secondaryContainer)
        .clickable { haptics.play(Haptic.Tap); onClick() }, contentAlignment = Alignment.Center) {
        if (covers.size == 4) {
            Column(Modifier.fillMaxSize()) {
                covers.chunked(2).forEach { pair ->
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        pair.forEach { entry ->
                            AsyncImage(model = rememberTileArtwork(entry.item.thumbnailUrl), contentDescription = null,
                                contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)))
        Icon(icon, null, Modifier.size(30.dp), tint = Color.White)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp))
    }
}

@Composable
private fun LuckyTile(label: String, pool: List<ShelfItem>, open: (ShelfItem) -> Unit,
    reduceMotion: Boolean, modifier: Modifier) {
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var rolling by remember { mutableStateOf(false) }
    var face by remember { mutableIntStateOf(3) }
    val latest by rememberUpdatedState(open)
    val latestPool by rememberUpdatedState(pool)
    val diceFill = tokens.brutalistAccentAt(2, colors.background)
    val ink = if (tokens.isBrutalist) tokens.brutalistOnAccent(diceFill) else colors.onSurface
    val dots = when (face) {
        1 -> listOf(4)
        2 -> listOf(0, 8)
        3 -> listOf(0, 4, 8)
        4 -> listOf(0, 2, 6, 8)
        5 -> listOf(0, 2, 4, 6, 8)
        else -> listOf(0, 2, 3, 5, 6, 8)
    }
    Box(modifier.aspectRatio(if (tokens.isBrutalist) .84f else 1f).then(if (tokens.isBrutalist) Modifier
        .brutalistHardShadow(tokens.hardShadowOffset * .65f, tokens.shadowColor(colors.background), tokens.cardRadius)
        .border(tokens.borderWidth, colors.outline, tokens.cardShape)
        .clip(tokens.cardShape)
        else Modifier.clip(if (tokens.isMaterialYou) tokens.artworkShape else tokens.thumbnailShape))
        .then(if (tokens.isBrutalist) Modifier.background(diceFill)
            else Modifier.background(Brush.linearGradient(listOf(colors.surfaceContainerHigh, colors.tertiaryContainer))))
        .semantics { contentDescription = label }
        .clickable(enabled = !rolling && pool.isNotEmpty()) {
            rolling = true
            haptics.play(Haptic.Select)
            scope.launch {
                try {
                    if (!reduceMotion) repeat(7) { face = face % 6 + 1; delay(55L + it * 6L) }
                    face = (1..6).random()
                    latestPool.randomOrNull()?.let(latest)
                } finally { rolling = false }
            }
        }, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth(.61f).aspectRatio(1f)) {
            val unit = size.minDimension / 3f
            repeat(9) { i ->
                val center = androidx.compose.ui.geometry.Offset((i % 3 + .5f) * unit, (i / 3 + .5f) * unit)
                drawCircle(ink.copy(alpha = if (i in dots) .98f else .08f), unit * .34f, center)
            }
        }
    }
}

/** Keep the same decoded size and memory key across grid layouts and navigation. */
@Composable
fun rememberTileArtwork(url: String?): ImageRequest? {
    val context = LocalPlatformContext.current
    return remember(context, url) {
        val source = url?.takeIf { it.isNotBlank() }.artworkAt(CARD_ART_PX) ?: return@remember null
        val key = "sonora:tile:320:$source"
        ImageRequest.Builder(context).data(source).size(320, 320)
            .memoryCacheKey(key).placeholderMemoryCacheKey(key)
            .crossfade(false).build()
    }
}
