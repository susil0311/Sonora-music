package moe.susil.sonora.ui.home

import moe.susil.sonora.ui.components.pressScale
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.ui.graphics.Brush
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
import moe.susil.sonora.data.home.dialId
import moe.susil.sonora.data.model.CARD_ART_PX
import moe.susil.sonora.data.model.ShelfItem
import moe.susil.sonora.data.model.artworkAt
import moe.susil.sonora.ui.components.SearchPlayingBars
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.theme.LocalDesignTokens

/** Data is dealt outside the lazy Home item, so scrolling cannot reshuffle it. */
data class HomeDialPresentation(
    val entries: List<DialEntry>,
    val artists: List<DialEntry>,
    val luckyPool: List<ShelfItem>,
    val showSpeedDial: Boolean,
    val mood: Boolean,
)

private sealed interface DialCell {
    data class Item(val entry: DialEntry) : DialCell
    data object History : DialCell
    data object Surprise : DialCell
}

/** Two rows of quick picks and a separate single row of artist portraits. */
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
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        for (artistsPage in listOf(false, true)) {
            if (artistsPage && data.artists.isEmpty() || !artistsPage && !data.showSpeedDial) continue
            key(artistsPage) {
                val columns = remember(data.entries, data.artists, data.mood, data.luckyPool.isNotEmpty(), artistsPage) {
                    buildList<DialCell> {
                        val items = if (artistsPage) data.artists else data.entries
                        addAll(items.map { DialCell.Item(it) })
                        if (!artistsPage && !data.mood) {
                            val dice = data.luckyPool.isNotEmpty()
                            add(DialCell.History)
                            if (dice) add(DialCell.Surprise)
                        }
                    }.chunked(if (artistsPage) 1 else 2)
                }
                Text(
                    if (artistsPage) artistsTitle else speedDialTitle,
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, bottom = 10.dp),
                )
                if (!artistsPage && !data.mood && data.entries.isEmpty()) {
                    Text(emptyLabel, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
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
                        DialCell.History -> DialActionCard(historyLabel, Icons.Rounded.History, onHistory, tile, remember(data.entries) { data.entries.take(4) })
                        DialCell.Surprise -> LuckyTile(surpriseLabel, data.luckyPool, onItemClick,
                            reduceMotion, tile)
                    }
                }
                if (columns.isNotEmpty()) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                        val visible = when {
                            maxWidth < 300.dp || (fontScale > 1.35f && maxWidth < 440.dp) -> 1
                            maxWidth >= 600.dp && fontScale <= 1.35f -> 3
                            else -> 2
                        }
                        val side = if (artistsPage) {
                            ((maxWidth - 16.dp) / 3.5f - 10.dp).coerceIn(76.dp, 112.dp)
                        } else {
                            ((maxWidth - 32.dp - 10.dp * (visible - 1)) / visible).coerceIn(120.dp, 280.dp)
                        }
                        androidx.compose.foundation.lazy.LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(columns.size) { index ->
                                Column(Modifier.width(side), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    columns[index].forEach { cell -> renderCell(cell, Modifier.fillMaxWidth()) }
                                }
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
    val shape = if (tokens.isBrutalist) tokens.artworkShape else androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
    val coverShape = if (artist && !tokens.isBrutalist) androidx.compose.foundation.shape.CircleShape else shape
    val haptics = rememberHaptics()
    val press = remember(entry.item.dialId) { MutableInteractionSource() }
    var menu by remember(entry.item.dialId) { mutableStateOf(false) }
    val accent = tokens.brandAccent(colors.surfaceContainerHigh)
    Box(
        modifier = modifier.pressScale(press, targetScale = .96f)
            .clip(shape)
            .background(when {
                artist -> Color.Transparent
                current -> colors.primaryContainer
                else -> colors.surfaceContainerHigh
            })
            .then(when {
                current -> Modifier.border(2.dp, accent, shape)
                tokens.isBrutalist -> Modifier.border(tokens.borderWidth, colors.outline, shape)
                else -> Modifier
            })
            .combinedClickable(
                interactionSource = press,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = { haptics.play(Haptic.Tap); onClick() },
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
        val model = rememberSizedTileArtwork(fallback ?: original, if (artist) 320 else dialDecodeSize(60))
        val cover: @Composable (Modifier) -> Unit = { bounds ->
            Box(bounds.clip(coverShape).background(colors.surfaceContainerHighest),
                contentAlignment = Alignment.Center) {
                if (artist) Text(entry.item.title.take(1).uppercase(), color = colors.onSurface, style = MaterialTheme.typography.headlineLarge)
                else Icon(Icons.Rounded.MusicNote, null, tint = colors.onSurfaceVariant)
                if (model != null) AsyncImage(model = model, contentDescription = null, onError = { failed = true },
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (current && isPlaying) {
                    Box(Modifier.align(Alignment.Center).size(34.dp)
                        .background(colors.surface.copy(alpha = .94f), androidx.compose.foundation.shape.CircleShape),
                        contentAlignment = Alignment.Center) {
                        SearchPlayingBars(Modifier)
                    }
                }
            }
        }
        if (artist) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                cover(Modifier.fillMaxWidth().aspectRatio(1f))
                Text(entry.item.title, style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurface, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp))
            }
        } else {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                cover(Modifier.size(60.dp))
                Column(Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 5.dp)) {
                    val ink = if (current) colors.onPrimaryContainer else colors.onSurface
                    Text(entry.item.title, style = MaterialTheme.typography.labelLarge,
                        color = ink, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (entry.item.subtitle.isNotBlank()) {
                        Text(entry.item.subtitle, style = MaterialTheme.typography.bodySmall,
                            color = ink.copy(alpha = .76f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (entry.isNewRelease || entry.pinned) {
            Text(if (entry.pinned) "★" else newBadgeLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                color = colors.onSecondaryContainer,
                modifier = Modifier.align(Alignment.TopStart).padding(2.dp).widthIn(max = 56.dp)
                    .clip(tokens.fieldShape).background(colors.secondaryContainer)
                    .padding(horizontal = 4.dp, vertical = 1.dp))
        }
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
    val press = remember { MutableInteractionSource() }
    Row(modifier.heightIn(min = 60.dp).pressScale(press, targetScale = .96f).clip(tokens.artworkShape).background(colors.secondaryContainer)
        .clickable(interactionSource = press, indication = androidx.compose.foundation.LocalIndication.current) { haptics.play(Haptic.Tap); onClick() }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(60.dp).clip(tokens.artworkShape), contentAlignment = Alignment.Center) {
            if (covers.size == 4) {
                Column(Modifier.fillMaxSize()) {
                    remember(covers) { covers.chunked(2) }.forEach { pair ->
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            pair.forEach { entry ->
                                AsyncImage(model = rememberSizedTileArtwork(entry.item.thumbnailUrl, dialDecodeSize(30)), contentDescription = null,
                                    contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .28f), Color.Black.copy(alpha = .76f)))))
            Icon(icon, null, Modifier.size(30.dp), tint = Color.White)
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = colors.onSecondaryContainer,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(8.dp))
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
    val press = remember { MutableInteractionSource() }
    Row(modifier.heightIn(min = 60.dp).pressScale(press, targetScale = .96f).clip(tokens.artworkShape)
        .then(if (tokens.isBrutalist) Modifier.background(diceFill)
            else Modifier.background(Brush.linearGradient(listOf(colors.surfaceContainerHigh, colors.tertiaryContainer))))
        .clickable(interactionSource = press, indication = androidx.compose.foundation.LocalIndication.current,
            enabled = !rolling && pool.isNotEmpty()) {
            rolling = true
            haptics.play(Haptic.Select)
            scope.launch {
                try {
                    if (!reduceMotion) repeat(7) { face = face % 6 + 1; delay(55L + it * 6L) }
                    face = (1..6).random()
                    latestPool.randomOrNull()?.let(latest)
                } finally { rolling = false }
            }
        }, verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Canvas(Modifier.size(60.dp).padding(14.dp)) {
            val unit = size.minDimension / 3f
            repeat(9) { i ->
                val center = androidx.compose.ui.geometry.Offset((i % 3 + .5f) * unit, (i / 3 + .5f) * unit)
                drawCircle(ink.copy(alpha = if (i in dots) .98f else .08f), unit * .34f, center)
            }
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = ink,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(8.dp))
    }
}

/** Keep the same decoded size and memory key across grid layouts and navigation. */
@Composable
fun rememberTileArtwork(url: String?): ImageRequest? = rememberSizedTileArtwork(url, 320)

// Round up to a cache bucket without exceeding the original decode size.
@Composable
private fun dialDecodeSize(sideDp: Int): Int {
    val pixels = with(androidx.compose.ui.platform.LocalDensity.current) { sideDp.dp.roundToPx() }
    return (((pixels + 31) / 32) * 32).coerceIn(64, 320)
}

// Separate memory keys keep small history thumbnails out of the portrait cache.
@Composable
private fun rememberSizedTileArtwork(url: String?, pixels: Int): ImageRequest? {
    val context = LocalPlatformContext.current
    return remember(context, url, pixels) {
        val source = url?.takeIf { it.isNotBlank() }.artworkAt(CARD_ART_PX) ?: return@remember null
        val key = "sonora:tile:$pixels:$source"
        ImageRequest.Builder(context).data(source).size(pixels, pixels)
            .memoryCacheKey(key).placeholderMemoryCacheKey(key)
            .crossfade(false).build()
    }
}
