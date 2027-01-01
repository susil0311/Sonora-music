// QueueScreen.kt

package com.mochyy.mochymusic.ui.player

import com.mochyy.mochymusic.ui.component.queuePick
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.PlayerHorizontalPadding
import com.mochyy.mochymusic.ui.component.PlayingIndicatorBox
import com.mochyy.mochymusic.ui.component.SwipeAction
import com.mochyy.mochymusic.ui.component.SwipeActionsBox
import com.mochyy.mochymusic.ui.component.SwipePlayNextColor
import com.mochyy.mochymusic.ui.component.SwipeRemoveColor
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.player.models.QueueItemData
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.ui.utils.resize
import kotlinx.coroutines.delay
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import com.mochyy.mochymusic.ui.utils.stableStatusBarsPadding

private val RowArtSize = 44.dp

/** How far a finger has to scroll one way before the controls hide or come back. */
private const val ImmersiveScrollPx = 24f

/** The artwork's top inside a 60dp row - where the card's artwork grows to. */
private val RowArtTop = (60.dp - RowArtSize) / 2
private val RowArtShape by squarable { RoundedCornerShape(8.dp) }

/** The handle's touch target. Centred on the button column below (34dp at [PlayerHorizontalPadding]). */
private val HandleSize = 44.dp
private val RowEndPadding = PlayerHorizontalPadding + 17.dp - HandleSize / 2

private val RowHighlightInset = 10.dp
private val PageHighlightEnd = 15.dp
private val RowHighlightShape by squarable { RoundedCornerShape(14.dp) }

private val ListTopFade = 18.dp

/** Long, like the lyrics: rows passing under the button column fade out into the seek bar. */
private val ListBottomFade = 96.dp

/** Thumbnails are drawn at 44dp: ask for a small image, not the 1200px one the player uses. */
private const val RowArtPx = 144

/** If the player never reports a committed move back (the song vanished meanwhile), stop waiting. */
private const val CommitWaitMs = 1_000L

// the queue page opened from the player like the lyrics, with sections history, now playing, continue playing and autoplay, and songs still to come are reordered with the handle on the right within their own section
@Composable
fun QueueScreen(
    onClose: () -> Unit,
    /** Distance from the bottom of the screen to the top of the seek bar: the list fades out there. */
    contentBottomInset: Dp,
    // how far the player's button column reaches up from there, rows scroll under it like lyrics but the list keeps this much room at its end so the last songs can be brought out
    controlsClearance: Dp,
    /** Sends a heart flying when the header's like button likes the song. */
    likeBurst: LikeBurstState? = null,
    // how far the page has grown out of the bottom card, 1 when it isn't growing from it, the next song's row grows out of the card's and the rest rise into place
    enterProgressProvider: () -> Float = { 1f },
    morph: CardMorphState? = null,
    /** Scrolling down the list hides the player's controls, like the lyrics; scrolling up shows them. */
    onImmersiveChange: (Boolean) -> Unit = {},
    // off where the queue sits in a pane with no cover above it (the full video mode)
    showHeader: Boolean = true,
    // off where the page already shows the song above the list
    showPlaying: Boolean = true,
    // a module's page with controls of its own, like the lyrics take them
    controls: PageControls? = null,
    modifier: Modifier = Modifier,
    headerContent: (@Composable () -> Unit)? = null,
    sonoraQueue: Boolean = false,
    queueActions: (@Composable () -> Unit)? = null,
) {
    if (!sonoraQueue && com.mochyy.mochymusic.ui.theme.LookTheme.treeQueue) {
        TreeQueueScreen(
            onClose = onClose,
            contentBottomInset = contentBottomInset,
            modifier = modifier,
        )
        return
    }
    val playerConnection = LocalPlayerConnection.current ?: return
    // one value for list, current index and title so the sections are never split against a stale index
    val snapshot by playerConnection.queueSnapshot.collectAsState()
    val localQueue by playerConnection.canReorderQueue.collectAsState(initial = false)
    val queueItems = snapshot.items
    val stableIds = remember(queueItems) {
        val seen = HashSet<Int>(queueItems.size)
        queueItems.all { seen.add(it.uid) }
    }
    val canReorder = localQueue && stableIds
    val currentIndex = snapshot.currentIndex
    val queueTitle = snapshot.title
    val trackInfo by playerConnection.uiState.trackInfo.collectAsState()
    val haptic = LocalHapticFeedback.current

    val (sonoraHistory) = com.mochyy.mochymusic.utils.rememberPreference(
        com.mochyy.mochymusic.constants.SonoraHistoryKey, defaultValue = false,
    )
    val (queueMotion) = com.mochyy.mochymusic.utils.rememberPreference(
        com.mochyy.mochymusic.constants.SonoraMotionKey, defaultValue = true,
    )
    val instantQueue = sonoraQueue && (!queueMotion || !com.mochyy.mochymusic.ui.utils.AppMotion.enabled)
    val showHistory = !sonoraQueue || sonoraHistory
    val playerRows = remember(queueItems, currentIndex, showPlaying, showHistory) {
        buildQueueRows(queueItems, currentIndex, showPlaying, showHistory)
    }

    // the list's own copy while a drag is reordering it, moves land here straight away and reach the player once when the finger lifts so no player update can yank the rows mid drag
    var localRows by remember { mutableStateOf<List<QueueRow>?>(null) }
    var draggingSection by remember { mutableStateOf<QueueSection?>(null) }
    var awaitingCommit by remember { mutableStateOf(false) }
    var dragGeneration by remember { mutableStateOf(0L) }
    LaunchedEffect(canReorder) {
        if (!canReorder) {
            draggingSection = null
            localRows = null
            awaitingCommit = false
        }
    }
    val rows = localRows ?: playerRows
    val original = queueActions != null
    val upcoming = remember(playerRows, original, stableIds) {
        if (!original || !stableIds) emptyList() else playerRows.mapNotNull { row ->
            (row as? QueueRow.Song)?.takeIf { it.section.reorderable }
        }
    }
    var selecting by remember(original) { mutableStateOf(false) }
    var picked by remember { mutableStateOf(emptySet<Int>()) }
    var pending by remember { mutableStateOf<List<QueueItemData>>(emptyList()) }
    if (original) LaunchedEffect(upcoming) {
        val selectedIds = picked
        if (selectedIds.isNotEmpty()) {
            picked = upcoming.mapNotNullTo(mutableSetOf<Int>()) { it.item.uid.takeIf(selectedIds::contains) }
        }
        if (upcoming.isEmpty()) selecting = false
    }
    if (pending.isNotEmpty()) {
        val songs = pending
        val database = com.mochyy.mochymusic.LocalDatabase.current
        com.mochyy.mochymusic.ui.menu.AddToPlaylistDialog(
            isVisible = true,
            onGetSong = {
                database.withTransaction {
                    songs.forEach { song -> song.metadata?.let { insert(it) } }
                }
                songs.map { it.mediaId }
            },
            onDismiss = { pending = emptyList() },
        )
    }

    // The committed order comes back from the player as a new playerRows: switch back to it then.
    LaunchedEffect(playerRows) {
        if (draggingSection == null) {
            localRows = null
            awaitingCommit = false
        }
    }
    LaunchedEffect(awaitingCommit, dragGeneration) {
        if (awaitingCommit) {
            val token = dragGeneration
            delay(CommitWaitMs)
            if (token != dragGeneration || draggingSection != null) return@LaunchedEffect
            localRows = null
            awaitingCommit = false
        }
    }

    val listState = rememberLazyListState(
        // open on now playing with history tucked above it, and the list keeps that header wher it is as songs move from one section into the next
        initialFirstVisibleItemIndex = remember(playerRows) {
            playerRows.indexOfFirst { it is QueueRow.Header && it.section != QueueSection.HISTORY }.coerceAtLeast(0)
        },
    )
    val reorderState = rememberReorderableLazyListState(
        lazyListState = listState,
        // A song dragged down under the buttons scrolls the list on, rather than only at the seek bar.
        scrollThresholdPadding = PaddingValues(bottom = controlsClearance),
    ) { from, to ->
        val current = localRows ?: return@rememberReorderableLazyListState
        // The lazy list and rows share indices. Verify keys in case a drag outruns layout.
        val fromIndex = if (current.getOrNull(from.index)?.key == from.key) from.index
            else current.indexOfFirst { it.key == from.key }
        val toIndex = if (current.getOrNull(to.index)?.key == to.key) to.index
            else current.indexOfFirst { it.key == to.key }
        if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) return@rememberReorderableLazyListState
        localRows = current.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }

    fun commitDrag(key: Any) {
        val section = draggingSection
        draggingSection = null
        val local = localRows ?: return
        val index = local.indexOfFirst { it.key == key }
        val moved = local.getOrNull(index) as? QueueRow.Song
        val currentUid = queueItems.getOrNull(currentIndex)?.uid
        // against the player's order as it is now, not when the drag began, since a song that started playing mid drag isn't in the list any more and has nowhere to move to
        val playerIndex = moved?.let { song -> playerRows.indexOfFirst { it.key == song.key } } ?: -1
        val newAfter = moved?.let { precedingUid(local, index, currentUid) }
        val oldAfter = precedingUid(playerRows, playerIndex, currentUid)
        if (!canReorder || section == null || moved == null || playerIndex < 0 || newAfter == null || newAfter == oldAfter) {
            localRows = null
            return
        }
        playerConnection.moveQueueItem(moved.item.uid, newAfter)
        awaitingCommit = true
    }

    // like the lyrics, scroll down and the controls slide away and scroll up they return, driven by the user's own scrolling only so the controls never vanish under a finger dragging a song
    var immersive by remember { mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onImmersiveChange(false) } }
    LaunchedEffect(immersive) { onImmersiveChange(immersive) }
    WakeControls(controls) { immersive = false }
    val highlightEnd = if (controls != null) PageHighlightEnd else RowHighlightInset
    val immersion by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (immersive) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (instantQueue) 0 else 420,
            easing = androidx.compose.animation.core.CubicBezierEasing(0.4f, 0f, 0.2f, 1f),
        ),
        label = "queueImmersion",
    )
    val scrollWatcher = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            private var travel = 0f

            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (draggingSection != null) return androidx.compose.ui.geometry.Offset.Zero
                val dy = consumed.y
                if (dy == 0f) return androidx.compose.ui.geometry.Offset.Zero
                // Accumulated in one direction, so a jittery finger doesn't flip it back and forth.
                travel = if ((travel < 0f) == (dy < 0f)) travel + dy else dy
                if (travel < -ImmersiveScrollPx) immersive = controls?.mayHide != false
                if (travel > ImmersiveScrollPx || !listState.canScrollBackward) immersive = false
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }

    // The song the card shows as "Next Song": its row is what the card grows into.
    val nextUid = queueItems.getOrNull(currentIndex + 1)?.uid
    val nextRowIndex = remember(rows, nextUid) {
        if (nextUid == null) -1 else rows.indexOfFirst {
            it is QueueRow.Song && it.item.uid == nextUid && it.section != QueueSection.HISTORY
        }
    }
    if (morph != null) {
        LaunchedEffect(nextRowIndex) {
            if (nextRowIndex < 0) morph.pageArtAnchor = androidx.compose.ui.geometry.Offset.Unspecified
        }
    }
    val density = androidx.compose.ui.platform.LocalDensity.current

    Column(modifier = modifier.fillMaxSize()) {
        // same box as the lyrics header, the cover is drawn here by the morph layer so this only holds its hitbox, and the like button moved up here from the button column
        if (showHeader) Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .stableStatusBarsPadding()
                    .then(if (original) Modifier.sonoraHeader() else Modifier
                        .padding(start = LyricsHeaderArtX, end = PlayerHorizontalPadding)
                        .padding(top = LyricsHeaderArtTopFromStatusBar, bottom = 10.dp)),
        ) {
            Box(
                modifier = Modifier
                    .size(if (original) SonoraHeaderArt else LyricsHeaderArtSize)
                    .clip(RoundedCornerShape(10.dp))
                    // With the controls hidden, the first tap brings them back; the next closes.
                    .clickable { if (immersive) immersive = false else onClose() },
            ) {
                if (original && !instantQueue) NowPlayingIndicator()
            }
            if (headerContent != null) {
                headerContent()
            } else {
                Spacer(modifier = Modifier.weight(1f))
                PressScaleActionButton(
                    icon = if (trackInfo.liked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill,
                    tint = if (trackInfo.liked) Color.White else Color.White.copy(alpha = 0.85f),
                    containerColor = if (trackInfo.liked) ButtonLit else ButtonFill,
                    onClick = {
                        if (likeBurst != null) {
                            likeBurst.likeFromButton(LikeSlot.QUEUE, trackInfo.liked, playerConnection::toggleLike)
                        } else {
                            playerConnection.toggleLike()
                        }
                    },
                    hasShadow = false,
                    modifier = Modifier.likeButtonTarget(likeBurst, LikeSlot.QUEUE),
                )
            }
        }
        queueActions?.invoke()

        // Pack-driven YouTube Music Up Next mood filters (disabled by default in mochy-essentials; hidden when disabled or unsupported)
        val queueMoodsEnabled by com.mochyy.mochymusic.backend.CatalogBackend.queueMoodsEnabled.collectAsState()
        val queueMoodChips by playerConnection.queueMoodChips.collectAsState()
        val queueMoodLoading by playerConnection.queueMoodLoading.collectAsState()
        val currentMediaId = queueItems.getOrNull(currentIndex)?.mediaId
        LaunchedEffect(queueMoodsEnabled, currentMediaId) {
            if (queueMoodsEnabled) playerConnection.refreshQueueMoods()
        }
        if (queueMoodsEnabled && queueMoodChips.isNotEmpty()) {
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(start = LyricsHeaderArtX, end = PlayerHorizontalPadding),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                items(
                    count = queueMoodChips.size,
                    key = { index -> queueMoodChips[index].title },
                ) { index ->
                    val chip = queueMoodChips[index]
                    val selected = chip.isSelected
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(30.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color.White.copy(alpha = 0.14f))
                            .clickable(enabled = !queueMoodLoading && chip.endpoint != null) {
                                playerConnection.selectQueueMood(chip)
                            }
                            .padding(horizontal = 13.dp),
                    ) {
                        Text(
                            text = chip.title,
                            fontFamily = com.mochyy.mochymusic.ui.theme.InterFontFamily,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            letterSpacing = (-0.2).sp,
                            color = if (selected) Color.Black else Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 2.dp, bottom = controlsClearance + 8.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                // ends at the top of the seek bar and fades into it like the lyrics, rows run on under the button column, and it's read while measuring so the 420ms slide doesn't recompose the page every frame
                .layout { measurable, constraints ->
                    val inset = ((controls?.height() ?: contentBottomInset) * (1f - immersion)).roundToPx().coerceAtLeast(0)
                    val placeable = measurable.measure(
                        constraints.copy(
                            minHeight = (constraints.minHeight - inset).coerceAtLeast(0),
                            maxHeight = (constraints.maxHeight - inset).coerceAtLeast(0),
                        )
                    )
                    layout(placeable.width, placeable.height + inset) { placeable.place(0, 0) }
                }
                .nestedScroll(scrollWatcher)
                .then(
                    if (sonoraQueue && (draggingSection != null || instantQueue)) Modifier
                    else Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithCache {
                            val top = (ListTopFade.toPx() / size.height.coerceAtLeast(1f)).coerceIn(0f, 0.5f)
                            val bottom = 1f - ((if (sonoraQueue) 28.dp else ListBottomFade).toPx() / size.height.coerceAtLeast(1f)).coerceIn(0f, 0.5f)
                            val fade = Brush.verticalGradient(
                                0f to Color.Transparent,
                                top to Color.Black,
                                bottom to Color.Black,
                                1f to Color.Transparent,
                            )
                            onDrawWithContent {
                                drawContent()
                                drawRect(brush = fade, blendMode = BlendMode.DstIn)
                            }
                        }
                ),
        ) {
            itemsIndexed(
                items = rows,
                key = { _, row -> row.key },
                contentType = { _, row -> row.contentType },
            ) { rowIndex, row ->
                val growsFromCard = morph != null && rowIndex == nextRowIndex
                // ReorderableItem owns the drag offset. Only animate placement of its neighbours.
                val rowMotion = if (instantQueue) Modifier else if (!sonoraQueue) Modifier.animateItem() else Modifier.animateItem(
                    fadeInSpec = if (draggingSection != null) null else tween(200),
                    fadeOutSpec = null,
                    placementSpec = tween(
                        durationMillis = if (draggingSection != null) 140 else 200,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                    ),
                )
                // on each row's own root not a wrapper, since animateitem and the reorder's lift only work on the item's root node
                val enter = Modifier
                        .then(
                            if (growsFromCard) {
                                Modifier.onGloballyPositioned { coords ->
                                    // before the row's own layer so its flight doesn't move the point it flies to
                                    val origin = coords.positionInRoot()
                                    with(density) {
                                        morph!!.pageArtAnchor = androidx.compose.ui.geometry.Offset(
                                            origin.x + LyricsHeaderArtX.toPx(),
                                            origin.y + (RowArtTop).toPx(),
                                        )
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                        .graphicsLayer {
                            val e = enterProgressProvider()
                            val flew = growsFromCard && applyCardFlight(
                                e = e,
                                cardAnchor = morph!!.cardArtAnchor,
                                pageAnchor = morph.pageArtAnchor,
                                localAnchor = androidx.compose.ui.geometry.Offset(
                                    LyricsHeaderArtX.toPx(),
                                    (RowArtTop).toPx(),
                                ),
                                cardToPage = CardToPageArtScale,
                            )
                            if (!flew) applyPageRowEnter(e, rowIndex - nextRowIndex.coerceAtLeast(0))
                        }
                when (row) {
                    is QueueRow.Header -> QueueSectionHeader(
                        section = row.section,
                        actions = if (original && row.section == upcoming.firstOrNull()?.section) ({
                            Text(
                                stringResource(if (selecting) R.string.done else R.string.mixit_select),
                                color = Color.White.copy(alpha = .8f), fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                modifier = Modifier.clickable {
                                    selecting = !selecting
                                    picked = emptySet()
                                }.padding(vertical = 12.dp, horizontal = 6.dp),
                            )
                            val canAdd = !selecting || picked.isNotEmpty()
                            Icon(
                                painterResource(R.drawable.playlist_add), stringResource(R.string.add_to_playlist),
                                tint = Color.White.copy(alpha = if (canAdd) .8f else .32f),
                                modifier = Modifier.size(44.dp).clickable(enabled = canAdd) {
                                    pending = upcoming.filter { !selecting || it.item.uid in picked }.map { it.item }
                                }.padding(10.dp),
                            )
                        }) else null,
                        compact = sonoraQueue,
                        queueTitle = queueTitle,
                        onClearHistory = {
                            playerConnection.removeQueueItems(
                                rows.mapNotNull { (it as? QueueRow.Song)?.takeIf { song -> song.section == QueueSection.HISTORY }?.item?.uid }
                            )
                        },
                        modifier = rowMotion.then(enter),
                    )

                    QueueRow.Empty -> Text(
                        text = stringResource(R.string.pc_queue_empty),
                        fontSize = 14.sp,
                        color = Color.White.copy(alpha = 0.45f),
                        modifier = rowMotion
                            .then(enter)
                            .padding(start = LyricsHeaderArtX, top = 6.dp, bottom = 12.dp),
                    )

                    is QueueRow.Song -> ReorderableItem(
                        state = reorderState,
                        key = row.key,
                        modifier = enter,
                        animateItemModifier = rowMotion,
                        // only rows of the section being dragged in take part, so a song can't be dropped into another section or into history by dragging past a header
                        enabled = canReorder && row.section.reorderable &&
                            (draggingSection == null || draggingSection == row.section),
                    ) { isDragging ->
                        val uid = row.item.uid
                        val nowPlaying = row.section == QueueSection.NOW_PLAYING
                        SwipeActionsBox(
                            // The song playing can't be removed or moved next.
                            enabled = stableIds && !selecting && draggingSection == null && !nowPlaying,
                            start = {
                                listOf(
                                    SwipeAction(
                                        icon = R.drawable.remove,
                                        color = SwipeRemoveColor,
                                        label = stringResource(R.string.remove_from_queue),
                                    ) { playerConnection.removeQueueItems(listOf(uid)) },
                                )
                            },
                            end = if (!canReorder) null else ({
                                listOf(
                                    SwipeAction(
                                        icon = R.drawable.swipe_play_next,
                                        color = SwipePlayNextColor,
                                        label = stringResource(R.string.play_next),
                                    ) { playerConnection.playQueueItemNext(uid) },
                                )
                            }),
                        ) {
                            QueueSongRow(
                                sonora = sonoraQueue,
                                instant = instantQueue,
                                selected = selecting && row.section.reorderable && uid in picked,
                                highlightEnd = highlightEnd,
                                item = row.item,
                                dimmed = row.section == QueueSection.HISTORY,
                                nowPlaying = nowPlaying,
                                isDragging = isDragging,
                                onClick = {
                                    if (!stableIds && !nowPlaying) return@QueueSongRow
                                    if (selecting && row.section.reorderable) {
                                        picked = if (uid in picked) picked - uid else picked + uid
                                    } else if (nowPlaying) playerConnection.togglePlayPause() else playerConnection.playQueueItem(uid)
                                },
                                handle = if (selecting && row.section.reorderable) {
                                    {
                                        androidx.compose.material3.Checkbox(
                                            checked = uid in picked,
                                            onCheckedChange = { checked -> picked = if (checked) picked + uid else picked - uid },
                                        )
                                    }
                                } else if (!canReorder || !row.section.reorderable) {
                                    null
                                } else {
                                    {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(if (original) 48.dp else HandleSize)
                                                .draggableHandle(
                                                    onDragStarted = {
                                                        dragGeneration++
                                                        awaitingCommit = false
                                                        localRows = rows
                                                        draggingSection = row.section
                                                        haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                                    },
                                                    onDragStopped = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                                        commitDrag(row.key)
                                                    },
                                                ),
                                        ) {
                                            if (original) {
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    repeat(2) {
                                                        Box(Modifier.width(14.dp).height(2.dp)
                                                            .background(Color.White.copy(alpha = .62f), RoundedCornerShape(1.dp)))
                                                    }
                                                }
                                            } else Icon(
                                                painter = painterResource(R.drawable.queue_drag_handle),
                                                contentDescription = null,
                                                tint = Color.White.copy(alpha = if (isDragging) 0.9f else 0.5f),
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class QueueSection(val reorderable: Boolean) {
    HISTORY(false),
    NOW_PLAYING(false),
    NEXT_IN_QUEUE(true),
    CONTINUE(true),
    AUTOPLAY(true),
}

private sealed interface QueueRow {
    val key: Any
    val contentType: String

    data class Header(val section: QueueSection) : QueueRow {
        override val key: Any get() = "queue_header_${section.name}"
        override val contentType get() = "header"
    }

    data class Song(val item: QueueItemData, val section: QueueSection, override val key: Any) : QueueRow {
        override val contentType get() = "song"
    }

    data object Empty : QueueRow {
        override val key: Any get() = "queue_empty"
        override val contentType get() = "empty"
    }
}

// splits the play order around the current sogn which gets a section of its own, rows keep each song's key as it moves so a song change slides the rows up a place, and hand queued songs lead the upcoming ones in their own next in queue section
private fun buildQueueRows(items: List<QueueItemData>, currentIndex: Int, showPlaying: Boolean, showHistory: Boolean): List<QueueRow> {
    val rows = ArrayList<QueueRow>(items.size + 4)
    // window uids are hashed down to an int, if two collide keep the lazy keys unique anyway rather than crash the list
    val usedKeys = HashSet<Int>(items.size)
    fun addSong(index: Int, section: QueueSection) {
        val item = items[index]
        val key: Any = if (usedKeys.add(item.uid)) item.uid else "${item.uid}#$index"
        rows += QueueRow.Song(item, section, key)
    }

    val current = currentIndex.coerceIn(-1, items.lastIndex)
    if (showHistory && current > 0) {
        rows += QueueRow.Header(QueueSection.HISTORY)
        for (i in 0 until current) addSong(i, QueueSection.HISTORY)
    }
    if (current >= 0 && showPlaying) {
        rows += QueueRow.Header(QueueSection.NOW_PLAYING)
        addSong(current, QueueSection.NOW_PLAYING)
    }

    // what the user queued by hand comes first, in the order they queued it
    var i = current + 1
    val nextStart = i
    while (i < items.size && items[i].isManual && !items[i].isAutoplay) i++
    val hasNext = i > nextStart
    if (hasNext) {
        rows += QueueRow.Header(QueueSection.NEXT_IN_QUEUE)
        for (j in nextStart until i) addSong(j, QueueSection.NEXT_IN_QUEUE)
    }

    val continueStart = i
    var continueEnd = i
    while (continueEnd < items.size && !items[continueEnd].isAutoplay) continueEnd++
    val hasContinue = continueEnd > continueStart
    val hasAutoplay = continueEnd < items.size

    if (hasContinue || !hasNext) {
        rows += QueueRow.Header(QueueSection.CONTINUE)
        for (j in continueStart until continueEnd) addSong(j, QueueSection.CONTINUE)
        if (!hasContinue && !hasAutoplay) rows += QueueRow.Empty
    }

    if (hasAutoplay) {
        rows += QueueRow.Header(QueueSection.AUTOPLAY)
        for (j in continueEnd until items.size) addSong(j, QueueSection.AUTOPLAY)
    }
    return rows
}

// the song a row plays after, which is where a dropped song gets moved to, the row above it or the now playing row at the top of continue playing, and history is never an anchor
private fun precedingUid(rows: List<QueueRow>, index: Int, currentUid: Int?): Int? {
    if (index < 0) return null
    for (i in index - 1 downTo 0) {
        val song = rows[i] as? QueueRow.Song ?: continue
        return if (song.section == QueueSection.HISTORY) currentUid else song.item.uid
    }
    return currentUid
}

@Composable
private fun QueueSectionHeader(
    actions: (@Composable () -> Unit)?,
    compact: Boolean,
    section: QueueSection,
    queueTitle: String?,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = when (section) {
        QueueSection.HISTORY -> stringResource(R.string.history)
        QueueSection.NOW_PLAYING -> stringResource(R.string.now_playing)
        QueueSection.NEXT_IN_QUEUE -> stringResource(R.string.queue_next_in_queue)
        QueueSection.CONTINUE -> stringResource(R.string.continue_playing)
        QueueSection.AUTOPLAY -> stringResource(R.string.pc_queue_autoplay)
    }
    val fromTitle = queueTitle?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.pc_queue_from, it) }
    val similar = stringResource(R.string.pc_queue_similar)
    val subtitle = when (section) {
        QueueSection.HISTORY, QueueSection.NOW_PLAYING, QueueSection.NEXT_IN_QUEUE -> null
        QueueSection.CONTINUE -> fromTitle
        QueueSection.AUTOPLAY -> similar
    }

    Row(
        verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Bottom,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = LyricsHeaderArtX, end = PlayerHorizontalPadding, top = if (compact) 6.dp else 16.dp, bottom = if (compact) 4.dp else 8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = if (compact) 14.sp else 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    fontSize = if (compact) 14.sp else 13.sp,
                    lineHeight = 17.sp,
                    color = Color.White.copy(alpha = 0.6f),
                    maxLines = if (compact) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions?.invoke()
        if (section == QueueSection.HISTORY) {
            Text(
                text = stringResource(R.string.clear),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .clickable(onClick = onClearHistory)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun QueueSongRow(
    sonora: Boolean,
    instant: Boolean,
    selected: Boolean,
    item: QueueItemData,
    dimmed: Boolean,
    /** The song playing: a light highlight and the playing bars over its cover. */
    nowPlaying: Boolean,
    isDragging: Boolean,
    onClick: () -> Unit,
    // on a module's page the queue runs further out on the right for its handles, the highlight takes that back to stay even with its left side
    highlightEnd: Dp,
    handle: (@Composable () -> Unit)?,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val artwork = remember(context, item.artworkUri) {
        val url = item.artworkUri?.toString() ?: return@remember null
        coil3.request.ImageRequest.Builder(context)
            .data(url.resize(RowArtPx, RowArtPx))
            .size(RowArtPx)
            .build()
    }
    val interactionSource = remember { MutableInteractionSource() }
    val lift = if (sonora && !instant) androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = tween(160), label = "Queue drag lift",
    ) else null

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
        modifier = Modifier
            .fillMaxWidth()
            .height(if (sonora && !nowPlaying) 56.dp else 60.dp)
            .queuePick(item)
            .graphicsLayer {
                val s = if (sonora) 1f + .012f * (lift?.value ?: 0f) else if (isDragging) 1.02f else 1f
                scaleX = s
                scaleY = s
            }
            // Inset like the swipe slab, so the press highlight and the lifted row share its shape.
            .padding(start = RowHighlightInset, end = highlightEnd)
            .then(if (lift == null) Modifier else Modifier.graphicsLayer {
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
                shadowElevation = 6.dp.toPx() * lift.value
            })
            .then(
                if (sonora && selected) {
                    val shape = RoundedCornerShape(14.dp)
                    Modifier.clip(shape).border(1.dp, Color.White.copy(alpha = .36f), shape)
                } else if (sonora && nowPlaying) {
                    val card = RoundedCornerShape(16.dp)
                    Modifier.clip(card).border(1.dp, Color.White.copy(alpha = 0.15f), card)
                } else if (sonora) Modifier.clip(RoundedCornerShape(14.dp)) else Modifier.clip(RowHighlightShape)
            )
            .background(
                when {
                    isDragging -> Color.White.copy(alpha = if (sonora) .18f else .12f)
                    sonora && selected -> Color.White.copy(alpha = .13f)
                    nowPlaying -> Color.White.copy(alpha = if (sonora) 0.09f else 0.07f)
                    else -> Color.Transparent
                }
            )
            .clickable(
                enabled = !isDragging,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White),
                onClick = onClick,
            )
            .padding(start = LyricsHeaderArtX - RowHighlightInset, end = RowEndPadding - highlightEnd),
    ) {
        Box(modifier = Modifier.size(if (!sonora) RowArtSize else if (nowPlaying) 48.dp else RowArtSize)) {
            AsyncImage(
                model = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(if (sonora) RoundedCornerShape(10.dp) else RowArtShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .graphicsLayer { alpha = if (dimmed) 0.6f else 1f },
            )
            if (nowPlaying) NowPlayingIndicator()
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer { alpha = if (dimmed) 0.6f else 1f },
        ) {
            Text(
                text = item.title,
                fontSize = if (sonora) 16.sp else 15.sp,
                lineHeight = if (sonora) 24.sp else 19.sp,
                fontWeight = if (sonora) FontWeight.Medium else FontWeight.SemiBold,
                color = if (sonora) Color.White.copy(alpha = .92f) else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.artist.isNotBlank()) {
                Text(
                    text = item.artist,
                    fontSize = if (sonora) 14.sp else 13.sp,
                    lineHeight = if (sonora) 20.sp else 17.sp,
                    color = Color.White.copy(alpha = if (sonora) .72f else .6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (handle != null) {
            Spacer(modifier = Modifier.width(4.dp))
            handle()
        } else {
            // Same text width as the rows that have a handle.
            Spacer(modifier = Modifier.width(if (sonora) 52.dp else 4.dp + HandleSize))
        }
    }
}

// the playing bars or the play glyph while paused over the now playing cover, its own scope so play and pause recompose this and not the row or the list
@Composable
private fun NowPlayingIndicator() {
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    PlayingIndicatorBox(
        isActive = true,
        playWhenReady = isPlaying,
        shape = RowArtShape,
        modifier = Modifier.fillMaxSize(),
    )
}
