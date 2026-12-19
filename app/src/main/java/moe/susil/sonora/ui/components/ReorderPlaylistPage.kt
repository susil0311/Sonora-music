package moe.susil.sonora.ui.components

import moe.susil.sonora.ui.theme.MidnightTokens
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import moe.susil.sonora.R
import moe.susil.sonora.data.model.ROW_ART_PX
import moe.susil.sonora.data.model.ShelfItem
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.UiState
import moe.susil.sonora.data.model.artworkAt
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.theme.ArtworkPalette

/**
 * Rearranges one of the account's playlists: every entry with a handle to drag
 * it by, and nothing sent until Save.
 *
 * Drawn in place of the playlist page's own track list, on that page's
 * artwork colours ([palette]), rather than in a sheet over it — the page is
 * already the playlist, and a sheet's own drag-to-dismiss was one more
 * gesture competing with the rows'. Back closes it, as the X does.
 *
 * Held locally and saved as one edit, rather than sent a move at a time while
 * dragging, because a drag passes through a dozen positions on the way to the
 * one it was meant for, and each of those would otherwise be a request that
 * could land out of order with the next.
 *
 * [entries] is the playlist as YouTube has it now — loading, failed, or the
 * list to start from. [saving] holds the form while the edit is out.
 */
@Composable
fun ReorderPlaylistPage(
    title: String,
    syncsToYouTube: Boolean,
    entries: UiState<List<Song>>,
    saving: Boolean,
    palette: ArtworkPalette,
    onSave: (List<Song>) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val original = (entries as? UiState.Success)?.data.orEmpty()
    val order = remember(original) { mutableStateListOf<Song>().apply { addAll(original) } }
    var selected by remember(original) { mutableStateOf(emptySet<String>()) }
    var removalHistory by remember(original) { mutableStateOf(emptyList<List<IndexedValue<Song>>>()) }
    val changed = order.map { it.setVideoId } != original.map { it.setVideoId }
    val close = {
        if (!saving) {
            if (selected.isNotEmpty()) selected = emptySet() else onClose()
        }
    }
    BackHandler(onBack = close)

    Column(modifier.fillMaxSize().padding(top = topBarContentPadding())) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 22.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = close, enabled = !saving) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.back),
                    tint = palette.onBackground,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.edit_playlist),
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (changed && !saving) {
                TextButton(
                    onClick = {
                        order.clear()
                        order.addAll(original)
                        selected = emptySet()
                        removalHistory = emptyList()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.reorder_reset),
                        color = palette.onBackgroundVariant,
                    )
                }
            }
            // The page's filled pill — white with dark text, as its Play is.
            Button(
                onClick = { onSave(order.toList()) },
                enabled = changed && !saving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black,
                    disabledContainerColor = Color.White.copy(alpha = 0.16f),
                    disabledContentColor = palette.onBackgroundVariant,
                ),
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = palette.onBackground,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Text(stringResource(if (syncsToYouTube) R.string.playlist_save_to_youtube_music else R.string.save_order))
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

        if (selected.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.playlist_edit_selected, selected.size),
                    color = palette.onBackground,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    removalHistory = removalHistory + listOf(order.withIndex().filter { it.value.setVideoId in selected })
                    order.removeAll { it.setVideoId in selected }
                    selected = emptySet()
                }, enabled = !saving) {
                    Text(stringResource(R.string.remove), color = palette.accent)
                }
            }
        } else if (removalHistory.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.playlist_edit_pending_removal, original.size - order.size),
                    color = palette.onBackground,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    removalHistory.last().forEach { (index, song) -> order.add(index.coerceAtMost(order.size), song) }
                    removalHistory = removalHistory.dropLast(1)
                }, enabled = !saving) {
                    Text(stringResource(R.string.playlist_edit_undo), color = palette.accent)
                }
            }
        }

        when (entries) {
            UiState.Loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    strokeWidth = 2.5.dp,
                    color = palette.onBackground,
                    modifier = Modifier.size(26.dp),
                )
            }

            is UiState.Error -> Text(
                text = entries.message,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onBackgroundVariant,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
            )

            is UiState.Success -> ReorderablePlaylistList(
                order = order,
                keyOf = { it.setVideoId ?: it.videoId },
                rowOf = { song -> ReorderListRow(song.title, song.artist, song.artworkAt(ROW_ART_PX), song) },
                enabled = !saving,
                palette = palette,
                contentPadding = contentPadding,
                selected = selected,
                onToggle = { key -> selected = if (key in selected) selected - key else selected + key },
            )
        }
    }
}

@Composable
fun ReorderLibraryPlaylists(
    playlists: List<ShelfItem>,
    palette: ArtworkPalette,
    contentPadding: PaddingValues,
    onSave: (List<String>) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val order = remember(playlists) { mutableStateListOf<ShelfItem>().apply { addAll(playlists) } }
    Column(Modifier.fillMaxSize().background(palette.background).padding(top = topBarContentPadding())) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.edit_library_playlist_order),
                style = MaterialTheme.typography.titleMedium,
                color = palette.onBackground,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { onSave(order.mapNotNull { it.browseId }) }) {
                Text(stringResource(R.string.save))
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
        ReorderablePlaylistList(
            order = order,
            keyOf = { requireNotNull(it.browseId) },
            rowOf = { ReorderListRow(it.title, it.subtitle, it.thumbnailUrl) },
            enabled = true,
            palette = palette,
            contentPadding = contentPadding,
        )
    }
}

private data class ReorderListRow(val title: String, val subtitle: String?, val artwork: String?, val song: Song? = null)

/**
 * The drag itself, over a lazy list so a collection of hundreds of entries
 * doesn't compose all of them at once.
 *
 * The held row keeps its entry key and the distance it is drawn from
 * its slot. Each time its centre
 * crosses into a neighbour the two trade places in [order], and the offset is
 * reduced by exactly the distance its slot just moved, so the row stays under
 * the finger rather than jumping with the swap.
 */
@Composable
private fun <T> ReorderablePlaylistList(
    order: MutableList<T>,
    keyOf: (T) -> String,
    rowOf: (T) -> ReorderListRow,
    enabled: Boolean,
    palette: ArtworkPalette,
    contentPadding: PaddingValues,
    selected: Set<String> = emptySet(),
    onToggle: ((String) -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    var held by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var autoScroll by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val edgeZone = with(density) { 56.dp.toPx() }
    val edgeSpeed = with(density) { 900.dp.toPx() }

    fun settle() {
        val key = held ?: return
        val items = listState.layoutInfo.visibleItemsInfo
        val dragged = items.firstOrNull { it.key == key } ?: return
        val top = dragged.offset + offset
        val center = top + dragged.size / 2f
        // The footer after the last row is a list item too, and
        // carrying a row onto it would move it to an index past the end.
        val target = items.firstOrNull { item ->
            item.key != key && item.index < order.size &&
                center >= item.offset && center <= item.offset + item.size
        }
        if (target != null) {
            val from = dragged.index
            val to = target.index
            if (from !in order.indices) return
            // LazyColumn holds its place by the key of the first visible row;
            // moving that row would drag the whole list along with it, so the
            // current position is pinned explicitly across the swap.
            val first = listState.firstVisibleItemIndex
            val firstOffset = listState.firstVisibleItemScrollOffset
            order.add(to, order.removeAt(from))
            if (from == first || to == first) listState.requestScrollToItem(first, firstOffset)
            offset -= (target.offset - dragged.offset).toFloat()
        }
        // Near either edge the list scrolls under the held row, so a track
        // can be carried further than one screen.
        val viewport = listState.layoutInfo
        autoScroll = when {
            top < viewport.viewportStartOffset + edgeZone && listState.canScrollBackward -> -edgeSpeed
            top + dragged.size > viewport.viewportEndOffset - edgeZone && listState.canScrollForward -> edgeSpeed
            else -> 0f
        }
    }

    fun end() {
        held = null
        offset = 0f
        autoScroll = 0f
    }

    LaunchedEffect(autoScroll != 0f) {
        if (autoScroll == 0f) return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (held != null && autoScroll != 0f) {
            val now = withFrameNanos { it }
            val seconds = ((now - previous) / 1_000_000_000f).coerceAtMost(1f / 30f)
            previous = now
            val scrolled = listState.scrollBy(autoScroll * seconds)
            if (scrolled == 0f) break
            // The list moved and the finger didn't: the row's slot went with
            // the list, so the row is drawn that much further from it.
            offset += scrolled
            settle()
        }
    }

    val haptics = rememberHaptics()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            itemsIndexed(order, key = { _, entry -> keyOf(entry) }) { index, entry ->
                val key = keyOf(entry)
                val row = rowOf(entry)
                val dragging = held == key
                val start: () -> Unit = {
                    haptics.play(Haptic.Tap)
                    held = key
                    offset = 0f
                }
                val drag: (Float) -> Unit = { delta ->
                    offset += delta
                    settle()
                }
                ReorderRow(
                    index = index,
                    lastIndex = order.lastIndex,
                    row = row,
                    palette = palette,
                    lifted = dragging,
                    enabled = enabled && selected.isEmpty(),
                    checked = key in selected,
                    selectionEnabled = enabled && row.song?.setVideoId != null && held == null,
                    onToggle = onToggle?.let { toggle -> { toggle(key) } },
                    onMoveToTop = {
                        val from = order.indexOfFirst { keyOf(it) == key }
                        if (from > 0) {
                            haptics.play(Haptic.Tap)
                            order.add(0, order.removeAt(from))
                        }
                    },
                    onMoveToBottom = {
                        val from = order.indexOfFirst { keyOf(it) == key }
                        if (from >= 0 && from < order.lastIndex) {
                            haptics.play(Haptic.Tap)
                            order.add(order.removeAt(from))
                        }
                    },
                    onDragStart = start,
                    onDrag = drag,
                    onDragEnd = ::end,
                    modifier = Modifier
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) offset else 0f }
                        .then(if (dragging) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)),
                )
            }
            item(key = "reorder-footer") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun ReorderRow(
    index: Int,
    lastIndex: Int,
    row: ReorderListRow,
    palette: ArtworkPalette,
    lifted: Boolean,
    enabled: Boolean,
    checked: Boolean,
    selectionEnabled: Boolean,
    onToggle: (() -> Unit)?,
    onMoveToTop: () -> Unit,
    onMoveToBottom: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Holding anywhere on the row picks it up too, not only the handle — the
    // handle is a small target, and a long press is what lists elsewhere on
    // the phone teach people to try first.
    val gestures = Modifier.pointerInput(enabled) {
        if (!enabled) return@pointerInput
        detectDragGesturesAfterLongPress(
            onDragStart = { onDragStart() },
            onDragEnd = onDragEnd,
            onDragCancel = onDragEnd,
            onDrag = { change, amount ->
                change.consume()
                onDrag(amount.y)
            },
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            // Opaque when lifted: it is drawn over the rows it passes.
            .background(if (lifted) palette.elevated.compositeOver(palette.background) else Color.Transparent)
            .then(gestures)
            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onToggle != null) {
            Checkbox(
                checked = checked,
                onCheckedChange = { onToggle() },
                enabled = selectionEnabled,
                modifier = Modifier.semantics { contentDescription = row.title },
            )
        }
        Text(
            text = "${index + 1}",
            style = MaterialTheme.typography.labelMedium,
            color = palette.onBackgroundVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(26.dp),
        )
        Spacer(Modifier.width(6.dp))
        AsyncImage(
            model = row.artwork,
            contentDescription = null,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(MidnightTokens.thumbnailRadius))
                .thumbnailBorder(RoundedCornerShape(MidnightTokens.thumbnailRadius))
                .background(palette.elevated),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (row.song != null) {
                ExplicitSongTitle(row.song, style = MaterialTheme.typography.bodyLarge, color = palette.onBackground)
            } else {
                Text(row.title, color = palette.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            row.subtitle?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(
            onClick = onMoveToTop,
            enabled = enabled && index > 0,
            modifier = Modifier.size(34.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.VerticalAlignTop,
                contentDescription = stringResource(R.string.reorder_move_top),
                tint = palette.onBackgroundVariant.copy(alpha = if (enabled && index > 0) 0.9f else 0.25f),
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(
            onClick = onMoveToBottom,
            enabled = enabled && index < lastIndex,
            modifier = Modifier.size(34.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.VerticalAlignBottom,
                contentDescription = stringResource(R.string.reorder_move_bottom),
                tint = palette.onBackgroundVariant.copy(alpha = if (enabled && index < lastIndex) 0.9f else 0.25f),
                modifier = Modifier.size(18.dp),
            )
        }
        Icon(
            imageVector = Icons.Rounded.DragHandle,
            contentDescription = stringResource(R.string.drag_to_reorder),
            tint = palette.onBackgroundVariant,
            modifier = Modifier
                .size(44.dp)
                .padding(10.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { onDragStart() },
                        onDragEnd = onDragEnd,
                        onDragCancel = onDragEnd,
                        onDrag = { change, amount ->
                            change.consume()
                            onDrag(amount.y)
                        },
                    )
                },
        )
    }
}
