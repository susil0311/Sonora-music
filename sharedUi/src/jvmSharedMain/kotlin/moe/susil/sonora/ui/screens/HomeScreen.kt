package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.personality.MemeCopy
import moe.susil.sonora.ui.personality.memeMode

import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import moe.susil.sonora.ui.theme.MidnightTokens
import moe.susil.sonora.ui.theme.rememberArtworkAccent
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.snap
import moe.susil.sonora.ui.components.trackArtSize
import moe.susil.sonora.ui.components.CAP_BRIM_X
import moe.susil.sonora.ui.components.CAP_BRIM_Y
import moe.susil.sonora.ui.components.SantaCap
import moe.susil.sonora.ui.components.Snowfall
import moe.susil.sonora.ui.components.isHolidaySeason
import moe.susil.sonora.ui.components.contextClick
import moe.susil.sonora.ui.AppUi
import moe.susil.sonora.sharedui.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.DrawableResource
import androidx.compose.foundation.Image
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.stringArrayResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import moe.susil.sonora.ui.theme.brutalistHardShadow
import moe.susil.sonora.ui.theme.brutalistKeycap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import moe.susil.sonora.ui.components.longPressMenuClickable
import moe.susil.sonora.ui.components.pressScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlin.random.Random
import moe.susil.sonora.ui.components.ShelfRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Storage
import moe.susil.sonora.ui.icons.SonoraIcons
import coil3.compose.AsyncImage
import moe.susil.sonora.data.model.CARD_ART_PX
import moe.susil.sonora.data.model.HomeChip
import moe.susil.sonora.data.model.HomeLayout
import moe.susil.sonora.data.model.prioritizeHomeSections
import moe.susil.sonora.data.model.HomeSectionPref
import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.arrange
import moe.susil.sonora.data.model.ROW_ART_PX
import moe.susil.sonora.data.model.ShelfItem
import moe.susil.sonora.data.model.ShelfLayout
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.TopPick
import moe.susil.sonora.data.model.TopPickMood
import moe.susil.sonora.data.model.UiState
import java.util.Locale
import moe.susil.sonora.data.model.artworkAt
import moe.susil.sonora.ui.components.MessageState
import moe.susil.sonora.ui.components.PAGE_GUTTER
import moe.susil.sonora.ui.components.RowMoreButton
import moe.susil.sonora.ui.components.PullToRefresh
import moe.susil.sonora.ui.components.SHELF_CARD_WIDTH
import moe.susil.sonora.ui.components.VideoThumbnails
import moe.susil.sonora.ui.components.SearchPlayingBars
import moe.susil.sonora.ui.components.SignInBanner
import moe.susil.sonora.ui.components.feedMoreSkeleton
import moe.susil.sonora.ui.components.feedSkeleton
import moe.susil.sonora.ui.components.recentlyPlayedSkeleton
import moe.susil.sonora.ui.components.thumbnailBorder
import moe.susil.sonora.ui.components.trackColumnWidth
import moe.susil.sonora.ui.player.MeshGradientBackground
import moe.susil.sonora.ui.player.MeshPalette

internal val LocalHomeDisplay = compositionLocalOf { 0 }
private const val RECENTS_TITLE = "Recents"
private const val RECENT_TRACKS_PER_COLUMN = 4

internal fun List<ShelfItem>.playingItemMatcher(song: Song?): (ShelfItem) -> Boolean {
    song ?: return { false }
    // The card that was played, when the shelf holds it, and only that one —
    // see [moe.susil.sonora.data.model.playingRowMatcher], which rows use.
    if (any { it.videoId == song.videoId }) return { it.videoId == song.videoId }
    val byName = firstOrNull { it.videoId != null && it.title == song.title && it.subtitle == song.artist }
        ?: return { false }
    return { it == byName }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: UiState<List<HomeShelf>>,
    listState: LazyListState,
    /** The tapped item and the recommendation shelf it came from. */
    onItemClick: (ShelfItem, String) -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    /** The app name for the Home wordmark, or null to omit the header — the desktop's pages carry no heading. */
    title: String?,
    replayYear: ReplayYearBadge? = null,
    brandHeight: Dp = 52.dp,
    brandLogoModifier: Modifier = Modifier,
    brandStyle: TextStyle = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
    brandEndInset: Dp = PAGE_GUTTER,
    signedIn: Boolean = true,
    onSignIn: (() -> Unit)? = null,
    /**
     * Holding a card rather than tapping it. Every card on the feed answers,
     * whichever kind it is: the caller reads the item the same way it does for
     * a tap, so a track card opens the track menu and a card that points at a
     * collection opens the album / playlist one.
     */
    onItemLongPress: ((ShelfItem) -> Unit)? = null,
    // Explore doesn't page — only Home has a continuation worth following.
    onLoadMore: (() -> Unit)? = null,
    loadingMore: Boolean = false,
    recentlyPlayedLoading: Boolean = false,
    currentSong: Song? = null,
    isPlaying: Boolean = false,
    headerExtra: (@Composable () -> Unit)? = null,
    /**
     * The "Top Picks for You" row above Recents. Null while it has not been
     * built yet, empty when there is nothing to pick from. The row is only
     * drawn by a caller that can act on it, i.e. passes [onTopPickClick].
     */
    topPicks: List<TopPick>? = null,
    topPicksLoading: Boolean = false,
    /** The signed-in account's name, for the personal station's "Name's Station". */
    listenerName: String? = null,
    onTopPickClick: ((TopPick, String) -> Unit)? = null,
    onTopPickLongPress: ((TopPick) -> Unit)? = null,
    /** A Find Your Mood tile, and its name. The shelf is only drawn when this is set. */
    onMoodClick: ((TopPickMood, String) -> Unit)? = null,
    /** Find Your Mood's Show all: every mood and activity. */
    onMoodsShowAll: () -> Unit = {},
    /** Whether the Top Picks and mood artwork may animate — see [LocalArtworkMotion]. */
    artworkMotion: Boolean = true,
    /** Saved listener name used for the personalized Home greeting, or null/blank for fallback. */
    greetingName: String? = null,
    greetingFontFamily: FontFamily? = null,
    animateGreeting: Boolean = false,
    greetingSeed: Int = 0,
    greetingHour: Int = rememberSaveable { java.time.LocalTime.now().hour },
    /**
     * YouTube Music's chips across the top of Home (Energize, Workout,
     * Relax…). The row is only drawn when [onChipSelect] is set. While one is
     * [selectedChip], [state] is that chip's feed and the page's own shelves
     * (Top Picks, Find Your Mood, Recents) step aside, as on the official app.
     */
    chips: List<HomeChip> = emptyList(),
    selectedChip: HomeChip? = null,
    /** A chip, or null for "All": the whole feed. */
    onChipSelect: ((HomeChip?) -> Unit)? = null,
    /**
     * The listener's own order and visibility for the rows. An empty layout is
     * the default: the feed's order, every row shown. Not applied to a chip's
     * feed, which is YouTube's category page rather than the listener's Home.
     */
    homeLayout: HomeLayout = HomeLayout.Default,
    onSantaCapTap: (() -> Unit)? = null,
    displayFlags: Int = 0,
    pageFailed: Boolean = false,
    retryPage: () -> Unit = {},
    homeDials: (@Composable () -> Unit)? = null,
    customSpeedDial: Boolean = false,
    homeDialHasItems: Boolean = false,
) {
    // Keep the fade outside the lazy item so scrolling back doesn't replay it.
    val reduceMotion by AppUi.reduceMotion.collectAsStateWithLifecycle()
    val lightMotion by moe.susil.sonora.ui.player.PlayerPlatform.host.lightweightMotion.collectAsStateWithLifecycle()
    val holiday = remember { isHolidaySeason() }
    var snowBurst by remember { mutableIntStateOf(0) }
    LaunchedEffect(artworkMotion, reduceMotion, lightMotion) {
        if (!artworkMotion || reduceMotion || lightMotion) snowBurst = 0
    }
    val capTap = onSantaCapTap?.takeIf { holiday }?.let { tap ->
        {
            if (artworkMotion && !reduceMotion && !lightMotion) snowBurst++
            tap()
        }
    }
    val moveGreeting = animateGreeting && !reduceMotion && !lightMotion
    val greetingMotionMs = moe.susil.sonora.ui.theme.LocalDesignTokens.current.standardMotionMs
    val greetingAlpha = remember { Animatable(if (moveGreeting) 0f else 1f) }
    LaunchedEffect(moveGreeting, greetingMotionMs) {
        if (moveGreeting) greetingAlpha.animateTo(1f, tween(greetingMotionMs, easing = FastOutSlowInEasing))
        else greetingAlpha.snapTo(1f)
    }

    // YouTube's Listen again drawn as Speed dial, a grid at the head of Home
    // (see [SpeedDialShelf]); off leaves the shelf as the feed's other rows are.
    val speedDialOn by SpeedDialSetting.enabled.collectAsStateWithLifecycle()
    val chipFeed = selectedChip != null
    // Playback and progress changes cannot invalidate the feed's ordering.
    val hasPicks = !chipFeed && onTopPickClick != null
    val hasMoods = !chipFeed && onMoodClick != null
    val rowPlan = remember(state, chipFeed, customSpeedDial, speedDialOn, homeLayout, hasPicks, hasMoods) {
        val rows = if (state is UiState.Success) state.data else emptyList()
        planHomeRows(
            if (customSpeedDial && !chipFeed) rows.filterNot {
                moe.susil.sonora.data.home.SpeedDial.shelfRank(it.title) == 0
            } else rows,
            if (chipFeed) HomeLayout.Default else homeLayout,
            speedDialOn && !chipFeed && !customSpeedDial, hasPicks, hasMoods,
        )
    }
    var moodSeed by rememberSaveable { mutableIntStateOf(Random.nextInt()) }
    LaunchedEffect(refreshing) { if (refreshing) moodSeed = Random.nextInt() }
    // Top Picks' pictures and motion wait for the feed — see LocalArtworkImages.
    val showCooking = memeMode()
    val feedReady = state !is UiState.Loading
    CompositionLocalProvider(
        LocalHomeDisplay provides displayFlags,
        LocalArtworkMotion provides (artworkMotion && feedReady && !lightMotion && !reduceMotion),
        LocalArtworkImages provides feedReady,
    ) {
    // The loops also hold still while the feed is being scrolled — see
    // LocalArtworkScrolling for why that is asked rather than provided.
    PausedWhileScrolling(listState) {

    val homeTokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val ambientScheme = MaterialTheme.colorScheme
    val ambientDark = ambientScheme.background.luminance() < 0.5f
    // Flat themes never render the ambient glow. Avoid even scheduling palette
    // extraction (including a new decode when the playing track changes).
    val ambientArtwork = if (title != null && feedReady && !lightMotion && !homeTokens.disableBlur) {
        val firstCover = remember(rowPlan) {
            rowPlan.byKey.values.asSequence().flatMap { it.items.asSequence() }
                .mapNotNull { it.thumbnailUrl }.firstOrNull { it.isNotBlank() }
        }
        rememberArtworkAccent(currentSong?.thumbnailUrl ?: firstCover)
    } else Color.Transparent
    val ambientBrand = homeTokens.brandAccent(ambientScheme.background)
    val glowAlphaPrimary = if (ambientDark) 0.22f else 0.11f
    val glowAlphaSecondary = if (ambientDark) 0.15f else 0.08f

    Box(
        modifier.drawWithCache {
            // Cache the gradient brushes across scroll frames.
            val enabled = title != null && feedReady && !lightMotion && !homeTokens.disableBlur && size.width > 0f
            val primary = if (enabled) Brush.radialGradient(
                colors = listOf((if (ambientArtwork.alpha == 0f) ambientBrand else ambientArtwork).copy(alpha = glowAlphaPrimary), Color.Transparent),
                center = Offset(size.width * 0.16f, size.width * 0.08f),
                radius = minOf(size.width * 0.88f, 420.dp.toPx()),
            ) else null
            val secondary = if (enabled) Brush.radialGradient(
                colors = listOf(ambientBrand.copy(alpha = glowAlphaSecondary), Color.Transparent),
                center = Offset(size.width * 0.88f, minOf(size.width * 0.18f, 100.dp.toPx())),
                radius = minOf(size.width * 0.68f, 360.dp.toPx()),
            ) else null
            onDrawBehind {
                // Read the scroll offset only during drawing. No feed recomposition per pixel.
                if (primary != null && secondary != null) {
                    val strength = when {
                        reduceMotion -> 1f
                        listState.firstVisibleItemIndex > 0 -> 0f
                        else -> {
                            val header = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0
                            1f - (listState.firstVisibleItemScrollOffset / header.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        }
                    }
                    if (strength > 0f) {
                        drawRect(brush = primary, alpha = strength)
                        drawRect(brush = secondary, alpha = strength)
                    }
                }
            }
        },
    ) {
    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            if (title != null) {
                item(key = "home-header") {
                    Column {
                        HomeBrand(title, replayYear, brandHeight, brandEndInset, brandStyle, brandLogoModifier, capTap)
                        if ((displayFlags and 4) == 0) {
                            HomeGreeting(
                                greetingName = greetingName,
                                seed = greetingSeed,
                                hour = greetingHour,
                                family = greetingFontFamily,
                                modifier = Modifier.graphicsLayer {
                                    alpha = greetingAlpha.value
                                    translationY = 10.dp.toPx() * (1f - greetingAlpha.value)
                                },
                            )
                        }
                    }
                }
            }
            if (!signedIn && onSignIn != null) {
                item(key = "signed-out-banner") {
                    SignInBanner(
                        onSignIn = onSignIn,
                        modifier = Modifier.padding(bottom = 8.dp),
                        motion = LocalArtworkMotion.current && !listState.isScrollInProgress,
                    )
                }
            }
            if (onChipSelect != null && chips.isNotEmpty()) {
                item(key = "home-chips") {
                    HomeChipRow(chips, selectedChip, onChipSelect)
                }
            }
            if (headerExtra != null && state is UiState.Success && !chipFeed) {
                item(key = "home-header-extra") {
                    headerExtra()
                }
            }
            if (homeDials != null && (state is UiState.Success || homeDialHasItems)) {
                item(key = "home-dials") { homeDials() }
            }
            // Speed dial leads Home once the feed lands (see
            // [withSpeedDialLeading]), so its grid holds that place meanwhile.
            if (state is UiState.Loading && (speedDialOn || customSpeedDial) && !chipFeed && !homeDialHasItems) {
                speedDialSkeleton()
            }
            // Top Picks can paint before the feed lands. Once it has, every
            // row — Top Picks, moods and shelves alike — is drawn in the
            // listener's own order by [homeRows].
            if (state !is UiState.Success && onTopPickClick != null && !chipFeed &&
                homeLayout.isVisible(HomeLayout.TOP_PICKS)
            ) {
                when {
                    !topPicks.isNullOrEmpty() -> item(key = "top-picks") {
                        TopPicksShelf(
                            picks = topPicks,
                            listenerName = listenerName,
                            onClick = onTopPickClick,
                            onLongPress = onTopPickLongPress,
                        )
                    }
                    topPicks == null && topPicksLoading -> topPicksSkeleton()
                }
            }
            when (state) {
                is UiState.Loading -> {
                    if (showCooking) item(key = "home:loading-caption") {
                        Text(
                            text = MemeCopy.LOADING,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
                        )
                    }
                    if (recentlyPlayedLoading && !chipFeed && homeLayout.isVisible(HomeLayout.RECENTS)) {
                        recentlyPlayedSkeleton()
                    }
                    feedSkeleton()
                }
                is UiState.Error -> item {
                    MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                }
                is UiState.Success -> {
                    if (recentlyPlayedLoading && !chipFeed && homeLayout.isVisible(HomeLayout.RECENTS)) {
                        recentlyPlayedSkeleton()
                    }
                    if (chipFeed && state.data.isEmpty()) {
                        item { MessageState(voiceText(VoiceLine.HOME_CHIP_EMPTY, stringResource(Res.string.home_chip_empty))) }
                    }
                    // A chip's feed is YouTube's category page: the page's own
                    // rows step aside, and the listener's Home order is not
                    // imposed on shelves it was never arranged for.
                    homeRows(
                        plan = rowPlan,
                        topPicks = topPicks,
                        topPicksLoading = topPicksLoading,
                        listenerName = listenerName,
                        onTopPickClick = onTopPickClick.takeUnless { chipFeed },
                        onTopPickLongPress = onTopPickLongPress,
                        onMoodClick = onMoodClick.takeUnless { chipFeed },
                        onMoodsShowAll = onMoodsShowAll,
                        moodSeed = moodSeed,
                        onItemClick = onItemClick,
                        onItemLongPress = onItemLongPress,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        fadeMs = homeTokens.quickMotionMs,
                        reduceMotion = reduceMotion || lightMotion,
                    )
                    if (pageFailed) item(key = "page-failure") {
                            MessageState(stringResource(Res.string.hq_failed), actionLabel = stringResource(Res.string.retry), onAction = retryPage)
                        } else if (loadingMore) feedMoreSkeleton()
                        else if (!chipFeed && state.data.isEmpty() && !recentlyPlayedLoading && !topPicksLoading) {
                            item { MessageState(voiceText(VoiceLine.HQ_EMPTY, stringResource(Res.string.hq_empty)), actionLabel = stringResource(Res.string.retry), onAction = onRetry) }
                        }
                }
            }
        }
    }
    // Over the feed; draws only, so taps and scrolls pass through it.
    if (artworkMotion && !reduceMotion && !lightMotion) Snowfall(snowBurst)
    }

    }
    }

    if (onLoadMore != null && state is UiState.Success && !pageFailed && !refreshing) {
        val loadMore by rememberUpdatedState(onLoadMore)
        // Emit only on entering the tail zone or when its total changes.
        // Restarting on loadingMore still rechecks after a short page arrives,
        // without dispatching another callback on every scroll position.
        LaunchedEffect(listState, loadingMore) {
            snapshotFlow {
                val layout = listState.layoutInfo
                val total = layout.totalItemsCount
                val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
                if (!loadingMore && total > 0 && lastVisible >= total - 3) total else 0
            }.collect { nearTailTotal ->
                if (nearTailTotal > 0) loadMore()
            }
        }
    }
}

/**
 * Home's chips, as YouTube Music draws them: separate rounded rectangles in a
 * faint fill that scroll sideways, the selected one solid. There is no "All":
 * tapping the selected chip again clears it, back to the whole feed.
 */
@Composable
private fun HomeChipRow(
    chips: List<HomeChip>,
    selected: HomeChip?,
    onSelect: (HomeChip?) -> Unit,
) {
    val haptics = rememberHaptics()
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
        contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(CHIP_SPACING),
    ) {
        itemsIndexed(chips, key = { _, chip -> chip.title }) { index, chip ->
            HomeChipItem(
                title = chip.title,
                index = index,
                selected = chip == selected,
                onClick = {
                    haptics.play(Haptic.Select)
                    onSelect(if (chip == selected) null else chip)
                },
            )
        }
    }
}

@Composable
private fun HomeChipItem(title: String, index: Int, selected: Boolean, onClick: () -> Unit) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    if (tokens.isMaterialYou) {
        androidx.compose.material3.FilterChip(
            selected = selected,
            onClick = onClick,
            label = { Text(title, maxLines = 1) },
        )
        return
    }
    val colors = MaterialTheme.colorScheme
    val reduced by AppUi.reduceMotion.collectAsStateWithLifecycle()
    val chipShape = if (tokens.isBrutalist) tokens.fieldShape else CircleShape
    val chipAccent = tokens.brutalistAccentAt(index, colors.background)
    val fill by animateColorAsState(
        when {
            selected && tokens.isBrutalist -> chipAccent
            selected -> colors.onSurface
            tokens.isBrutalist -> colors.surface
            else -> colors.surfaceContainerHigh.copy(alpha = .88f)
        },
        animationSpec = if (reduced) snap() else tween(tokens.quickMotionMs),
        label = "chipFill",
    )
    val label by animateColorAsState(
        when {
            selected && tokens.isBrutalist -> tokens.brutalistOnAccent(chipAccent)
            selected -> colors.surface
            else -> colors.onSurface
        },
        animationSpec = if (reduced) snap() else tween(tokens.quickMotionMs),
        label = "chipLabel",
    )
    val chipBorderColor = when {
        tokens.isBrutalist -> colors.outline
        selected -> Color.Transparent
        else -> colors.outlineVariant.copy(alpha = 0.45f)
    }
    // Keep a 48dp touch target around the smaller visual pill.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .then(if (tokens.isBrutalist) Modifier else Modifier.clip(chipShape))
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .let { mod ->
                    if (tokens.isBrutalist) {
                        mod.brutalistKeycap(
                            offset = if (selected) 2.dp else 1.dp,
                            color = tokens.shadowColor(colors.background),
                            cornerRadius = tokens.fieldRadius,
                            pressed = pressed,
                        )
                    } else mod.pressScale(interaction, targetScale = 0.96f)
                }
                .heightIn(min = if (tokens.isBrutalist) 38.dp else 32.dp)
                .clip(chipShape)
                .background(fill)
                .border(tokens.borderWidth, chipBorderColor, chipShape)
                .padding(horizontal = 13.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selected && tokens.isBrutalist) {
                // The selected dot always uses the foreground of its actual fill.
                Box(Modifier.size(7.dp).background(label, if (tokens.isBrutalist) chipShape else CircleShape))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = if (tokens.isBrutalist) FontWeight.Bold else FontWeight.W600,
                ),
                color = label,
                maxLines = 1,
            )
        }
    }
}

private val ChipShape = RoundedCornerShape(MidnightTokens.fieldRadius)
private val CHIP_SPACING = 6.dp

internal data class HomeRowPlan(
    val dial: String?,
    val byKey: Map<String, HomeShelf>,
    val sections: List<HomeSectionPref>,
)

internal fun planHomeRows(
    shelves: List<HomeShelf>,
    layout: HomeLayout,
    speedDial: Boolean,
    picks: Boolean,
    moods: Boolean,
): HomeRowPlan {
    val byKey = linkedMapOf<String, HomeShelf>()
    var dial: String? = null
    val natural = buildList {
        if (picks) add(HomeSectionPref(HomeLayout.TOP_PICKS, "Top Picks"))
        for (shelf in shelves) {
            val key = HomeLayout.keyForShelf(shelf.title, RECENTS_TITLE)
            if (key in byKey) continue
            byKey[key] = shelf
            if (speedDial && dial == null && isSpeedDialSource(shelf.title) && shelf.items.isNotEmpty()) dial = key
            add(HomeSectionPref(key, shelf.title))
            if (moods && byKey.size == 1) add(HomeSectionPref(HomeLayout.FIND_YOUR_MOOD, "Find Your Mood"))
        }
        if (moods && byKey.isEmpty()) add(HomeSectionPref(HomeLayout.FIND_YOUR_MOOD, "Find Your Mood"))
    }
    return HomeRowPlan(dial, byKey, layout.arrange(natural.prioritizeHomeSections()).withSpeedDialLeading(dial, layout))
}

/**
 * Home's rows in the listener's order.
 *
 * The input is the feed as it arrived; the layout is an arrangement of keys,
 * so this builds the feed's own order first (Top Picks, the lead shelf, Find
 * Your Mood, the rest) and lets [HomeLayout.arrange] reorder and hide it. A
 * row the layout has never seen stays at the end, in feed order, which is how
 * a shelf YouTube has just added, or a built-in added in a later version,
 * appears without the listener having to opt in.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.homeRows(
    plan: HomeRowPlan,
    fadeMs: Int,
    topPicks: List<TopPick>?,
    topPicksLoading: Boolean,
    listenerName: String?,
    onTopPickClick: ((TopPick, String) -> Unit)?,
    onTopPickLongPress: ((TopPick) -> Unit)?,
    onMoodClick: ((TopPickMood, String) -> Unit)?,
    onMoodsShowAll: () -> Unit,
    moodSeed: Int,
    onItemClick: (ShelfItem, String) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    currentSong: Song?,
    isPlaying: Boolean,
    reduceMotion: Boolean,
) {
    val (speedDialKey, shelfByKey, sections) = plan
    sections.forEach { section ->
        when (section.key) {
            HomeLayout.TOP_PICKS -> when {
                !topPicks.isNullOrEmpty() -> item(key = "top-picks") {
                    TopPicksShelf(
                        picks = topPicks,
                        listenerName = listenerName,
                        onClick = onTopPickClick!!,
                        onLongPress = onTopPickLongPress,
                    )
                }
                topPicks == null && topPicksLoading -> topPicksSkeleton()
            }
            HomeLayout.FIND_YOUR_MOOD -> item(key = "find-your-mood") {
                Box(if (reduceMotion) Modifier else Modifier.animateItem(
                    fadeInSpec = tween(fadeMs, easing = FastOutSlowInEasing),
                    fadeOutSpec = null,
                    placementSpec = null,
                )) {
                    FindYourMoodShelf(onMoodClick!!, onMoodsShowAll, moodSeed)
                }
            }
            else -> shelfByKey[section.key]?.let { shelf ->
                item(key = section.key) {
                    Box(if (reduceMotion) Modifier else Modifier.animateItem(
                        fadeInSpec = tween(fadeMs, easing = FastOutSlowInEasing),
                        fadeOutSpec = null,
                        placementSpec = null,
                    )) {
                        val openItem: (ShelfItem) -> Unit = { item -> onItemClick(item, shelf.title) }
                        if (section.key == speedDialKey) {
                            val title = stringResource(Res.string.speed_dial)
                            SpeedDialShelf(
                                shelf = shelf,
                                title = title,
                                onItemClick = { item -> onItemClick(item, title) },
                                onItemLongPress = onItemLongPress,
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                            )
                        // Listen again and Quick picks are lists on the web player,
                        // as Recents is here: one pager for all three.
                        } else if (shelf.layout == ShelfLayout.LIST ||
                            shelf.title.equals(RECENTS_TITLE, ignoreCase = true)
                        ) {
                            RecentShelf(
                                shelf = shelf,
                                onItemClick = openItem,
                                onItemLongPress = onItemLongPress,
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                            )
                        } else {
                            Shelf(
                                shelf = shelf,
                                onItemClick = openItem,
                                onItemLongPress = onItemLongPress,
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                                largeHeader = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Speed dial at the head of Home, unless the listener has placed its shelf.
 *
 * Switched on, it is the row meant to be at hand, so it leads. A listener who
 * has moved that shelf in the Home editor has said where they want it, and
 * that place stands.
 */
private fun List<HomeSectionPref>.withSpeedDialLeading(key: String?, layout: HomeLayout): List<HomeSectionPref> {
    if (key == null || layout.sections.any { it.key == key }) return this
    val at = indexOfFirst { it.key == key }
    if (at <= 0) return this
    return toMutableList().also { it.add(0, it.removeAt(at)) }
}

/** The same four-rows-per-page treatment used by an artist's Top songs. */
@Composable
private fun RecentShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    currentSong: Song?,
    isPlaying: Boolean,
) {
    Column(Modifier.padding(bottom = if ((LocalHomeDisplay.current and 1) != 0) MidnightTokens.compactShelfSpacing else MidnightTokens.shelfSpacing)) {
        RecentSectionHeader(title = localizeShelfTitle(shelf.title))
        val isCurrentItem = remember(shelf.items, currentSong) { shelf.items.playingItemMatcher(currentSong) }
        val columns = remember(shelf.items) { shelf.items.chunked(RECENT_TRACKS_PER_COLUMN) }
        val columnKeys = remember(shelf.items) {
            shelfCardKeys(shelf.items).chunked(RECENT_TRACKS_PER_COLUMN).map { it.first() }
        }
        BoxWithConstraints {
            val columnWidth = trackColumnWidth(maxWidth)
            ShelfRow(
                contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(
                    count = columns.size,
                    key = { columnKeys[it] },
                    contentType = { "recent-column" },
                ) { index ->
                    val column = columns[index]
                    Column(Modifier.width(columnWidth)) {
                        column.forEach { item ->
                            RecentTrackRow(
                                item = item,
                                onClick = { onItemClick(item) },
                                onLongPress = onItemLongPress?.let { { it(item) } },
                                isCurrent = isCurrentItem(item),
                                isPlaying = isCurrentItem(item) && isPlaying,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentSectionHeader(title: String) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    Column(
        modifier = Modifier
            .padding(horizontal = PAGE_GUTTER, vertical = 10.dp)
            .fillMaxWidth(),
    ) {
        Text(
            text = title,
            style = if (tokens.isBrutalist) {
                largeSectionTitleStyle().copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp)
            } else {
                largeSectionTitleStyle()
            },
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RecentTrackRow(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    isCurrent: Boolean,
    isPlaying: Boolean,
) {
    CompactTrackRow(
        title = item.title,
        subtitle = item.subtitle,
        thumbnailUrl = item.thumbnailUrl,
        onClick = onClick,
        onLongPress = onLongPress,
        isCurrent = isCurrent,
        isPlaying = isPlaying,
        isVideo = item.isVideo,
    )
}

/**
 * One row of Recents' four-to-a-column pager. Public so the desktop artist page
 * can list its top songs the same way.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompactTrackRow(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    /** A music video: its thumbnail at 16:9 rather than squared off. */
    isVideo: Boolean = false,
) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val shape = if (tokens.isBrutalist || tokens.isMaterialYou) tokens.fieldShape else RoundedCornerShape(MidnightTokens.fieldRadius)
    val thumbShape = if (tokens.isBrutalist || tokens.isMaterialYou) tokens.thumbnailShape else RoundedCornerShape(MidnightTokens.thumbnailRadius)
    val accent = tokens.brandAccent(colors.background)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tokens.isBrutalist) Modifier.padding(vertical = 3.dp) else Modifier)
            .pressScale(interaction, targetScale = 0.985f)
            .clip(shape)
            .background(
                when {
                    isCurrent && tokens.isBrutalist -> tokens.brutalistCardFillAt(0, colors.background)
                    tokens.isBrutalist -> colors.surface
                    isCurrent -> colors.primary.copy(alpha = 0.08f)
                    else -> Color.Transparent
                },
            )
            .then(
                if (tokens.isBrutalist) Modifier.border(
                    if (isCurrent) tokens.borderWidth else 1.dp,
                    if (isCurrent) accent else colors.outline,
                    shape,
                ) else Modifier,
            )
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress, interactionSource = interaction)
            .contextClick(onLongPress)
            .padding(horizontal = if (tokens.isBrutalist) 6.dp else 0.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.trackArtSize(48.dp, isVideo)) {
            AsyncImage(
                model = thumbnailUrl.artworkAt(ROW_ART_PX),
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
                text = title,
                style = if (tokens.isBrutalist) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    else MaterialTheme.typography.titleMedium,
                color = if (tokens.isBrutalist) colors.onSurface else if (isCurrent) colors.primary else colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onLongPress != null) {
            RowMoreButton(onClick = onLongPress, keepWithinRow = tokens.isBrutalist)
        }
    }
}

@Composable
private fun HomeBrand(title: String, replayYear: ReplayYearBadge?, height: Dp, endInset: Dp, style: TextStyle, logoModifier: Modifier, capTap: (() -> Unit)? = null) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(height).padding(start = PAGE_GUTTER, end = endInset),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Keep the logo, title and Replay together beside the profile actions.
        val widthRatio = if (replayYear == null) 5f else 8.5f
        val brandColor = MaterialTheme.colorScheme.onBackground
        val size = with(LocalDensity.current) {
            style.fontSize.toDp().coerceAtMost(minOf(height * 0.65f, maxWidth / widthRatio))
        }
        val logoSize = size * 1.15f
        // Scale just the wordmark so the logo and Replay badge retain their sizes.
        val wordmarkSize = size * 0.9f
        Row(
            horizontalArrangement = Arrangement.spacedBy(size * 0.3f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val haptics = rememberHaptics()
            val capLabel = stringResource(Res.string.santa_cap_play)
            Box(Modifier.size(logoSize).then(
                if (capTap != null) Modifier.clickable(onClickLabel = capLabel) {
                    haptics.play(Haptic.Tap)
                    capTap()
                } else Modifier
            )) {
                Image(
                    painter = painterResource(Res.drawable.ic_sonora_logo),
                    contentDescription = null,
                    modifier = logoModifier.fillMaxSize(),
                    // A single theme-aware monochrome mark matches the wordmark.
                    colorFilter = ColorFilter.tint(brandColor),
                )
                if (capTap != null) {
                    // Seat the fur brim on the upper orbit of the actual logo
                    // (including its transparent inset). Rotate around the brim
                    // itself so tilting the cap cannot lift it off the mark.
                    val capSize = logoSize * 0.64f
                    SantaCap(
                        Modifier
                            .wrapContentSize(Alignment.TopStart, unbounded = true)
                            .offset(
                                x = logoSize * 0.43f - capSize * CAP_BRIM_X,
                                y = logoSize * 0.205f - capSize * CAP_BRIM_Y,
                            )
                            .size(capSize)
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(CAP_BRIM_X, CAP_BRIM_Y)
                                rotationZ = -20f
                            },
                    )
                }
            }
            Text(
                text = title,
                style = with(LocalDensity.current) {
                    style.copy(fontSize = wordmarkSize.toSp(), lineHeight = (wordmarkSize * 1.2f).toSp())
                },
                color = brandColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (replayYear != null) {
                ReplayYearButton(replayYear, height = logoSize * 0.68f)
            }
        }
    }
}

@Composable
private fun HomeGreeting(
    greetingName: String?,
    hour: Int,
    seed: Int,
    family: FontFamily?,
    modifier: Modifier,
) {
    val paperStyle = moe.susil.sonora.ui.theme.LocalDesignTokens.current.isBrutalist
    val greetingStyle = MaterialTheme.typography.headlineMedium.copy(
        fontSize = if (paperStyle) 29.sp else 25.sp,
        lineHeight = if (paperStyle) 36.sp else 31.sp,
        fontFamily = if (paperStyle) MaterialTheme.typography.headlineMedium.fontFamily
            else family ?: MaterialTheme.typography.headlineMedium.fontFamily,
        fontWeight = if (paperStyle) FontWeight.ExtraBold else if (family == null) FontWeight.Bold else FontWeight.Medium,
    )
    val greetings = stringArrayResource(
        when (hour) {
            in 5..11 -> Res.array.greetings_morning
            in 12..16 -> Res.array.greetings_afternoon
            in 17..21 -> Res.array.greetings_evening
            else -> Res.array.greetings_night
        },
    )
    val greeting = voiceText(
        when (hour) {
            in 5..11 -> VoiceLine.MORNING
            in 12..16 -> VoiceLine.AFTERNOON
            in 17..21 -> VoiceLine.EVENING
            else -> VoiceLine.NIGHT
        },
        greetings[Math.floorMod(seed, greetings.size)],
        seed = seed,
    )
    val suffix = when (moe.susil.sonora.ui.personality.LocalVoice.current) {
        null, moe.susil.sonora.ui.personality.Voice.FLIRTY -> "\u00A0♡"
        else -> ""
    }
    val namedTemplate = stringResource(Res.string.greeting_named, greeting, "__NAME__" + suffix)
    fun styledGreeting(name: String?): AnnotatedString {
        if (name == null) return AnnotatedString(greeting)
        val start = namedTemplate.indexOf("__NAME__")
        val text = namedTemplate.replace("__NAME__", name)
        if (paperStyle || family == null || start < 0) return AnnotatedString(text)
        return AnnotatedString.Builder(text).apply {
            addStyle(
                SpanStyle(fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic),
                start, start + name.length,
            )
        }.toAnnotatedString()
    }
    val lines = stringArrayResource(Res.array.home_quotes)
    val timedAside = if (moe.susil.sonora.ui.personality.LocalVoice.current ==
        moe.susil.sonora.ui.personality.Voice.FLIRTY && Math.floorMod(seed, 5) == 0
    ) {
        when (hour) {
            in 5..11 -> "Woke up thinking about someone? There’s a playlist for that."
            in 0..4 -> "Headphones on. Imaginary scenarios again?"
            else -> null
        }
    } else null
    val line = timedAside ?: voiceText(
        when (Math.floorMod(seed, 3)) {
            0 -> VoiceLine.QUOTE1
            1 -> VoiceLine.QUOTE2
            else -> VoiceLine.QUOTE3
        },
        lines[Math.floorMod(seed * 7 + 3, lines.size)],
        seed = Math.floorDiv(seed, 3),
    )
    val textMeasurer = rememberTextMeasurer()

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER)
            .padding(top = 6.dp, bottom = 8.dp),
    ) {
        val maxWidthPx = constraints.maxWidth
        val resolvedName = remember(greetingName, namedTemplate, greetingStyle, maxWidthPx, textMeasurer, paperStyle) {
            resolveHomeGreetingName(greetingName) { full ->
                textMeasurer.measure(
                    text = styledGreeting(full),
                    style = greetingStyle,
                    maxLines = 1,
                ).size.width <= maxWidthPx
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = styledGreeting(resolvedName),
                modifier = Modifier.semantics { heading() },
                style = greetingStyle,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if ((LocalHomeDisplay.current and 8) == 0) Text(
                text = line,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Keep the title baseline and accessible heading consistent when switching destinations. */
@Composable
internal fun BrowsePageHeading(title: String) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    Text(
        text = title,
        style = MaterialTheme.typography.headlineLarge,
        fontWeight = if (tokens.isBrutalist) FontWeight.ExtraBold else FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = PAGE_GUTTER, end = PAGE_GUTTER, top = 8.dp, bottom = 14.dp)
            .semantics { heading() },
    )
}

/** Editorial shelf headings from the Midnight type scale. */
@Composable
private fun largeSectionTitleStyle(): TextStyle =
    MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)

/** Consistent shelf hierarchy, with a separate labeled action when available. */
@Composable
internal fun SectionHeader(
    title: String,
    subtitle: String = "",
    onShowAll: (() -> Unit)? = null,
    large: Boolean = false,
) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val displayTitle = localizeShelfTitle(title)
    val displaySubtitle = localizeShelfSubtitle(subtitle)
    val baseTitleStyle = if (large) largeSectionTitleStyle()
        else MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    Row(
        modifier = Modifier
            .padding(horizontal = PAGE_GUTTER, vertical = if (large) 12.dp else 8.dp)
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = displayTitle,
                modifier = Modifier.semantics { heading() },
                style = if (tokens.isBrutalist) {
                    baseTitleStyle.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.2).sp,
                    )
                } else baseTitleStyle,
                color = colors.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (displaySubtitle.isNotBlank() && !displaySubtitle.equals(displayTitle, ignoreCase = true)) {
                Text(
                    text = displaySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onShowAll != null) {
            TextButton(
                onClick = onShowAll,
                modifier = Modifier.padding(start = 8.dp).widthIn(max = 140.dp).heightIn(min = 48.dp),
                shape = tokens.pillShape,
                colors = ButtonDefaults.textButtonColors(
                    containerColor = if (tokens.isMaterialYou) colors.secondaryContainer else colors.surfaceContainerHigh,
                    contentColor = if (tokens.isMaterialYou) colors.onSecondaryContainer else colors.onSurface,
                ),
            ) {
                Text(
                    text = stringResource(Res.string.show_all).let { if (tokens.isBrutalist) it.uppercase() else it },
                    style = if (tokens.isBrutalist) {
                        MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    } else MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
@Composable
internal fun localizeShelfTitle(title: String): String {
    val trimmed = title.trim()
    return when {
        trimmed.equals("Recents", ignoreCase = true) ||
            trimmed.equals("Recently played", ignoreCase = true) ||
            trimmed.equals("Gần đây", ignoreCase = true) ||
            trimmed.equals("最近", ignoreCase = true) ->
            stringResource(Res.string.shelf_recents)
        trimmed.equals("Playlists", ignoreCase = true) ||
            trimmed.equals("Danh sách phát", ignoreCase = true) ||
            trimmed.equals("再生リスト", ignoreCase = true) ->
            stringResource(Res.string.playlists)
        trimmed.equals("Albums", ignoreCase = true) ||
            trimmed.equals("Album", ignoreCase = true) ||
            trimmed.equals("アルバム", ignoreCase = true) ->
            stringResource(Res.string.albums)
        trimmed.equals("Artists", ignoreCase = true) ||
            trimmed.equals("Nghệ sĩ", ignoreCase = true) ||
            trimmed.equals("アーティスト", ignoreCase = true) ->
            stringResource(Res.string.artists)
        trimmed.equals("Subscriptions", ignoreCase = true) ||
            trimmed.equals("Đã đăng ký", ignoreCase = true) ||
            trimmed.equals("登録チャンネル", ignoreCase = true) ->
            stringResource(Res.string.subscriptions)
        trimmed.equals("Trending community playlists", ignoreCase = true) ||
            trimmed.equals("Danh sách phát cộng đồng thịnh hành", ignoreCase = true) ||
            trimmed.equals("Danh sách phát thịnh hành trong cộng đồng người dùng", ignoreCase = true) ||
            trimmed.equals("急上昇のコミュニティ再生リスト", ignoreCase = true) ->
            stringResource(Res.string.shelf_trending_community_playlists)
        trimmed.equals("Featured playlists for you", ignoreCase = true) ||
            trimmed.equals("Danh sách phát đề xuất cho bạn", ignoreCase = true) ||
            trimmed.equals("Danh sách phát nổi bật dành cho bạn", ignoreCase = true) ||
            trimmed.equals("おすすめの再生リスト", ignoreCase = true) ->
            stringResource(Res.string.shelf_featured_playlists_for_you)
        trimmed.equals("Quick picks", ignoreCase = true) ||
            trimmed.equals("Lựa chọn nhanh", ignoreCase = true) ||
            trimmed.equals("Chọn nhanh đài phát", ignoreCase = true) ||
            trimmed.equals("クイック ミックス", ignoreCase = true) ->
            stringResource(Res.string.shelf_quick_picks)
        trimmed.equals("Listen again", ignoreCase = true) ||
            trimmed.equals("Nghe lại", ignoreCase = true) ||
            trimmed.equals("もう一度聴く", ignoreCase = true) ->
            stringResource(Res.string.shelf_listen_again)
        trimmed.equals("Mixed for you", ignoreCase = true) ||
            trimmed.equals("Dành riêng cho bạn", ignoreCase = true) ||
            trimmed.equals("ミックス", ignoreCase = true) ->
            stringResource(Res.string.shelf_mixed_for_you)
        trimmed.startsWith("Similar to", ignoreCase = true) -> {
            val rest = trimmed.substring(10).trim()
            stringResource(Res.string.shelf_similar_to, rest)
        }
        trimmed.startsWith("Tương tự như", ignoreCase = true) -> {
            val rest = trimmed.substring(12).trim()
            stringResource(Res.string.shelf_similar_to, rest)
        }
        trimmed.equals("Forgotten favorites", ignoreCase = true) ||
            trimmed.equals("Giai điệu quen thuộc", ignoreCase = true) ||
            trimmed.equals("よく聴いたお気に入りの曲", ignoreCase = true) ->
            stringResource(Res.string.shelf_forgotten_favorites)
        trimmed.equals("Recommended music videos", ignoreCase = true) ||
            trimmed.equals("Video âm nhạc đề xuất", ignoreCase = true) ||
            trimmed.equals("おすすめのミュージック ビデオ", ignoreCase = true) ->
            stringResource(Res.string.shelf_recommended_music_videos)
        trimmed.equals("From your library", ignoreCase = true) ||
            trimmed.equals("Từ thư viện của bạn", ignoreCase = true) ||
            trimmed.equals("ライブラリから", ignoreCase = true) ->
            stringResource(Res.string.shelf_from_your_library)
        trimmed.equals("Charts", ignoreCase = true) ||
            trimmed.equals("Bảng xếp hạng", ignoreCase = true) ||
            trimmed.equals("チャート", ignoreCase = true) ->
            stringResource(Res.string.shelf_charts)
        trimmed.equals("New releases", ignoreCase = true) ||
            trimmed.equals("Bản phát hành mới", ignoreCase = true) ||
            trimmed.equals("最新リリース", ignoreCase = true) ->
            stringResource(Res.string.shelf_new_releases)
        trimmed.equals("Top music videos", ignoreCase = true) ||
            trimmed.equals("Video âm nhạc hàng đầu", ignoreCase = true) ||
            trimmed.equals("人気のミュージック ビデオ", ignoreCase = true) ->
            stringResource(Res.string.shelf_top_music_videos)
        trimmed.equals("For you", ignoreCase = true) ||
            trimmed.equals("Dành cho bạn", ignoreCase = true) ||
            trimmed.equals("あなたへのおすすめ", ignoreCase = true) ->
            stringResource(Res.string.shelf_for_you)
        trimmed.equals("Hits today", ignoreCase = true) ||
            trimmed.equals("Today's Hits", ignoreCase = true) ||
            trimmed.equals("Bản hit hôm nay", ignoreCase = true) ||
            trimmed.equals("今日のヒット曲", ignoreCase = true) ->
            stringResource(Res.string.shelf_hits_today)
        trimmed.equals("Artists on the rise", ignoreCase = true) ||
            trimmed.equals("Nghệ sĩ đang lên", ignoreCase = true) ->
            stringResource(Res.string.shelf_artists_on_the_rise)
        trimmed.equals("Concerts", ignoreCase = true) ||
            trimmed.equals("Buổi hòa nhạc", ignoreCase = true) ||
            trimmed.equals("コンサート", ignoreCase = true) ->
            stringResource(Res.string.shelf_concerts)
        trimmed.startsWith("Shorts", ignoreCase = true) ||
            trimmed.equals("Shorts nổi bật", ignoreCase = true) ||
            trimmed.equals("ショート", ignoreCase = true) ->
            stringResource(Res.string.shelf_shorts)
        trimmed.equals("Trending", ignoreCase = true) ||
            trimmed.equals("Thịnh hành", ignoreCase = true) ||
            trimmed.equals("急上昇", ignoreCase = true) ->
            stringResource(Res.string.shelf_trending)
        else -> title
    }
}
@Composable
internal fun localizeShelfSubtitle(subtitle: String): String {
    val trimmed = subtitle.trim()
    return when {
        trimmed.equals("TOP TUNES RIGHT NOW", ignoreCase = true) ||
            trimmed.equals("Top tunes right now", ignoreCase = true) ||
            trimmed.equals("Giai điệu hàng đầu hiện nay", ignoreCase = true) ||
            trimmed.equals("注目の曲", ignoreCase = true) ->
            stringResource(Res.string.shelf_top_tunes_right_now)
        trimmed.equals("From the community", ignoreCase = true) ||
            trimmed.equals("Từ cộng đồng", ignoreCase = true) ||
            trimmed.equals("コミュニティより", ignoreCase = true) ->
            stringResource(Res.string.shelf_from_the_community)
        trimmed.equals("YouTube Charts", ignoreCase = true) ||
            trimmed.equals("Bảng xếp hạng YouTube", ignoreCase = true) ||
            trimmed.equals("YouTube チャート", ignoreCase = true) ->
            stringResource(Res.string.shelf_youtube_charts)
        else -> subtitle
    }
}

@Composable
internal fun localizeCardSubtitle(subtitle: String): String {
    if (subtitle.isBlank()) return subtitle
    val delimiter = " • "
    val parts = subtitle.split(delimiter)
    val songLabel = stringResource(Res.string.shelf_song_item)
    val singleLabel = stringResource(Res.string.shelf_single)
    val chartLabel = stringResource(Res.string.shelf_chart)
    val playlistLabel = stringResource(Res.string.playlist)
    val localizedParts = parts.map { part ->
        val trimmed = part.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        when {
            trimmed.equals("Song", ignoreCase = true) || trimmed.equals("Titre", ignoreCase = true) ||
                trimmed.equals("Bài hát", ignoreCase = true) || trimmed.equals("曲", ignoreCase = true) -> songLabel
            trimmed.equals("Single", ignoreCase = true) || trimmed.equals("Đĩa đơn", ignoreCase = true) ||
                trimmed.equals("シングル", ignoreCase = true) -> singleLabel
            trimmed.equals("Chart", ignoreCase = true) || trimmed.equals("Bảng xếp hạng", ignoreCase = true) ||
                trimmed.equals("チャート", ignoreCase = true) -> chartLabel
            trimmed.equals("Playlist", ignoreCase = true) || trimmed.equals("Danh sách phát", ignoreCase = true) ||
                trimmed.equals("再生リスト", ignoreCase = true) -> playlistLabel
            lower.endsWith(" views") || lower.endsWith(" view") || lower.endsWith(" lượt xem") ||
                lower.endsWith(" 回視聴") || lower.endsWith("回視聴") -> {
                val count = trimmed.substringBeforeLast(' ', "").trim()
                if (count.any { it.isDigit() }) stringResource(Res.string.card_views_format, count) else part
            }
            lower.endsWith(" plays") || lower.endsWith(" play") || lower.endsWith(" lượt phát") ||
                lower.endsWith(" 回再生") || lower.endsWith("回再生") -> {
                val count = trimmed.substringBeforeLast(' ', "").trim()
                if (count.any { it.isDigit() }) stringResource(Res.string.card_plays_format, count) else part
            }
            lower.endsWith(" songs") || lower.endsWith(" song") || lower.endsWith(" bài hát") ||
                lower.endsWith(" 曲") || lower.endsWith("曲") -> {
                val count = trimmed.substringBeforeLast(' ', "").trim()
                if (count.any { it.isDigit() }) stringResource(Res.string.card_songs_format, count) else part
            }
            else -> part
        }
    }
    return localizedParts.joinToString(delimiter)
}

/**
 * [leadingCard] rides at the head of the row, ahead of the content — the
 * Library tab's "New playlist" tile, which belongs among the playlists rather
 * than in a bar somewhere above them. [onItemLongPress] opens the album /
 * playlist menu, and is null only where a card points at something with no
 * track list behind it to act on.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Shelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)? = null,
    leadingCard: (@Composable () -> Unit)? = null,
    currentSong: Song? = null,
    isPlaying: Boolean = false,
    largeHeader: Boolean = false,
) {
    Column(Modifier.padding(bottom = if ((LocalHomeDisplay.current and 1) != 0) MidnightTokens.compactShelfSpacing else MidnightTokens.shelfSpacing)) {
        SectionHeader(shelf.title, shelf.subtitle, large = largeHeader)
        val isCurrentItem = remember(shelf.items, currentSong) { shelf.items.playingItemMatcher(currentSong) }
        val cardKeys = remember(shelf.items) { shelfCardKeys(shelf.items) }
        val compactArt = (LocalHomeDisplay.current and 2) != 0
        val artScale = when {
            compactArt -> .82f
            largeHeader -> 1.06f
            else -> 1f
        }
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(if (compactArt) 10.dp else 14.dp),
        ) {
            leadingCard?.let { card -> item(key = "leading") { card() } }
            items(
                count = shelf.items.size,
                key = { cardKeys[it] },
                contentType = { shelf.layout },
            ) { index ->
                val item = shelf.items[index]
                val isCurrent = isCurrentItem(item)
                if (shelf.layout == ShelfLayout.VIDEO) {
                    VideoShelfCard(
                        modifier = Modifier.width(VIDEO_CARD_WIDTH * artScale),
                        item = item,
                        onClick = { onItemClick(item) },
                        onLongPress = onItemLongPress?.let { { it(item) } },
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && isPlaying,
                    )
                } else {
                    ShelfCard(
                        item = item,
                        modifier = Modifier.width(SHELF_CARD_WIDTH * artScale),
                        onClick = { onItemClick(item) },
                        onLongPress = onItemLongPress?.let { { it(item) } },
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && isPlaying,
                    )
                }
            }
        }
    }
}

/**
 * A music video, as the web player lays one out: the thumbnail at its own
 * 16:9 rather than cropped into a square, the title and credit under it. About
 * as tall as the square cards, so a video shelf sits in the feed's rhythm.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoShelfCard(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier.width(VIDEO_CARD_WIDTH),
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    titleColor: Color = MaterialTheme.colorScheme.onBackground,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    placeholderColor: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val artShape = if (tokens.isBrutalist || tokens.isMaterialYou) tokens.artworkShape else RoundedCornerShape(MidnightTokens.artworkRadius)
    Column(
        modifier = modifier
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(VIDEO_ASPECT)
                .let { mod ->
                    if (tokens.isBrutalist) {
                        mod.brutalistHardShadow(tokens.hardShadowOffset, tokens.shadowColor(MaterialTheme.colorScheme.background), tokens.artworkRadius)
                    } else mod
                }
                .clip(artShape)
                .then(
                    if (tokens.isBrutalist) Modifier.border(tokens.borderWidth, MaterialTheme.colorScheme.outline, artShape)
                    else Modifier.thumbnailBorder(artShape),
                )
                .background(placeholderColor),
        ) {
            AsyncImage(
                // Video stills are not resizable googleusercontent art; the
                // largest the row listed is already about card size.
                model = item.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = localizeCardSubtitle(item.subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = subtitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A music video's frame, or a square one when the listener asked for that — see [VideoThumbnails]. */
val VIDEO_ASPECT: Float get() = if (VideoThumbnails.square) 1f else 16f / 9f

/** Wide enough that a 16:9 card stands about as tall as a square [SHELF_CARD_WIDTH] one. */
val VIDEO_CARD_WIDTH: Dp get() = if (VideoThumbnails.square) SHELF_CARD_WIDTH else 248.dp

/**
 * A card that isn't a thing yet — the dashed "New playlist" tile at the head
 * of the Library's playlist row, sized to sit in line with the covers beside
 * it rather than as a button bolted above them.
 */
@Composable
internal fun NewShelfCard(
    icon: ImageVector,
    label: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(SHELF_CARD_WIDTH),
    /** A full-colour mark drawn in place of [icon], for a card that stands for a brand. */
    logo: DrawableResource? = null,
) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val cardRadius = if (tokens.isBrutalist || tokens.isMaterialYou) tokens.artworkRadius else MidnightTokens.artworkRadius
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val dashedStrokeColor = if (tokens.isBrutalist) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
    Column(
        modifier = modifier
            .pressScale(interaction, targetScale = .975f)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(cardRadius))
                .background(if (tokens.isBrutalist) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow)
                .drawBehind {
                    val radiusPx = cardRadius.toPx()
                    val strokePx = (if (tokens.isBrutalist) tokens.borderWidth else 1.25.dp).toPx()
                    val inset = strokePx / 2f
                    drawRoundRect(
                        color = dashedStrokeColor,
                        topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                        size = androidx.compose.ui.geometry.Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radiusPx - inset, radiusPx - inset),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = strokePx,
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                                floatArrayOf(6.dp.toPx(), 4.dp.toPx()),
                                0f,
                            ),
                        ),
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            if (logo != null) {
                // The mark is a disc with the bars cut out, so tinting it
                // leaves the bars clear: white on dark, black on light.
                Icon(
                    painter = painterResource(logo),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(44.dp),
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * A device-folder card: mesh gradient in the folder's colours with its glyph
 * on top. One composable for local music, WebDAV and SMB rather than three
 * copies of the same box.
 */
@Composable
private fun ServiceCard(colors: List<Color>, trackKey: String, icon: ImageVector) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val scheme = MaterialTheme.colorScheme
    val reduced by AppUi.reduceMotion.collectAsStateWithLifecycle()
    val reduceBlur by moe.susil.sonora.ui.player.PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val artShape = if (tokens.isBrutalist || tokens.isMaterialYou) tokens.artworkShape else RoundedCornerShape(MidnightTokens.artworkRadius)
    val palette = remember(colors) { MeshPalette(colors) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .let { mod ->
                if (tokens.isBrutalist) {
                    mod.brutalistHardShadow(tokens.hardShadowOffset, tokens.shadowColor(scheme.background), tokens.artworkRadius)
                } else mod
            }
            .clip(artShape)
            .then(
                when {
                    tokens.isBrutalist -> Modifier
                        .background(colors.first())
                        .border(tokens.borderWidth, scheme.outline, artShape)
                    reduceBlur -> Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(colors))
                    else -> Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!reduceBlur && !tokens.disableBlur) {
            MeshGradientBackground(
                palette = palette,
                trackKey = trackKey,
                continuous = !reduced,
                blurRadius = 24.dp,
            )
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(40.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfCard(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier.width(SHELF_CARD_WIDTH),
    /** Set on a Library playlist card that's in [AppSettings.pinnedPlaylists][moe.susil.sonora.data.settings.AppSettings.pinnedPlaylists]. */
    isPinned: Boolean = false,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val scheme = MaterialTheme.colorScheme
    val artShape = if (tokens.isBrutalist || tokens.isMaterialYou) tokens.artworkShape else RoundedCornerShape(MidnightTokens.artworkRadius)
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    // A release can appear on several shelves. Pair only the tapped copy.
    val coverSource = rememberSaveable { java.util.UUID.randomUUID().toString() }
    val coverId = item.browseId?.takeIf { item.videoId == null && !item.thumbnailUrl.isNullOrBlank() }
    val openCover = rememberCoverTap(coverId, coverSource, onClick)
    Column(
        modifier = modifier
            .pressScale(interaction, targetScale = .975f)
            .longPressMenuClickable(
                onClick = openCover,
                onLongClick = onLongPress,
                interactionSource = interaction,
            )
            .contextClick(onLongPress),
    ) {
        when (item.browseId) {
            "local:downloads" -> {
                val colors = remember { listOf(Color(0xFF1E3C72), Color(0xFF2A5298)) }
                ServiceCard(
                    colors = colors,
                    trackKey = "local:downloads",
                    icon = SonoraIcons.Download,
                )
            }
            "local:all" -> ServiceCard(
                colors = listOf(Color(0xFF134E5E), Color(0xFF71B280)),
                trackKey = "local:all",
                icon = SonoraIcons.Library,
            )
            "local:cache" -> ServiceCard(
                colors = listOf(Color(0xFF42275A), Color(0xFF734B6D)),
                trackKey = "local:cache",
                icon = Icons.Rounded.Cached,
            )
            "local:webdav" -> ServiceCard(
                colors = listOf(Color(0xFF3A1C71), Color(0xFFD76D77)),
                trackKey = "local:webdav",
                icon = Icons.Rounded.Folder,
            )
            "local:smb" -> ServiceCard(
                colors = listOf(Color(0xFF0F2027), Color(0xFF2C5364)),
                trackKey = "local:smb",
                icon = Icons.Rounded.Storage,
            )
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .releaseCover(coverId, coverSource)
                        .let { mod ->
                            if (tokens.isBrutalist) {
                                mod.brutalistHardShadow(tokens.hardShadowOffset, tokens.shadowColor(scheme.background), tokens.artworkRadius)
                            } else mod
                        }
                        .clip(artShape)
                        .then(
                            if (tokens.isBrutalist) Modifier.border(tokens.borderWidth, scheme.outline, artShape)
                            else Modifier.thumbnailBorder(artShape),
                        )
                        .background(scheme.surfaceVariant),
                ) {
                    AsyncImage(
                        model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isPinned) {
                Icon(
                    imageVector = SonoraIcons.Pin,
                    contentDescription = stringResource(Res.string.pinned),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        val displaySubtitle = localizeCardSubtitle(item.subtitle)
        Text(
            text = displaySubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
