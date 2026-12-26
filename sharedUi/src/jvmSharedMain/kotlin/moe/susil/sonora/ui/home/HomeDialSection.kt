package moe.susil.sonora.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import moe.susil.sonora.data.home.ArtistDial
import moe.susil.sonora.data.home.DialEntry
import moe.susil.sonora.data.home.SpeedDial
import moe.susil.sonora.data.home.dialId
import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.ShelfItem
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.theme.brutalistHardShadow

/**
 * Compact 3x3 Speed Dial and horizontal Artists dial ported from Laya.
 * Supports pinning and removing tiles via long press, and adapts cleanly to
 * both Midnight Glass and Brutalist design styles.
 */
@Composable
fun HomeDialSection(
    shelves: List<HomeShelf>,
    speedDialTitle: String,
    artistsTitle: String,
    newBadgeLabel: String,
    onItemClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
    pins: Set<String> = emptySet(),
    hidden: Set<String> = emptySet(),
    pinLabel: String = "Pin to dial",
    unpinLabel: String = "Unpin from dial",
    removeLabel: String = "Remove from dial",
    onTogglePin: ((String) -> Unit)? = null,
    onRemove: ((String) -> Unit)? = null,
    showSpeedDial: Boolean = true,
) {
    val speedEntries = remember(shelves, pins, hidden, showSpeedDial) {
        if (showSpeedDial) SpeedDial.entries(shelves, pins = pins, hidden = hidden, limit = 9)
        else emptyList()
    }
    val artists = remember(shelves, hidden) { ArtistDial.tiles(shelves, hidden = hidden) }
    if (speedEntries.isEmpty() && artists.isEmpty()) return

    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme

    Column(modifier = modifier.fillMaxWidth()) {
        if (showSpeedDial && speedEntries.size >= 3) {
            Text(
                text = speedDialTitle,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (tokens.isBrutalist) FontWeight.ExtraBold else FontWeight.SemiBold,
                    fontSize = if (tokens.isBrutalist) 19.sp else MaterialTheme.typography.titleMedium.fontSize,
                    lineHeight = if (tokens.isBrutalist) 25.sp else MaterialTheme.typography.titleMedium.lineHeight,
                    letterSpacing = (-0.2).sp,
                ),
                color = colors.onBackground,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
            val rows = speedEntries.chunked(SpeedDial.COLUMNS)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rows.forEachIndexed { rowIndex, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEachIndexed { colIndex, entry ->
                            SpeedDialTile(
                                entry = entry,
                                newBadgeLabel = newBadgeLabel,
                                pinLabel = pinLabel,
                                unpinLabel = unpinLabel,
                                removeLabel = removeLabel,
                                onClick = { onItemClick(entry.item) },
                                onTogglePin = onTogglePin?.let { cb -> { cb(entry.item.dialId) } },
                                onRemove = onRemove?.let { cb -> { cb(entry.item.dialId) } },
                                colorIndex = rowIndex * SpeedDial.COLUMNS + colIndex,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(SpeedDial.COLUMNS - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (artists.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = artistsTitle,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (tokens.isBrutalist) FontWeight.ExtraBold else FontWeight.SemiBold,
                    fontSize = if (tokens.isBrutalist) 19.sp else MaterialTheme.typography.titleMedium.fontSize,
                    lineHeight = if (tokens.isBrutalist) 25.sp else MaterialTheme.typography.titleMedium.lineHeight,
                    letterSpacing = (-0.2).sp,
                ),
                color = colors.onBackground,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(artists.size, key = { idx -> artists[idx].browseId ?: artists[idx].title }) { idx ->
                    val artist = artists[idx]
                    Column(
                        modifier = Modifier
                            .width(76.dp)
                            .clickable { onItemClick(artist) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val avatarShape = if (tokens.isBrutalist) RoundedCornerShape(tokens.cardRadius) else CircleShape
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .then(
                                    if (tokens.isBrutalist) {
                                        Modifier.brutalistHardShadow(
                                            tokens.hardShadowOffset,
                                            tokens.brutalistShadowAt(idx, colors.background),
                                            tokens.cardRadius,
                                        )
                                    } else Modifier,
                                )
                                .clip(avatarShape)
                                .background(colors.surfaceContainerHigh)
                                .border(
                                    width = if (tokens.isBrutalist) tokens.borderWidth else 0.75.dp,
                                    color = if (tokens.isBrutalist) colors.outline else Color.White.copy(alpha = 0.1f),
                                    shape = avatarShape,
                                ),
                        ) {
                            AsyncImage(
                                model = artist.thumbnailUrl,
                                contentDescription = artist.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = artist.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpeedDialTile(
    entry: DialEntry,
    newBadgeLabel: String,
    pinLabel: String,
    unpinLabel: String,
    removeLabel: String,
    onClick: () -> Unit,
    onTogglePin: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier,
    colorIndex: Int = 0,
) {
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val shape = if (tokens.isBrutalist) RoundedCornerShape(tokens.cardRadius) else RoundedCornerShape(12.dp)
    var menuOpen by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .then(
                if (tokens.isBrutalist) {
                    Modifier.brutalistHardShadow(
                        tokens.hardShadowOffset,
                        tokens.brutalistShadowAt(colorIndex, colors.background),
                        tokens.cardRadius,
                    )
                } else Modifier,
            )
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .border(
                width = if (tokens.isBrutalist) tokens.borderWidth else 0.75.dp,
                color = if (entry.pinned) tokens.brandAccent(colors.surfaceContainerLow)
                else if (tokens.isBrutalist) colors.outline else Color.White.copy(alpha = 0.1f),
                shape = shape,
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (onTogglePin != null || onRemove != null) ({ menuOpen = true }) else null,
            ),
    ) {
        AsyncImage(
            model = entry.item.thumbnailUrl,
            contentDescription = entry.item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.78f),
                    ),
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            Text(
                text = entry.item.title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (entry.isNewRelease) {
            Text(
                text = newBadgeLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                ),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(tokens.brandAccent(colors.surfaceContainerLow))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
        } else if (entry.pinned) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(tokens.brandAccent(colors.surfaceContainerLow)),
            )
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
        ) {
            onTogglePin?.let { toggle ->
                DropdownMenuItem(
                    text = { Text(if (entry.pinned) unpinLabel else pinLabel) },
                    onClick = { menuOpen = false; toggle() },
                )
            }
            onRemove?.let { remove ->
                DropdownMenuItem(
                    text = { Text(removeLabel) },
                    onClick = { menuOpen = false; remove() },
                )
            }
        }
    }
}
