package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.theme.LocalNocturne
import moe.susil.sonora.ui.theme.Nocturne


import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import moe.susil.sonora.ui.theme.MidnightTokens
import moe.susil.sonora.ui.components.trackArtSize
import android.os.Build
import moe.susil.sonora.R

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.platform.LocalContext
import moe.susil.sonora.data.model.isUnresolvedSpotify
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import moe.susil.sonora.ui.components.liquidGlassRim
import moe.susil.sonora.ui.components.continuous
import moe.susil.sonora.ui.components.FadingText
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import moe.susil.sonora.data.model.LibraryState
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.theme.brutalistHardShadow
import moe.susil.sonora.ui.theme.brutalistKeycap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.transformations
import androidx.compose.runtime.mutableIntStateOf
import java.util.IdentityHashMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import moe.susil.sonora.data.LocalGroups
import moe.susil.sonora.data.OfflinePlaylists
import moe.susil.sonora.data.matchesSearch
import moe.susil.sonora.data.sortedForLibrary
import moe.susil.sonora.data.useTrackTags
import moe.susil.sonora.ui.components.CoverPlaceholder
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.data.canvas.AppleArtistArt
import moe.susil.sonora.data.DebugLog as Log
import moe.susil.sonora.data.canvas.AppleArtistArtRepository
import moe.susil.sonora.data.canvas.appleCatalogue
import moe.susil.sonora.data.canvas.ArtistSignature
import moe.susil.sonora.data.canvas.ArtistSignatureRepository
import moe.susil.sonora.data.canvas.SignatureInkTransformation
import moe.susil.sonora.data.canvas.keyColors
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import moe.susil.sonora.data.canvas.CanvasArtwork
import moe.susil.sonora.data.canvas.CanvasSource
import moe.susil.sonora.data.canvas.CanvasRepository
import moe.susil.sonora.data.model.BrowseType
import moe.susil.sonora.data.model.DetailPage
import moe.susil.sonora.data.model.CARD_ART_PX
import moe.susil.sonora.data.model.HEADER_ART_PX
import moe.susil.sonora.data.model.ROW_ART_PX
import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.ShelfItem
import moe.susil.sonora.data.settings.SongSort
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.SubscriptionState
import moe.susil.sonora.data.model.UiState
import moe.susil.sonora.data.model.artworkAt
import moe.susil.sonora.data.model.durationMillis
import moe.susil.sonora.data.model.playingRowMatcher
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.ui.components.DownloadedBadge
import moe.susil.sonora.ui.components.ExplicitSongTitle
import moe.susil.sonora.ui.components.LIBRARY_GRID_SPACING
import moe.susil.sonora.ui.components.MessageState
import moe.susil.sonora.ui.components.PAGE_GUTTER
import moe.susil.sonora.ui.components.NUMBERED_ROW_DIVIDER_INSET
import moe.susil.sonora.ui.components.RowMoreButton
import moe.susil.sonora.ui.components.ROW_DIVIDER_INSET
import moe.susil.sonora.ui.components.SHELF_CARD_WIDTH
import moe.susil.sonora.ui.components.SongRow
import moe.susil.sonora.ui.components.SearchPlayingBars
import moe.susil.sonora.ui.components.libraryGrid
import moe.susil.sonora.ui.components.lightweightLiquidGlass
import moe.susil.sonora.ui.components.thumbnailBorder
import moe.susil.sonora.ui.components.detailSkeleton
import moe.susil.sonora.ui.components.topBarContentPadding
import moe.susil.sonora.ui.components.trackColumnWidth
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.icons.SonoraIcons
import moe.susil.sonora.ui.graphics.FADE_CURVE_STOPS
import moe.susil.sonora.ui.graphics.smootherStep
import moe.susil.sonora.ui.player.CanvasArtworkPlayer
import moe.susil.sonora.ui.theme.ArtworkPalette
import moe.susil.sonora.ui.theme.rememberArtworkPalette
import kotlin.math.roundToInt
import java.util.Locale

private const val MAX_ARTIST_SONGS = 20
private const val SONGS_PER_COLUMN = 4
private const val ARTIST_ROW_MAX_ITEMS = 5

/** The artist photo, very slightly taller than it is wide. */
private const val ARTIST_PHOTO_RATIO = 0.95f

/** The framed sleeve on a release page, as a fraction of the page width. */
private const val SLEEVE_FRACTION = 0.76f

/** ...and of its height, so a landscape window still shows the title under it. */
private const val SLEEVE_MAX_HEIGHT = 0.5f

private val SLEEVE_SHAPE = RoundedCornerShape(MidnightTokens.artworkRadius)
private val SLEEVE_SHADOW = 18.dp

/**
 * The tallest a full-bleed sleeve may be, as a fraction of the page's height.
 * A square the page's width that would stand taller than this — a landscape
 * window, a wide tablet — keeps the framed sleeve, so the title is never
 * pushed off the bottom of the screen.
 */
private const val FULL_BLEED_MAX_HEIGHT = 0.62f

/** How much of a full-bleed sleeve's foot dissolves into the page — the player's banner's share. */
private const val FULL_BLEED_FADE_FRACTION = 0.42f

/** How far the title rides up into that dissolve, where the sleeve has all but gone. */
private val FULL_BLEED_TITLE_OVERLAP = 44.dp

/** Shuffle and Add to Library either side of the release page's Play pill. */
private val RELEASE_SIDE_BUTTON = 50.dp
private val RELEASE_ACTION_GAP = 10.dp

/** Past this the Play pill stops growing, so a tablet doesn't get a bar. */
private val RELEASE_ACTIONS_MAX_WIDTH = 420.dp
private val PILL_SHAPE = RoundedCornerShape(MidnightTokens.fieldRadius)

/**
 * Where the search field sits once it is open — directly under the header,
 * which is item zero. The one place that has to know, so that opening the
 * search can carry the page up to it.
 */
private const val SEARCH_ITEM_INDEX = 1

/** The inset the header text and the action pills share. */
private val HEADER_GUTTER = PAGE_GUTTER + 8.dp

/** Extra breathing room for the editorial copy on album and artist pages. */
private val ABOUT_GUTTER = PAGE_GUTTER + 6.dp

/** The artist bio and everything below it: the page edge every page shares. */
private val ARTIST_CONTENT_GUTTER = PAGE_GUTTER

/**
 * How far past the foot of the artist photo the name is allowed to hang.
 *
 * Sat flush to the bottom of the picture it lands wherever the picture happens
 * to be busy, and on a photo with anything going on down there the name reads
 * as part of it rather than as a caption to it. Dropped clear, it sits on the
 * blurred colour instead, which has nothing in it to compete.
 */
private val HEADER_DROP = 44.dp

/** How far the artist name/logo and everything under it sit above the usual [HEADER_DROP]. */
private val ARTIST_HEADER_LIFT = 64.dp

/** The artist action row: a large Play flanked by two smaller glass circles. */
private val ARTIST_PLAY_BUTTON = 70.dp

/** A larger share of a smaller circle than the release headers' 0.44. */
private const val ARTIST_PLAY_ICON_SCALE = 0.56f
private val ARTIST_SIDE_BUTTON = 52.dp
private val ARTIST_ACTION_GAP = 24.dp

/** The title logo's widest share of the page, and tallest share of the photo. */
private const val ARTIST_LOGO_WIDTH = 0.82f

/** The signature closing the About section. */
private val ABOUT_LOGO_HEIGHT = 56.dp

/** A signature is drawn at this share of a title logo's size. */
private const val SIGNATURE_SCALE = 0.7f
private const val ARTIST_LOGO_MAX_HEIGHT = 0.30f

private const val LOGO_RETRIES = 2
private const val LOGO_RETRY_DELAY_MS = 800L

/** Vector signatures decode at this width so small files stay crisp laid out large. */
private const val SVG_DECODE_WIDTH = 1600

private val CREDIT_SEPARATOR = Regex(""",\s|\s&\s|\s(?:x|and|feat\.?|ft\.?|with)\s""", RegexOption.IGNORE_CASE)

/** Whether this reads as several artists credited together rather than one name. */
private fun String.looksLikeCredit() = CREDIT_SEPARATOR.containsMatchIn(this)

/**
 * Album / artist / playlist page. Rendered inside the main content area
 * rather than as a sheet, so the tab bar and mini player stay visible.
 *
 * The page paints itself in the artwork's own colours — one solid tint behind
 * everything, secondary text in a lighter shade of the same hue, and an accent
 * taken off the sleeve for whatever is playing. See [rememberArtworkPalette]
 * for how those are derived and kept legible.
 *
 * A release is one layer: the list, sleeve and all, on a flat colour. An
 * artist page adds [PageBackground] under it — the photograph, dissolving into
 * the tint — since that picture runs edge to edge up under the bar. Nothing in
 * either is re-blurred while the page scrolls.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun DetailScreen(
    collaborationCard: (@Composable () -> Unit)? = null,
    page: DetailPage,
    currentSong: Song?,
    isPlaying: Boolean,
    onSongClick: (List<Song>, Int) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onSongSwipe: (Song) -> Unit,
    onShuffle: (List<Song>) -> Unit,
    /** The Play button: the songs from the top, in order. */
    onPlay: (List<Song>) -> Unit,
    onSectionItemClick: (ShelfItem) -> Unit,
    onArtistClick: (String, String) -> Unit,
    onAddSuggested: (Song, (Boolean) -> Unit) -> Unit,
    onRetry: () -> Unit,
    onRefreshSuggestions: ((Boolean) -> Unit) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    activeShelf: HomeShelf? = null,
    onActiveShelfChange: (HomeShelf?) -> Unit = {},
    /**
     * Holding one of the album cards on an artist page — the same menu the
     * shelves on every other tab open, so a release can be queued from
     * wherever it is seen rather than only from its own page.
     */
    onSectionItemLongPress: ((ShelfItem) -> Unit)? = null,
    /**
     * Whether the filter box is open under the header. Owned by the caller
     * because the control that opens it sits in the top bar, beside the sort
     * and overflow buttons, not on this page.
     */
    searching: Boolean = false,
    onSearchingChange: (Boolean) -> Unit = {},
    /**
     * Toggles whether this release is saved to the account's library.
     * Remote releases show a disabled button when the callback or library state is absent.
     */
    onToggleLibrary: (() -> Unit)? = null,
    /**
     * Subscribes to this artist's channel, or unsubscribes —
     * [DetailPage.subscription] says which way round. The artist page's answer
     * to [onToggleLibrary], and null in the same circumstances: a guest, or a
     * page whose header never offered the button.
     */
    onToggleSubscription: (() -> Unit)? = null,
    /** Library state of releases shown as cards on this page, by browse id. */
    releaseLibrary: Map<String, LibraryState> = emptyMap(),
    onLoadReleaseLibrary: ((String) -> Unit)? = null,
    /** Null where saving isn't offered — a guest. */
    onToggleReleaseLibrary: ((String) -> Unit)? = null,
    /**
     * How the track list is ordered — the release's own running order by
     * default, or alphabetical. Owned by the caller rather than this page
     * because the control for it lives in the top bar, alongside the account
     * photo, not in this header.
     */
    songSort: SongSort = SongSort.DEFAULT,
    /**
     * Set when this page is a device folder — Downloads, Local Music and the
     * like. The header is the same as any playlist's; under it, instead of one
     * running order, come the folder's Songs / Artists / Albums tabs. See
     * [LocalFolder].
     */
    folder: LocalFolder? = null,
    /**
     * Set while this playlist's songs are being rearranged: drawn in place of
     * the track list, over the same page colour, and handed the page's
     * [ArtworkPalette] so it reads as this page rather than a sheet over it.
     */
    reorder: (@Composable (ArtworkPalette) -> Unit)? = null,
    onSongOccurrenceLongPress: ((Song, Int, List<Song>) -> Unit)? = null,
) {
    val rawSongs = (page.songs as? UiState.Success)?.data.orEmpty()
    // A folder keeps its own sort — the one its top bar menu sets — rather
    // than the per-page one a release takes.
    val folderSort = folder?.sort
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("release_controls", android.content.Context.MODE_PRIVATE) }
    val id = page.browseId
    val customArt = remember(prefs, id) { prefs.getString("art:$id", null) }
    val artPage = remember(page, customArt) { customArt?.let { page.copy(thumbnailUrl = it) } ?: page }
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val songs = remember(rawSongs, songSort, folderSort) {
        if (folderSort != null) rawSongs.sortedForLibrary(folderSort) else rawSongs.sortedForDetail(songSort)
    }
    // What a numbered row shows regardless of [songSort] — an album's track
    // numbers are the sleeve's own and must not relabel themselves to match
    // wherever a sort put the row. An album grouped off a device's files
    // numbers from its tags where they say, since a release with a track
    // missing must not renumber the rest.
    val originalTrackNumbers = remember(rawSongs) {
        val byTag = rawSongs.useTrackTags()
        rawSongs.mapIndexed { i, song -> (if (byTag) song.trackNumber else null) ?: (i + 1) }
    }
    val isArtist = page.type == BrowseType.ARTIST
    val isPlaylist = page.type == BrowseType.PLAYLIST &&
        folder == null && deviceFolderIcon(page.browseId) == null &&
        !LocalGroups.isDirectory(page.browseId) && !LocalGroups.isArtist(page.browseId)
    val disableArtistVideo by AppSettings.disableArtistVideo.collectAsStateWithLifecycle()
    // Whether the top release card's album is already saved isn't on the shelf
    // item; it is read off the album once, as soon as the card is known.
    val topReleaseId = if (isArtist) page.sections.topRelease()?.browseId else null
    LaunchedEffect(topReleaseId) { topReleaseId?.let { onLoadReleaseLibrary?.invoke(it) } }
    // Apple Music's hero photo and title logo for this artist, found by name and
    // confirmed by a shared title in both catalogues — so it waits for the
    // page's songs. Null until (and unless) it arrives; the YouTube header
    // stands in meanwhile.
    var appleArt by remember(page.browseId) {
        mutableStateOf(if (isArtist) AppleArtistArtRepository.cached(page.browseId) else null)
    }
    val songsLoading = page.songs is UiState.Loading
    LaunchedEffect(page.browseId, page.title, songsLoading) {
        if (isArtist && !songsLoading) {
            appleArt = AppleArtistArtRepository.artFor(page.browseId, page.title) { page.appleCatalogue() } ?: appleArt
        }
    }
    // Secondary provider: handwritten signature from the user's own
    // artist-signature API. Drawn only when Apple has no title logo.
    val signatureEnabled by AppSettings.signatureApiEnabled.collectAsStateWithLifecycle()
    val signatureBaseUrl by AppSettings.signatureApiUrl.collectAsStateWithLifecycle()
    val signatureUpdates by ArtistSignatureRepository.updates.collectAsStateWithLifecycle()
    var signature by remember(page.browseId) { mutableStateOf<ArtistSignature?>(null) }
    // Opened from a track, the title is the whole credit ("A, B & C") until the
    // page loads and swaps in the one artist's name. Searching a credit finds
    // nobody, so a title that reads as several artists waits for that swap; any
    // other name starts the moment the page opens.
    val nameSettled = !page.title.looksLikeCredit() || page.songs !is UiState.Loading
    LaunchedEffect(page.browseId, page.title, nameSettled, signatureEnabled, signatureBaseUrl, signatureUpdates) {
        if (!isArtist || !nameSettled) return@LaunchedEffect
        val base = ArtistSignatureRepository.effectiveBaseUrl(signatureEnabled, signatureBaseUrl)
        if (base == null) {
            signature = null
            return@LaunchedEffect
        }
        // Bounded retries with backoff: a sleeping self-hosted API needs
        // ~30-60s to wake (Render free tier), and a single miss here would
        // otherwise stand until the page is reopened. Genuine misses aren't
        // cached, so retrying is cheap. Covers roughly a full wake cycle.
        val backoff = listOf(0L, 5_000L, 15_000L, 30_000L)
        for (wait in backoff) {
            if (wait > 0) delay(wait)
            signature = ArtistSignatureRepository.cached(page.title, base)
                ?: ArtistSignatureRepository.signatureFor(page.title, base)
                ?: signature
            if (signature != null) return@LaunchedEffect
        }
    }
    val palette = rememberArtworkPalette(
        imageUrl = appleArt?.heroUrl ?: artPage.thumbnailUrl,
        keyColors = if (disableArtistVideo) appleArt?.stillKeyColors else appleArt?.keyColors(),
    )

    // Narrowing the running order in place — the release equivalent of the
    // filter box on the Local Music tab, and the one thing a long track list
    // needs that scrolling can't give it. [searching] says whether it is open;
    // the text itself is the page's, and goes when the box does: a filter left
    // on an album that was closed and reopened would be a page that appears to
    // have lost most of its tracks.
    var query by rememberSaveable(page.browseId) { mutableStateOf("") }
    // Whether the field still owes the keyboard an appearance. Held here rather
    // than in the field, which is a row in a lazy list: scrolled out of sight it
    // is disposed, and a field that asks for focus every time it is composed
    // would throw the keyboard back up each time it scrolled into view.
    var focusSearch by remember(page.browseId) { mutableStateOf(false) }
    var showAllArtistSongs by rememberSaveable(page.browseId) { mutableStateOf(false) }
    val closeSearch = { onSearchingChange(false) }
    // Back closes the search first — this handler is registered after the one
    // that pops the page, so it is the one that answers while it's enabled.
    BackHandler(enabled = searching) { closeSearch() }

    // Each surviving row still knows where it sat in the full running order, so
    // an album's track numbers stay the album's rather than becoming positions
    // in the filtered list.
    val originalPositions = remember(rawSongs, songs) {
        if (!isArtist) releasePositions(rawSongs, songs) else songs.indices.toList()
    }
    val matches = remember(songs, query) { songs.matching(query) }
    val queue = remember(matches) { matches.map { it.value } }
    // Match once per list/track change, not once for every composed row.
    val queueCurrentRow = remember(queue, currentSong) { playingRowMatcher(queue, currentSong) }
    val artistCurrentRow = remember(rawSongs, currentSong, isArtist) {
        if (isArtist) playingRowMatcher(rawSongs, currentSong) else { _: Song -> false }
    }
    val playable = remember(songs) { songs.filterNot { it.isUnresolvedSpotify } }
    val reset: () -> Unit = {
        query = ""
        closeSearch()
    }
    var dismissed by remember(id) { mutableStateOf(emptySet<String>()) }
    var adding by remember(id) { mutableStateOf(emptySet<String>()) }
    var refreshingSuggestions by remember(id) { mutableStateOf(false) }
    val suggested = remember(page.suggestedSongs, rawSongs, query, dismissed) {
        val known = rawSongs.mapTo(hashSetOf()) { it.videoId }
        page.suggestedSongs.matching(query).map { it.value }.filter {
            it.videoId !in dismissed && known.add(it.videoId)
        }
    }
    val suggestedCurrentRow = remember(suggested, currentSong) { playingRowMatcher(suggested, currentSong) }
    val folderState = folder?.state
    val folderGroups = if (folder != null && folderState != null) {
        rememberLocalFolderGroups(page.browseId, folder, folderState.tab, rawSongs, query)
    } else {
        emptyList()
    }
    BackHandler(enabled = folderState?.selecting == true) { folderState?.clear() }

    // What marks a row as already downloaded, tinted from the sleeve like the
    // rest of the page. Null on any page that is itself a reading of this
    // device — the Downloads folder, one downloaded playlist — where every row
    // qualifies and the badge would be decoration rather than information.
    val downloadedTint = palette.accent.takeUnless { page.browseId.startsWith("local:") }

    // Animated cover art on the header, the same feature the player has.
    // Albums only: a playlist's artwork is a collage and an artist page's is a
    // photograph, and neither is something a label publishes a canvas for.
    val canvasEnabled by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val detailCanvasEnabled = canvasEnabled && !lightweightMotion && !reduced
    val fullBleedArtwork by AppSettings.fullBleedDetailArtwork.collectAsStateWithLifecycle()
    val prioritizeSpotifyCanvas by AppSettings.effectivePrioritizeSpotifyCanvas.collectAsStateWithLifecycle()
    val disableSpotifyCanvas by AppSettings.disableSpotifyCanvas.collectAsStateWithLifecycle()
    // The credit line the header shows is the artist as far as the catalogue
    // services are concerned. A browse card's subtitle sometimes omits it, in
    // which case the tracks themselves know who it is.
    val credit = page.headerLines(songs.size).first.ifBlank { songs.firstOrNull()?.artist.orEmpty() }
    var canvas by remember(page.browseId) { mutableStateOf<CanvasArtwork?>(null) }
    LaunchedEffect(page.browseId, page.title, credit, detailCanvasEnabled, prioritizeSpotifyCanvas, disableSpotifyCanvas) {
        // An artist's clip is set below, by the lookup that finds it.
        if (isArtist) return@LaunchedEffect
        if (!detailCanvasEnabled || page.type != BrowseType.ALBUM) {
            canvas = null
            return@LaunchedEffect
        }
        // As on the player: the credit fills in once the tracks load, so this
        // can run twice. Keep a clip that is already playing if the second
        // pass comes back empty.
        if (disableSpotifyCanvas && canvas?.source == CanvasSource.SPOTIFY) canvas = null
        canvas = CanvasRepository.canvasForAlbum(page.title, credit) ?: canvas
    }
    // An artist's clip comes with the same Apple lookup as its photograph.
    val artistVideo = if (disableArtistVideo) null else appleArt?.videoUrl
    LaunchedEffect(artistVideo, detailCanvasEnabled, disableArtistVideo) {
        if (isArtist) canvas = artistVideo?.takeIf { detailCanvasEnabled && !disableArtistVideo }?.let { CanvasArtwork(url = it) }
    }
    val visibleCanvas = canvas?.takeIf { detailCanvasEnabled && (!disableSpotifyCanvas || it.source != CanvasSource.SPOTIFY) }

    // Opening the search carries the page up to it, so the field lands just
    // clear of the frosted bar with the tracks under it rather than at the foot
    // of a screen still filled with artwork. Done as an effect rather than in
    // the tap, so the row it scrolls to is already in the list by the time it
    // runs.
    val searchStop = with(LocalDensity.current) { topBarContentPadding().roundToPx() }
    LaunchedEffect(searching) {
        if (searching) {
            focusSearch = true
            if (reduced || lightweightMotion) listState.scrollToItem(SEARCH_ITEM_INDEX, -searchStop)
            else listState.animateScrollToItem(SEARCH_ITEM_INDEX, -searchStop)
        } else {
            query = ""
        }
    }

    AnimatedContent(
        targetState = activeShelf,
        transitionSpec = {
            if (reduced || lightweightMotion) {
                androidx.compose.animation.EnterTransition.None togetherWith
                    androidx.compose.animation.ExitTransition.None
            } else {
                fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(120))
            }
        },
        label = "artist_shelf_transition",
        modifier = modifier.fillMaxSize(),
    ) { targetShelf ->
        if (targetShelf == null) {
            // An artist's photograph dissolves into [ArtworkPalette.wash]; a
            // release's sleeve sits framed on one flat colour with nothing to
            // dissolve, so it takes the same [ArtworkPalette.background] the
            // bars at either end of the screen are already fading into.
            val pageColor = if (isArtist) palette.wash else palette.background
            BoxWithConstraints(Modifier.fillMaxSize().background(pageColor)) {
                // Measured rather than read off the window. The player runs
                // full-screen at every window size, so this page's own width in
                // landscape is the *whole* window. Straight off that width, the ratio hands back
                // a picture taller than the window itself — the artwork and track list
                // end up scrolled out of sight beneath what reads as a blank page.
                // Capping against the window's own height is what keeps the ratio's
                // math honest once the width it's fed is no longer guaranteed to be
                // the narrow one it was written for.
                val artHeight = (maxWidth / ARTIST_PHOTO_RATIO).coerceAtMost(maxHeight * 0.6f)
                val sleeveSize = (maxWidth * SLEEVE_FRACTION).coerceAtMost(maxHeight * SLEEVE_MAX_HEIGHT)
                val fullBleedSleeve = fullBleedArtwork && maxWidth <= maxHeight * FULL_BLEED_MAX_HEIGHT
                // A folder's grid view: the same column count the Library's
                // "Show all" grids reach at this width.
                val gridColumns = libraryGrid(maxWidth - PAGE_GUTTER * 2).columns

                // The artist photo is drawn behind the list rather than in it, so
                // both need to agree on its height without being able to ask each
                // other — see [artHeight]. A release has no such layer: its sleeve
                // is an ordinary item at the top of the list.
                if (isArtist) {
                    PageBackground(
                        page = page,
                        palette = palette,
                        canvas = visibleCanvas,
                        artHeight = artHeight,
                        listState = listState,
                        heroUrl = appleArt?.heroUrl,
                        modifier = Modifier.matchParentSize(),
                    )
                }

                val headerCanvasActive by remember(listState, reduced) {
                    derivedStateOf {
                        !reduced && listState.firstVisibleItemIndex == 0 && !listState.isScrollInProgress
                    }
                }
                if (reorder != null) {
                    reorder(palette)
                } else LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    // The artist photo runs edge-to-edge up under the glass bar;
                    // a release header clears the bar itself, see [ReleaseHeader].
                    contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                ) {
            item(key = "header") {
                if (isArtist) {
                    ArtistHeader(page = page, palette = palette, artHeight = artHeight, appleArt = appleArt, signature = signature, motion = !reduced && !lightweightMotion)
                } else {
                    ReleaseHeader(
                        page = artPage,
                        playingAlbum = remember(songs, currentSong?.videoId, page.type) {
                            page.type == BrowseType.ALBUM && currentSong != null &&
                                songs.any { it.videoId == currentSong.videoId }
                        },
                        canPlay = playable.isNotEmpty(),
                        motion = !reduced && !lightweightMotion,
                        palette = palette,
                        sleeveSize = sleeveSize,
                        fullBleed = fullBleedSleeve,
                        canvas = visibleCanvas,
                        canvasActive = headerCanvasActive,
                        songs = songs,
                        onPlay = { onPlay(playable) },
                        onShuffle = { onShuffle(playable) },
                        // A folder's credit says where its tracks live, not who made them.
                        onArtistClick = onArtistClick.takeIf { folder == null },
                        onToggleLibrary = onToggleLibrary,
                        onDownloadAll = folder?.onDownload?.let { download -> { download(songs) } },
                    )
                }
            }

            if (searching) {
                item(key = "search") {
                    DetailSearchField(
                        query = query,
                        onQueryChange = { query = it },
                        onClose = closeSearch,
                        autoFocus = focusSearch,
                        onFocused = { focusSearch = false },
                        palette = palette,
                    )
                }
            }

            val description = page.description

            if (songs.isNotEmpty() && isArtist) {
                item(key = "actions") {
                    ActionRow(
                        palette = palette,
                        onPlay = { onPlay(songs) },
                        onShuffle = { onShuffle(songs) },
                        subscription = page.subscription?.takeIf { onToggleSubscription != null },
                        onToggleSubscription = onToggleSubscription,
                        bottomSpace = 22.dp,
                        playColor = appleArt?.keyColor?.let { Color(it) },
                    )
                }
            }

            // The first release on the shelves below, pulled out as a card of its own.
            val topRelease = if (isArtist) page.sections.topRelease() else null
            if (topRelease != null) {
                item(key = "top-release") {
                    TopReleaseCard(
                        item = topRelease,
                        palette = palette,
                        onClick = { onSectionItemClick(topRelease) },
                        onLongPress = onSectionItemLongPress?.let { { it(topRelease) } },
                        saved = topRelease.browseId?.let { releaseLibrary[it]?.saved },
                        onToggleSaved = onToggleReleaseLibrary?.let { toggle ->
                            topRelease.browseId?.let { id -> { toggle(id) } }
                        },
                    )
                }
            }

            // Album and artist editorial text use an About section. Playlist
            // descriptions are shown under the playback actions in the header.
            //
            // On an artist page it closes the page, after the shelves, rather
            // than sitting between the action row and the songs.
            // The artist's counts close it, under the text, so a page whose blurb is
            // empty still gets the section for them.
            val hasStats = isArtist &&
                (page.subscriberCountText != null || page.monthlyListenerCount != null)
            // The header holds Apple's logo here, so the ink goes at the foot of the page instead.
            val aboutSignature = if (isArtist && appleArt?.logoUrl != null) signature else null
            val showAbout = (!description.isNullOrBlank() &&
                (page.type == BrowseType.ALBUM || isArtist)) || hasStats || aboutSignature != null
            fun LazyListScope.aboutItem() {
                if (!showAbout) return
                item(key = "about") {
                    // Clear of the last shelf above it.
                    Box(Modifier.padding(top = if (isArtist) 28.dp else 0.dp)) {
                    AboutSection(
                        title = stringResource(
                            if (isArtist) R.string.about_artist else R.string.about_album,
                        ),
                        text = description?.takeIf { it.isNotBlank() },
                        palette = palette,
                        horizontalPadding = if (isArtist) ARTIST_CONTENT_GUTTER else ABOUT_GUTTER,
                        stats = if (hasStats) {
                            {
                                ArtistStatsRow(
                                    subscriberCountText = page.subscriberCountText,
                                    monthlyListenerCount = page.monthlyListenerCount,
                                    palette = palette,
                                )
                            }
                        } else {
                            null
                        },
                        footer = aboutSignature?.let { sig ->
                            {
                                AboutSignature(
                                    signature = sig,
                                    name = page.title,
                                    palette = palette,
                                    horizontalPadding = ARTIST_CONTENT_GUTTER,
                                )
                            }
                        },
                    )
                    }
                }
            }
            if (!isArtist) aboutItem()
            if (isPlaylist && collaborationCard != null) {
                item(key = "collaboration-card") { collaborationCard() }
            }

            when (val state = page.songs) {
                is UiState.Loading -> detailSkeleton(isArtist)
                is UiState.Error -> item { MessageState(state.message, actionLabel = stringResource(R.string.retry), onAction = onRetry) }
                is UiState.Success -> if (folder != null && folderState != null) {
                    localFolderItems(
                        folder = folder,
                        state = folderState,
                        songs = queue,
                        groups = folderGroups,
                        query = query,
                        columns = gridColumns,
                        palette = palette,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        onSongClick = onSongClick,
                        onSongLongPress = onSongLongPress,
                        onSongSwipe = onSongSwipe,
                    )
                } else if (isArtist) {
                    item(key = "artist-top-songs") {
                        val allSongs = state.data
                        val canExpand = allSongs.size > SONGS_PER_COLUMN
                        val isCurrentRow = artistCurrentRow
                        SectionHeading(
                            title = stringResource(R.string.top_songs),
                            palette = palette,
                            onShowAll = if (canExpand) { { showAllArtistSongs = !showAllArtistSongs } } else null,
                            actionLabel = stringResource(
                                if (showAllArtistSongs) R.string.less else R.string.show_all,
                            ),
                            horizontalPadding = ARTIST_CONTENT_GUTTER,
                        )
                        if (!showAllArtistSongs) {
                            val top = remember(allSongs) { allSongs.take(MAX_ARTIST_SONGS) }
                            val columns = remember(top) { top.withIndex().toList().chunked(SONGS_PER_COLUMN) }
                            BoxWithConstraints {
                                val columnWidth = trackColumnWidth(maxWidth)
                                val topSongsState = rememberLazyListState()
                                LazyRow(
                                    state = topSongsState,
                                    contentPadding = PaddingValues(horizontal = ARTIST_CONTENT_GUTTER),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    flingBehavior = rememberSnapFlingBehavior(lazyListState = topSongsState),
                                ) {
                                    items(
                                        items = columns,
                                        key = { col -> "top-col-${col.first().index}-${col.first().value.videoId}" },
                                    ) { column ->
                                        Column(Modifier.width(columnWidth)) {
                                            column.forEach { (position, song) ->
                                                CompactSongRow(
                                                    song = song,
                                                    palette = palette,
                                                    onClick = { onSongClick(top, position) },
                                                    onLongPress = { onSongLongPress(song) },
                                                    downloadedTint = downloadedTint,
                                                    isCurrent = isCurrentRow(song),
                                                    isPlaying = isCurrentRow(song) && isPlaying,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (showAllArtistSongs) {
                        val allSongs = state.data
                        itemsIndexed(
                            items = allSongs,
                            key = { index, song -> "artist-all-${index}-${song.videoId}" },
                            contentType = { _, _ -> "artist-track" },
                        ) { index, song ->
                            val isCurrentRow = artistCurrentRow
                            SongRow(
                                song = song,
                                onClick = { onSongClick(allSongs, index) },
                                onLongPress = { onSongLongPress(song) },
                                onSwipeToQueue = { onSongSwipe(song) },
                                rowBackground = Color.Transparent,
                                subtitleColor = palette.onBackgroundVariant,
                                downloadedTint = downloadedTint,
                                isCurrent = isCurrentRow(song),
                                isPlaying = isCurrentRow(song) && isPlaying,
                                activeTint = palette.accent,
                                searchPlayingStyle = true,
                            )
                        }
                    }
                } else {
                    // Every row on an album carries the same sleeve, which is
                    // already the largest thing on the page — numbers replace
                    // duplicate artwork there.
                    val numbered = page.type == BrowseType.ALBUM
                    if (page.type == BrowseType.ALBUM && state.data.isEmpty()) {
                            item(key = "empty-album") {
                                MessageState(stringResource(R.string.no_tracks_here),
                                    actionLabel = stringResource(R.string.retry), onAction = onRetry)
                            }
                        } else if (isPlaylist && state.data.isEmpty()) {
                        item(key = "empty-playlist") {
                            MessageState(voiceText(VoiceLine.NO_TRACKS_HERE, stringResource(R.string.no_tracks_here)))
                        }
                    } else if (matches.isEmpty() && state.data.isNotEmpty()) {
                        item(key = "no-matches") {
                            MessageState(
                                voiceText(VoiceLine.NOTHING_MATCHES, stringResource(R.string.nothing_matches, query), query),
                                actionLabel = stringResource(R.string.release_reset),
                                onAction = reset,
                            )
                        }
                    }
                    itemsIndexed(
                        items = matches,
                        key = { _, entry -> "${entry.index}_${entry.value.videoId}" },
                        contentType = { _, _ -> if (numbered) "numbered-track" else "release-track" },
                    ) { position, entry ->
                        val isCurrentRow = queueCurrentRow
                        val song = entry.value
                        val isCurrent = isCurrentRow(song)
                        val original = originalPositions[entry.index]
                        SongRow(
                            modifier = if (reduced) Modifier else Modifier.animateItem(),
                            song = if (numbered || song.thumbnailUrl != null || page.thumbnailUrl == null) {
                                song
                            } else {
                                song.copy(thumbnailUrl = page.thumbnailUrl)
                            },
                            onClick = {
                                when {
                                    song.isUnresolvedSpotify -> android.widget.Toast.makeText(context, R.string.release_unavailable, android.widget.Toast.LENGTH_SHORT).show()
                                    else -> onSongClick(queue, position)
                                }
                            },
                            onLongPress = {
                                if (onSongOccurrenceLongPress != null && original in rawSongs.indices) {
                                    onSongOccurrenceLongPress(song, original, rawSongs)
                                } else onSongLongPress(song)
                            },
                            onSwipeToQueue = { onSongSwipe(song) },
                            rowBackground = Color.Transparent,
                            // Track numbers follow the album's original running order.
                            trackNumber = originalTrackNumbers.getOrNull(original).takeIf { numbered },
                            subtitleColor = palette.onBackgroundVariant,
                            downloadedTint = downloadedTint,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            activeTint = palette.accent,
                            searchPlayingStyle = true,
                        )
                        if (position < matches.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(
                                    start = if (numbered) NUMBERED_ROW_DIVIDER_INSET else ROW_DIVIDER_INSET,
                                ),
                                thickness = 0.5.dp,
                                color = palette.divider,
                            )
                        }
                    }
                    if (page.continuation != null && query.isBlank() && folder == null && !isArtist) {
                        item(key = "continuation-loading") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = PAGE_GUTTER, vertical = 14.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.onBackgroundVariant,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.loading_more_tracks),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.onBackgroundVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Tracks YouTube offers to round the playlist out, never folded
            // into the list above — see [DetailPage.suggestedSongs].
            if (page.suggestedSongs.isNotEmpty() && (suggested.isNotEmpty() || query.isBlank())) {
                item(key = "suggested-heading") {
                    SectionHeading(
                        title = stringResource(R.string.suggested),
                        palette = palette,
                        actionLabel = stringResource(R.string.release_refresh),
                        onShowAll = if (!refreshingSuggestions) {
                            {
                                refreshingSuggestions = true
                                onRefreshSuggestions { ok ->
                                    refreshingSuggestions = false
                                    if (ok) dismissed = emptySet()
                                    else android.widget.Toast.makeText(context, R.string.release_failed, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        } else null,
                    )
                }
                itemsIndexed(
                    suggested,
                    key = { _, song -> "suggested-${song.videoId}" },
                    contentType = { _, _ -> "suggested-track" },
                ) { index, song ->
                    val isSuggestedCurrent = suggestedCurrentRow
                    SuggestedSongRow(
                        song = song,
                        palette = palette,
                        onClick = { onSongClick(suggested, index) },
                        onLongPress = { onSongLongPress(song) },
                        adding = song.videoId in adding,
                        onDismiss = { dismissed = dismissed + song.videoId },
                        onAdd = {
                            if (song.videoId !in adding) {
                                adding = adding + song.videoId
                                onAddSuggested(song) { ok ->
                                    adding = adding - song.videoId
                                    if (ok) dismissed = dismissed + song.videoId
                                }
                            }
                        },
                        downloadedTint = downloadedTint,
                        isCurrent = isSuggestedCurrent(song),
                        isPlaying = isSuggestedCurrent(song) && isPlaying,
                    )
                    if (index < suggested.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = ROW_DIVIDER_INSET),
                            thickness = 0.5.dp,
                            color = palette.divider,
                        )
                    }
                }
            }

            // Albums / Singles & EPs carousels (artist pages).
            itemsIndexed(
                items = page.sections,
                key = { index, shelf -> "artist-section-$index-${shelf.title}" },
            ) { _, shelf ->
                val canShowAll = shelf.items.size > ARTIST_ROW_MAX_ITEMS
                val displayItems = remember(shelf.items) {
                    if (canShowAll) shelf.items.take(ARTIST_ROW_MAX_ITEMS) else shelf.items
                }
                Column(Modifier.padding(top = 22.dp)) {
                    SectionHeading(
                        title = shelf.title,
                        palette = palette,
                        onShowAll = if (canShowAll) { { onActiveShelfChange(shelf) } } else null,
                        horizontalPadding = ARTIST_CONTENT_GUTTER,
                    )
                    val carouselState = rememberLazyListState()
                    LazyRow(
                        state = carouselState,
                        contentPadding = PaddingValues(horizontal = ARTIST_CONTENT_GUTTER),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        flingBehavior = rememberSnapFlingBehavior(lazyListState = carouselState),
                    ) {
                        itemsIndexed(
                            items = displayItems,
                            key = { idx, item -> "sec-${item.browseId ?: item.videoId ?: item.title}-$idx" },
                        ) { _, item ->
                            SectionCard(
                                item = item,
                                palette = palette,
                                onClick = { onSectionItemClick(item) },
                                onLongPress = onSectionItemLongPress?.let { { it(item) } },
                                modifier = Modifier.width(if (item.isVideo) VIDEO_CARD_WIDTH else SHELF_CARD_WIDTH),
                            )
                        }
                    }
                }
            }
            if (isArtist) aboutItem()
        }

        if (folder != null && folderState != null && folderState.selecting) {
                    LocalFolderSelectionBar(
                        folder = folder,
                        state = folderState,
                        songs = songs,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = topBarContentPadding(), start = PAGE_GUTTER, end = PAGE_GUTTER),
                    )
                }

    }
} else {
    ArtistShelfGridPage(
        shelf = targetShelf,
        palette = palette,
        onItemClick = onSectionItemClick,
        onItemLongPress = onSectionItemLongPress,
        contentPadding = contentPadding,
    )
}
}
}

/**
 * Artwork, release information and playback actions at the top of a detail page.
 * The artwork is centered above the title, credit, and playback actions.
 */
@Composable
private fun ReleaseHeader(
    playingAlbum: Boolean,
    motion: Boolean,
    canPlay: Boolean,
    page: DetailPage,
    palette: ArtworkPalette,
    sleeveSize: Dp,
    /**
     * Runs the sleeve the page's width off the top of the screen, dissolving
     * into the page colour like the player's banner, in place of the framed
     * one. Everything under it is unchanged.
     */
    fullBleed: Boolean,
    canvas: CanvasArtwork?,
    canvasActive: Boolean = true,
    songs: List<Song>,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onArtistClick: ((String, String) -> Unit)?,
    onToggleLibrary: (() -> Unit)?,
    /** The Cached songs folder's: saves every track on it to Downloads. Null hides it. */
    onDownloadAll: (() -> Unit)? = null,
) {
    val (credit, meta) = page.headerLines(songs.size, songs.playtime())
    // Every row on a release carries the same credit — see [pageCredit] — so
    // the first one speaks for the whole page, the same source the rows'
    // own long-press "Open artist" already reads from.
    val artist = songs.firstOrNull()
    var artFailed by remember(page.thumbnailUrl) { mutableStateOf(false) }
    // A placeholder is a sleeve or it is nothing, as on the player: blown out
    // to the page's width it would only tint the top of the screen.
    val bleed = fullBleed && page.thumbnailUrl != null && !artFailed
    var loaded by remember(page.thumbnailUrl) { mutableStateOf(false) }
    val dock = LocalAlbumDock.current?.takeIf { playingAlbum && loaded && !bleed && !artFailed }
    val position = remember(dock) { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(dock) {
        onDispose { position[0]?.let { dock?.releaseAlbumArt(it) } }
    }
    val sleeveAlpha = animateFloatAsState(
        targetValue = if (loaded) 1f else 0f,
        animationSpec = if (motion && loaded) tween(180) else androidx.compose.animation.core.snap(),
        label = "releaseCover",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Clear of the floating bar, which only a full-bleed sleeve runs under.
            .padding(top = if (bleed) 0.dp else topBarContentPadding(), bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (bleed) {
            Box(
                Modifier
                    .fillMaxWidth()
                    // Laid out shorter than it draws, so the title rides up into
                    // the dissolve rather than starting under a band of page
                    // colour where the sleeve has already gone.
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val height = (placeable.height - FULL_BLEED_TITLE_OVERLAP.roundToPx()).coerceAtLeast(0)
                        layout(placeable.width, height) { placeable.place(0, 0) }
                    }
                    .aspectRatio(1f)
                    .releaseCover(page.browseId),
            ) {
                var canvasCover by remember(canvas) { mutableStateOf(0f) }
                AsyncImage(
                    model = page.thumbnailUrl.artworkAt(HEADER_ART_PX),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onState = {
                        artFailed = it is AsyncImagePainter.State.Error
                        loaded = it is AsyncImagePainter.State.Success
                    },
                    modifier = Modifier
                        .matchParentSize()
                        // The mask below erases part of what this layer drew,
                        // which it can only do in a buffer of its own.
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                            // Hand off to the clip so its dissolve reveals the
                            // page colour, not the still sleeve underneath.
                            alpha = (1f - canvasCover) * sleeveAlpha.value
                        }
                        .drawWithContent {
                            drawContent()
                            // The player banner's dissolve, along smootherstep so
                            // neither end of it shows as a line.
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = Array(FADE_CURVE_STOPS + 1) { i ->
                                        val t = i / FADE_CURVE_STOPS.toFloat()
                                        t to Color.Black.copy(alpha = 1f - smootherStep(t))
                                    },
                                    startY = size.height * (1f - FULL_BLEED_FADE_FRACTION),
                                    endY = size.height,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                        .background(palette.elevated),
                )
                // Beside the still rather than inside its layer: a clip's
                // TextureView takes no Compose mask, so it dissolves itself.
                canvas?.let { clip ->
                    CanvasArtworkPlayer(
                        canvas = clip,
                        isPlaying = canvasActive,
                        bottomFade = FULL_BLEED_FADE_FRACTION,
                        onCoverChanged = { canvasCover = it },
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
        } else Box(
            Modifier
                .size(sleeveSize)
                .releaseCover(page.browseId)
                .then(if (dock == null) Modifier else Modifier.onGloballyPositioned {
                    position[0] = it
                    dock.reportAlbumArt(it, MidnightTokens.artworkRadius)
                })
                .shadow(SLEEVE_SHADOW, SLEEVE_SHAPE)
                .clip(SLEEVE_SHAPE)
                .background(palette.elevated)
                .thumbnailBorder(SLEEVE_SHAPE),
        ) {
            // A cover that isn't there, or wouldn't load — a device folder, a
            // playlist with nothing on it yet, files with no picture — gets a
            // placeholder sleeve rather than an empty square. Not shown while a
            // real one is still on its way, so a loading cover doesn't flash
            // a glyph first.
            if (page.thumbnailUrl == null || artFailed) {
                CoverPlaceholder(
                    icon = page.placeholderIcon(),
                    base = palette.elevated,
                    tint = palette.onBackgroundVariant,
                    modifier = Modifier.matchParentSize(),
                )
                    val tiles = remember(songs) { songs.asSequence().mapNotNull { it.thumbnailUrl }.distinct().take(4).toList() }
                    if (tiles.size == 4) Column(Modifier.matchParentSize()) {
                        tiles.chunked(2).forEach { pair ->
                            Row(Modifier.weight(1f).fillMaxWidth()) {
                                pair.forEach { url ->
                                    AsyncImage(model = url.artworkAt(480), contentDescription = null,
                                        contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                                }
                            }
                        }
                    }
                } else AsyncImage(
                model = page.thumbnailUrl.artworkAt(HEADER_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onState = {
                        artFailed = it is AsyncImagePainter.State.Error
                        loaded = it is AsyncImagePainter.State.Success
                    },
                modifier = Modifier.matchParentSize().graphicsLayer { alpha = sleeveAlpha.value },
            )
            // Animated cover art, inside the same frame. Paused when scrolled
            // away, during scroll, or under Reduce Animations.
            canvas?.let { clip ->
                CanvasArtworkPlayer(
                    canvas = clip,
                    isPlaying = canvasActive,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = page.title,
            style = if (LocalNocturne.current) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = HEADER_GUTTER),
        )
        if (credit.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = credit,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                color = palette.onBackgroundVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = HEADER_GUTTER)
                    .let { m ->
                        val id = artist?.artistId

                        if (page.type == BrowseType.PLAYLIST || id == null || onArtistClick == null) {
                            m
                        } else {
                            m.clip(RoundedCornerShape(MidnightTokens.thumbnailRadius))
                                .clickable { onArtistClick(id, artist.artist) }
                                .padding(vertical = 6.dp, horizontal = 8.dp)
                        }
                    },
            )
        }
        if (meta.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.labelMedium,
                color = palette.onBackgroundVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = HEADER_GUTTER),
            )
        }

        if (canPlay) {
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier
                    .widthIn(max = RELEASE_ACTIONS_MAX_WIDTH)
                    .fillMaxWidth()
                    .padding(horizontal = HEADER_GUTTER),
                horizontalArrangement = Arrangement.spacedBy(RELEASE_ACTION_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (page.browseId.startsWith("local:")) {
                    val tokens = LocalDesignTokens.current
                    // Already on this device — a folder, a download, a local
                    // playlist — so there is no library to add it to, and a
                    // greyed-out plus would only promise one.
                    ActionPill(
                        icon = SonoraIcons.Play,
                        label = stringResource(R.string.play),
                        onClick = onPlay,
                        filled = true,
                        palette = palette,
                        size = RELEASE_SIDE_BUTTON,
                        modifier = Modifier.weight(1f),
                    )
                    ActionPill(
                        icon = SonoraIcons.Shuffle,
                        label = stringResource(R.string.shuffle),
                        onClick = onShuffle,
                        filled = false,
                        palette = palette,
                        size = RELEASE_SIDE_BUTTON,
                        modifier = Modifier.weight(1f),
                        brutalistAccent = tokens.brutalistSky,
                    )
                    // The song cache's copies, saved to Downloads in one go —
                    // from disk, so it works offline. See [LocalFolder.onDownload].
                    onDownloadAll?.let {
                        CircleIconButton(
                            icon = SonoraIcons.Download,
                            contentDescription = stringResource(R.string.download_all),
                            onClick = it,
                            palette = palette,
                            size = RELEASE_SIDE_BUTTON,
                            brutalistAccent = tokens.brutalistMint(palette.background),
                        )
                    }
                    return@Row
                }
                val tokens = LocalDesignTokens.current
                CircleIconButton(
                    icon = SonoraIcons.Shuffle,
                    contentDescription = stringResource(R.string.shuffle),
                    onClick = onShuffle,
                    palette = palette,
                    haptic = Haptic.Resume,
                    size = RELEASE_SIDE_BUTTON,
                    brutalistAccent = tokens.brutalistSky,
                )
                ActionPill(
                    icon = SonoraIcons.Play,
                    label = stringResource(R.string.play),
                    onClick = onPlay,
                    filled = true,
                    palette = palette,
                    size = RELEASE_SIDE_BUTTON,
                    modifier = Modifier.weight(1f),
                )
                val library = page.library?.takeIf { onToggleLibrary != null }
                val saved = library?.saved == true
                CircleIconButton(
                    icon = if (saved) SonoraIcons.Check else SonoraIcons.Plus,
                    contentDescription = stringResource(
                        if (saved) R.string.remove_from_library else R.string.add_to_library,
                    ),
                    onClick = { onToggleLibrary?.invoke() },
                    palette = palette,
                    haptic = if (saved) Haptic.ToggleOff else Haptic.ToggleOn,
                    size = RELEASE_SIDE_BUTTON,
                    enabled = library != null,
                    brutalistAccent = tokens.brutalistPink,
                )
            }
        }
        if (page.type == BrowseType.PLAYLIST) {
            page.description?.takeIf { it.isNotBlank() }?.let { description ->
                PlaylistDescriptionBlock(description, palette)
            }
        }
    }
}

@Composable
private fun PlaylistDescriptionBlock(description: String, palette: ArtworkPalette) {
    var expanded by rememberSaveable(description) { mutableStateOf(false) }
    var clipped by remember(description) { mutableStateOf(false) }
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    Spacer(Modifier.height(12.dp))
    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth().padding(horizontal = HEADER_GUTTER),
    ) {
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
            color = palette.onBackgroundVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) clipped = it.hasVisualOverflow },
            modifier = Modifier.fillMaxWidth().then(if (reduced || lightweightMotion) Modifier else Modifier.animateContentSize()),
        )
        if (clipped || expanded) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(
                    stringResource(if (expanded) R.string.less else R.string.more),
                    color = palette.accent,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditPlaylistDescriptionSheet(
    initialDescription: String,
    onDismiss: () -> Unit,
    onSave: (String, (Boolean) -> Unit) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val focusRequester = remember { FocusRequester() }

    var draft by rememberSaveable(initialDescription) { mutableStateOf(initialDescription) }
    var saving by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    val dismissSmoothly: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                runCatching { sheetState.hide() }
            }.invokeOnCompletion {
                currentOnDismiss()
            }
        }
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    ModalBottomSheet(
        onDismissRequest = {
            if (!saving && !closing) {
                closing = true
                currentOnDismiss()
            }
        },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 22.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    enabled = !saving,
                    onClick = dismissSmoothly,
                ) {
                    Icon(
                        imageVector = SfIcons.Close,
                        contentDescription = stringResource(R.string.close),
                        tint = colors.onSurface,
                    )
                }
                Text(
                    text = stringResource(
                        if (initialDescription.isBlank()) R.string.add_description else R.string.edit_description,
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.outline)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 16.dp)
                    .heightIn(min = 96.dp)
                    .clip(RoundedCornerShape(MidnightTokens.fieldRadius))
                    .background(colors.surfaceVariant)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = stringResource(R.string.playlist_description_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        if (failed) failed = false
                    },
                    enabled = !saving,
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = colors.onSurface,
                    ),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }

            if (failed) {
                Text(
                    text = stringResource(R.string.failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.error,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 10.dp),
                )
            }

            Button(
                enabled = !saving && !closing && draft.trim() != initialDescription.trim(),
                shape = CircleShape,
                onClick = {
                    if (saving || closing) return@Button
                    haptics.play(Haptic.Tap)
                    saving = true
                    failed = false
                    onSave(draft.trim()) { ok ->
                        saving = false
                        if (ok) {
                            dismissSmoothly()
                        } else {
                            failed = true
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .heightIn(min = 50.dp),
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = colors.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = stringResource(R.string.save),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * The filter box, shown under the header while the top bar's search button is on.
 *
 * Live rather than submit-on-enter, and for the same reason the Local Music
 * one is (see `LocalSearchField`): the list it narrows is already in memory, so
 * there is nothing for a submit action to wait for.
 *
 * Glass rather than a filled field — it is one of the header's controls that
 * happens to be typed into, and it sits close enough to the circles that a
 * Material text field beside them would read as a different app's furniture.
 */
@Composable
private fun DetailSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    autoFocus: Boolean,
    onFocused: () -> Unit,
    palette: ArtworkPalette,
) {
    // Opened by a tap on a button, which is as clear a statement of intent as
    // the keyboard is going to get ÔÇö so it comes up with the field rather than
    // making the tap land twice. Once only: see [autoFocus]'s owner.
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val hint = stringResource(R.string.search_this_list)
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            focus.requestFocus()
            onFocused()
        }
    }

    val tokens = LocalDesignTokens.current
    val searchShape = if (tokens.isBrutalist) tokens.fieldShape else PILL_SHAPE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HEADER_GUTTER)
            .padding(bottom = 10.dp)
            .height(48.dp)
            .let { mod ->
                if (tokens.isBrutalist && focused) {
                    mod.brutalistHardShadow(3.dp, tokens.shadowColor(palette.background), tokens.fieldRadius)
                } else mod
            }
            .clip(searchShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = if (tokens.isBrutalist) 1f else 0.6f))
            .border(
                if (tokens.isBrutalist) tokens.borderWidth else if (focused) 1.dp else 0.75.dp,
                when {
                    tokens.isBrutalist && focused -> tokens.brandAccent(MaterialTheme.colorScheme.surface)
                    tokens.isBrutalist -> MaterialTheme.colorScheme.outline
                    focused -> palette.accent
                    else -> palette.onBackground.copy(alpha = 0.18f)
                },
                searchShape,
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = SonoraIcons.Search,
            contentDescription = null,
            tint = palette.onBackgroundVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.onBackground),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = hint },
            )
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                // Clearing and closing are the same gesture: an empty filter
                // showing an unfiltered list is a row of furniture with nothing
                // left to do.
                .clickable { if (query.isEmpty()) onClose() else onQueryChange("") },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(
                    if (query.isEmpty()) R.string.close_search else R.string.clear_search,
                ),
                tint = palette.onBackgroundVariant,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

// Sorting keeps references. Two entries may share both a video ID and every metadata field.
internal fun releasePositions(raw: List<Song>, sorted: List<Song>): List<Int> {
    val positions = IdentityHashMap<Song, ArrayDeque<Int>>()
    raw.forEachIndexed { i, song -> positions.getOrPut(song) { ArrayDeque() }.addLast(i) }
    return sorted.map { positions[it]?.removeFirstOrNull() ?: -1 }
}

internal fun List<Song>.sortedForDetail(sort: SongSort): List<Song> = when (sort) {
    SongSort.DEFAULT -> this
    // Untagged rows go after the tagged ones, in the order they already had,
    // rather than interleaving at the head; a page with no tags at all is
    // left exactly as it came.
    SongSort.TRACK_NUMBER -> if (none { it.trackNumber != null }) {
        this
    } else {
        withIndex()
            .sortedWith(
                compareBy<IndexedValue<Song>> { (_, song) -> song.trackNumber ?: Int.MAX_VALUE }
                    .thenBy { (position, _) -> position },
            )
            .map { it.value }
    }
    SongSort.TITLE_ASC -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    SongSort.TITLE_DESC -> sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title })
    // A catalogue row carries no added date, so its place in the running
    // order stands in for one: a playlist is appended to as songs are added,
    // and reversed that puts the most recent addition on top. Rows that do
    // carry a MediaStore timestamp — device tracks, downloads — are dated
    // properly, with the position order left to break the ties.
    SongSort.DATE_ADDED_ASC -> withIndex()
        .sortedWith(
            compareBy<IndexedValue<Song>> { (_, song) ->
                song.localDateAddedSeconds ?: Long.MAX_VALUE
            }.thenBy { (position, _) -> position },
        )
        .map { it.value }
    SongSort.DATE_ADDED_DESC -> withIndex()
        .sortedWith(
            compareByDescending<IndexedValue<Song>> { (_, song) ->
                song.localDateAddedSeconds ?: Long.MIN_VALUE
            }.thenByDescending { (position, _) -> position },
        )
        .map { it.value }
}

/**
 * The rows a typed query leaves standing, each still carrying its place in the
 * full list — see the track numbers on an album, which are the release's own
 * and not positions in whatever the filter left.
 */
internal fun List<Song>.matching(query: String): List<IndexedValue<Song>> {
    val all = withIndex().toList()
    if (query.isBlank()) return all
    return all.filter { (_, song) -> song.matchesSearch(query) }
}

/**
 * An artist: their name across the foot of the photo [PageBackground] is
 * drawing behind this.
 *
 * The photograph itself is not here — it is pinned behind the list while this
 * scrolls over it. What this item holds in its place is a spacer of exactly
 * the picture's height, which is what keeps the two in step: the list
 * reserves the room, the background fills it.
 */
@Composable
private fun ArtistHeader(
    motion: Boolean,
    page: DetailPage,
    palette: ArtworkPalette,
    artHeight: Dp,
    appleArt: AppleArtistArt?,
    signature: ArtistSignature?,
) {
    Box(Modifier.fillMaxWidth()) {
        Spacer(Modifier.fillMaxWidth().height(artHeight + HEADER_DROP - ARTIST_HEADER_LIFT))
        val logoUrl = appleArt?.logoUrl
        // Secondary provider: drawn only when Apple has no title logo.
        val signatureUrl = signature?.imageUrl.takeIf { logoUrl == null }
        val imageUrl = logoUrl ?: signatureUrl
        // Signature vectors are dark ink on transparency — over a dark artist
        // photo they vanish, so they are tinted white like the web UI's
        // inverted plate. Scanned photos (jpeg/png) keep their own pixels:
        // tinting an opaque light scan would flatten it into a white blob.
        val tint = if (logoUrl == null && signature?.format == "svg") {
            ColorFilter.tint(Color.White)
        } else {
            null
        }
        // Whether the logo has actually been drawn. Until it has — a first fetch
        // of an Apple logo is a few hundred KB the CDN may still be resizing — the
        // name stands in for it, so the header is never left with nothing in it.
        var logoShown by remember(imageUrl) { mutableStateOf(false) }
        val identityAlpha = animateFloatAsState(
            targetValue = if (logoShown) 1f else 0f,
            animationSpec = if (motion && logoShown) tween(200) else androidx.compose.animation.core.snap(),
            label = "artistIdentity",
        )
        if (imageUrl != null) {
            val context = LocalPlatformContext.current
            var attempt by remember(imageUrl) { mutableIntStateOf(0) }
            var failed by remember(imageUrl) { mutableStateOf(false) }
            val isSignatureSvg = logoUrl == null && signature?.format == "svg"
            // Scanned paper (jpeg/png) goes through the ink transformation
            // (white paper to transparency, strokes to white); vectors are
            // tinted at draw time instead.
            val isSignatureScan = logoUrl == null && signature != null && !isSignatureSvg
            val aspect = (if (logoUrl != null) appleArt?.logoAspect else signature?.aspect)
                ?.coerceIn(0.4f, 6f) ?: 1f
            // Remembered, and at the size the URL already names: nothing about the
            // load waits on layout to decide how big to decode, and a recomposition
            // can't hand Coil a new request that cancels the one in flight.
            // Vectors decode small (Charlie Puth's is 213px) and would upscale
            // ~3x into a blur, so SVGs render large; rasters keep ORIGINAL
            // since decoding past their pixels only spends memory.
            val request = remember(imageUrl, attempt) {
                ImageRequest.Builder(context).data(imageUrl).apply {
                    if (isSignatureSvg) {
                        size(SVG_DECODE_WIDTH, (SVG_DECODE_WIDTH / aspect).roundToInt())
                    } else {
                        size(coil3.size.Size.ORIGINAL)
                    }
                    if (isSignatureScan) transformations(SignatureInkTransformation)
                }.build()
            }
            // A dropped fetch gets two more tries before the name is left in place.
            LaunchedEffect(failed) {
                if (failed && attempt < LOGO_RETRIES) {
                    delay(LOGO_RETRY_DELAY_MS)
                    failed = false
                    attempt++
                }
            }
            // Apple's own title logo stands in for the name, laid over its photo.
            // Capped in height as well as width: a logo set on two or three
            // lines is nearly square, and by width alone it would swallow the
            // photograph it is meant to sit on. A signature is a panoramic ink
            // strip and reads best smaller than a title logo.
            val isSignature = logoUrl == null && signature != null
            val sizeFactor = if (isSignature) SIGNATURE_SCALE else 1f
            val maxLogoHeight = artHeight * ARTIST_LOGO_MAX_HEIGHT * sizeFactor
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = identityAlpha.value },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
            AsyncImage(
                model = request,
                contentDescription = page.title,
                contentScale = ContentScale.Fit,
                colorFilter = tint,
                onState = { state ->
                    when (state) {
                        is AsyncImagePainter.State.Success -> logoShown = true
                        is AsyncImagePainter.State.Error -> {
                            val cause = (state as? AsyncImagePainter.State.Error)
                                ?.result?.throwable?.let { "${it.javaClass.simpleName}: ${it.message}" }
                            Log.d("ArtistHeader", "image load failed: $imageUrl attempt $attempt cause=$cause")
                            failed = true
                        }
                        else -> Unit
                    }
                },
                modifier = Modifier
                    .padding(top = 14.dp, bottom = if (isSignature) 6.dp else 20.dp)
                    // Sized from the incoming width in layout rather than through a
                    // BoxWithConstraints, which would subcompose the image.
                    .layout { measurable, constraints ->
                        val widest = constraints.maxWidth * ARTIST_LOGO_WIDTH * sizeFactor
                        val height = minOf(widest / aspect, maxLogoHeight.toPx()).roundToInt()
                        val width = (height * aspect).roundToInt()
                        val placeable = measurable.measure(Constraints.fixed(width, height))
                        layout(width, height) { placeable.place(0, 0) }
                    },
            )
            if (isSignature && logoShown) {
                SignedByCaption(
                    name = page.title,
                    palette = palette,
                    modifier = Modifier.padding(horizontal = HEADER_GUTTER).padding(bottom = 20.dp),
                )
            }
            }
        }
        if (!logoShown || identityAlpha.value < 1f) Text(
            text = page.title,
            style = MaterialTheme.typography.displayLarge,
            color = palette.onBackground,
            textAlign = if (LocalNocturne.current) TextAlign.Start else TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(if (LocalNocturne.current) Alignment.BottomStart else Alignment.BottomCenter)
                .graphicsLayer { alpha = 1f - identityAlpha.value }
                .semantics { heading() }
                // Bottom is half the top inset — the stats pills (or, absent
                // those, the action row) sit closer under the name than the
                // name sits under the artwork.
                .padding(start = HEADER_GUTTER, end = HEADER_GUTTER, top = 14.dp, bottom = 7.dp),
        )
    }
}

/**
 * Everything on an artist page that is colour rather than words: the photo,
 * with its foot dissolved into the solid [ArtworkPalette.wash] the page is
 * painted in. A release page has no such layer — its sleeve is framed.
 *
 * A layer of its own so the list can be scrolled over it rather than carry it.
 * It follows the scroll instead of being scrolled: the list owns the gesture
 * and reserves the room, and the picture is offset to follow whatever the list
 * did with item zero. Read in a placement block, so a scroll moves it without
 * recomposing anything.
 *
 * The join used to be hidden by a live blur laid across it, re-run on every
 * frame of every scroll. A blurred copy of the sleeve does the same job here
 * drawn once: nothing about it changes as the page moves, so it is rasterised
 * on the first frame and only composited after that.
 */
@Composable
private fun PageBackground(
    page: DetailPage,
    palette: ArtworkPalette,
    canvas: CanvasArtwork?,
    artHeight: Dp,
    listState: LazyListState,
    heroUrl: String? = null,
    modifier: Modifier = Modifier,
) {
    val reduceDynamicBlur = moe.susil.sonora.ui.theme.LocalDesignTokens.current.reduceDynamicBlur(
        AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle().value,
    )
    // Not under a canvas: a still blurred over the foot of a moving clip would
    // freeze the bottom of the video into the wrong picture.
    val lowMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val softenFoot = canvas == null && !reduceDynamicBlur && !lowMotion &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var failedHero by remember(page.browseId, heroUrl) { mutableStateOf(false) }
    val art = heroUrl?.takeUnless { failedHero || it.isBlank() } ?: page.thumbnailUrl.artworkAt(HEADER_ART_PX)
    val artHeightPx = with(LocalDensity.current) { artHeight.toPx() }
    val artVisible by remember(listState, artHeightPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < artHeightPx
        }
    }

    Box(modifier.clipToBounds()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(artHeight)
                .then(
                    if (canvas == null) Modifier.graphicsLayer { translationY = listState.headerTop(artHeightPx) }
                    else Modifier.offset { IntOffset(0, listState.headerTop(artHeightPx).roundToInt()) },
                ),
        ) {
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { if (art == heroUrl) failedHero = true },
                modifier = Modifier
                    .matchParentSize()
                    .background(palette.elevated),
            )

            // Above the still art but below the scrim, so the scrim that
            // settles the header into the page still sits over it. The clip
            // plays without a transport while the hero is visible.
            canvas?.let { clip ->
                CanvasArtworkPlayer(
                    canvas = clip,
                    isPlaying = artVisible,
                    modifier = Modifier.matchParentSize(),
                )
            }

            // The same sleeve, blurred and faded in over the lower half, so the
            // picture loses its detail before it loses its colour — a merge
            // rather than a fade to a flat tint. The same request as the sharp
            // copy, so it is a memory-cache hit and lands on the same frame.
            if (softenFoot && artVisible && art != null) {
                AsyncImage(
                    model = art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        // Offscreen so the mask cuts the blurred result rather
                        // than each draw beneath it.
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(SOFT_FOOT_MASK, blendMode = BlendMode.DstIn)
                        }
                        // Rectangle keeps the edges clamped to the picture's own
                        // colour rather than fading to transparent at the foot.
                        .blur(SOFT_FOOT_BLUR, BlurredEdgeTreatment.Rectangle),
                )
            }

            // Ends on the page colour at full strength, so there is no edge
            // left where the artwork stops. Eased rather than run straight: a
            // gradient that changes slope at a stop shows a line at that stop,
            // however close the colours either side of it are.
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0.45f to Color.Transparent,
                            0.65f to palette.wash.copy(alpha = 0.36f),
                            0.82f to palette.wash.copy(alpha = 0.78f),
                            0.94f to palette.wash.copy(alpha = 0.95f),
                            1.00f to palette.wash,
                        ),
                    ),
            )
        }
    }
}

/**
 * Where the top of the artwork currently is.
 *
 * The list is the one being scrolled; the background only has to agree with it.
 * While the header is item zero and on screen, how far it has been scrolled off
 * the top is exactly the offset the picture behind it needs. Once it isn't,
 * there is nothing to agree with, and the picture parks two artwork-heights up
 * — far enough that no part of it comes back down.
 */
private fun LazyListState.headerTop(artHeightPx: Float): Float =
    if (firstVisibleItemIndex == 0) -firstVisibleItemScrollOffset.toFloat() else -artHeightPx * 2f

/** Where the blurred copy starts to show and where it has fully taken over. */
private val SOFT_FOOT_MASK = Brush.verticalGradient(
    0.55f to Color.Transparent,
    0.85f to Color.Black,
)

/**
 * Wide enough that no shapes survive where the blurred copy is at full
 * strength — a blur that leaves them reads as a blurred photograph, and a
 * blurred photograph next to a flat colour is still two surfaces.
 */
private val SOFT_FOOT_BLUR = 48.dp

/**
 * Shuffle • Play • Star — the artist page's action row, as Apple Music lays
 * it out: a large Play circle with a small glass circle either side.
 *
 * The star is the page's existing subscribe toggle. Where the page offers none
 * (a guest) it stays, greyed out and untappable, so Play keeps the middle.
 */
@Composable
private fun ActionRow(
    palette: ArtworkPalette,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    bottomSpace: Dp = 22.dp,
    /** The artist header's subscribe state, or null where it isn't offered. */
    subscription: SubscriptionState? = null,
    onToggleSubscription: (() -> Unit)? = null,
    /** Apple's fill for the Play circle; null uses the page's primary ink. */
    playColor: Color? = null,
) {
    val tokens = LocalDesignTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HEADER_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(ARTIST_ACTION_GAP, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(
            icon = SonoraIcons.Shuffle,
            contentDescription = stringResource(R.string.shuffle),
            onClick = onShuffle,
            palette = palette,
            haptic = Haptic.Resume,
            size = ARTIST_SIDE_BUTTON,
            brutalistAccent = tokens.brutalistSky,
        )

        PlayCircle(
            onClick = onPlay,
            size = ARTIST_PLAY_BUTTON,
            iconScale = ARTIST_PLAY_ICON_SCALE,
            containerColor = if (LocalNocturne.current) Nocturne.champagne else playColor ?: palette.onBackground,
        )

        if (subscription != null) {
            CircleIconButton(
                icon = if (subscription.subscribed) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = stringResource(
                    if (subscription.subscribed) R.string.unsubscribe else R.string.subscribe,
                ),
                onClick = { onToggleSubscription?.invoke() },
                palette = palette,
                haptic = if (subscription.subscribed) Haptic.ToggleOff else Haptic.ToggleOn,
                size = ARTIST_SIDE_BUTTON,
                brutalistAccent = tokens.brutalistPink,
            )
        } else {
            CircleIconButton(
                icon = Icons.Rounded.StarBorder,
                contentDescription = stringResource(R.string.subscribe),
                onClick = {},
                palette = palette,
                size = ARTIST_SIDE_BUTTON,
                enabled = false,
                brutalistAccent = tokens.brutalistPink,
            )
        }
    }
    Spacer(Modifier.height(bottomSpace))
}

/**
 * A labelled pill in the release page's action row. [filled] is Play: uses
 * [palette]'s foreground ink over its background so the primary action survives
 * both Light and Dark palettes. Otherwise it wears a subtle tinted veil and rim.
 */
@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    filled: Boolean,
    palette: ArtworkPalette,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    brutalistAccent: Color? = null,
) {
    // Resume rather than a flat tap: both start a queue, and the rising pair
    // says so.
    val haptics = rememberHaptics()
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.96f else 1f,
        animationSpec = if (reduced) androidx.compose.animation.core.snap() else spring(stiffness = 900f),
        label = "actionPillScale",
    )
    val tokens = LocalDesignTokens.current
    val pillShape = if (tokens.isBrutalist) tokens.cardShape else CircleShape
    val fillAccent = brutalistAccent ?: if (filled && LocalNocturne.current) Nocturne.champagne else if (filled) tokens.brandAccent(palette.background) else null
    val content = when {
        tokens.isBrutalist && fillAccent != null -> tokens.brutalistOnAccent(fillAccent)
        filled && LocalNocturne.current -> Nocturne.ink
        filled -> palette.background
        else -> palette.onBackground
    }
    Row(
        modifier = modifier
            .let { mod ->
                if (tokens.isBrutalist && fillAccent != null) {
                    mod.brutalistKeycap(
                        offset = 3.dp,
                        color = tokens.shadowColor(palette.background),
                        cornerRadius = tokens.cardRadius,
                        pressed = pressed,
                    )
                } else {
                    mod.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                }
            }
            .height(size)
            .clip(pillShape)
            .then(
                when {
                    tokens.isBrutalist && fillAccent != null -> Modifier
                        .background(fillAccent)
                        .border(tokens.borderWidth, palette.onBackground, pillShape)
                    filled -> Modifier.background(if (LocalNocturne.current) Nocturne.champagne else palette.onBackground)
                    tokens.isBrutalist -> Modifier
                        .background(palette.onBackground.copy(alpha = 0.08f), pillShape)
                        .border(tokens.borderWidth, palette.onBackground.copy(alpha = 0.85f), pillShape)
                    else -> Modifier
                        .background(palette.onBackground.copy(alpha = LIGHT_FILL_ALPHA), pillShape)
                        .liquidGlassRim(CircleShape)
                        .border(1.dp, palette.onBackground.copy(alpha = TOP_RELEASE_EDGE_ALPHA), pillShape)
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
            ) {
                haptics.play(Haptic.Resume)
                onClick()
            }
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (tokens.isBrutalist) label.uppercase() else label,
            style = if (tokens.isBrutalist) {
                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            } else MaterialTheme.typography.titleMedium,
            color = content,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The artist page's Play: a filled circle with the triangle punched out of it,
 * so the page shows through, as Apple's does.
 */
@Composable
private fun PlayCircle(
    onClick: () -> Unit,
    size: Dp,
    iconScale: Float,
    containerColor: Color,
) {
    val haptics = rememberHaptics()
    val description = stringResource(R.string.play)
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable {
                haptics.play(Haptic.Resume)
                onClick()
            }
            // Offscreen so the clear below cuts the circle drawn under it,
            // not whatever the page has behind.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawCircle(containerColor)
                val box = this.size.minDimension * iconScale
                val unit = box / 24f
                val origin = Offset((this.size.width - box) / 2f, (this.size.height - box) / 2f)
                val triangle = androidx.compose.ui.graphics.Path().apply {
                    moveTo(origin.x + 6.8f * unit, origin.y + 4.8f * unit)
                    lineTo(origin.x + 19.2f * unit, origin.y + 12f * unit)
                    lineTo(origin.x + 6.8f * unit, origin.y + 19.2f * unit)
                    close()
                }
                drawPath(triangle, Color.Black, blendMode = BlendMode.Clear)
                // The same round-joined pen the icon is drawn with.
                drawPath(
                    triangle,
                    Color.Black,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 2f * unit,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round,
                    ),
                    blendMode = BlendMode.Clear,
                )
            }
            .semantics { contentDescription = description },
    )
}

/**
 * Small circular icon-only button — Shuffle and its partner either side of
 * Play, on both the release and the artist page. Tinted from [palette] so
 * Light and Dark release pages keep clean contrast.
 */
@Composable
private fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    palette: ArtworkPalette,
    haptic: Haptic = Haptic.Tap,
    size: Dp = 50.dp,
    /**
     * False greys the button out and stops it taking taps, for an action the
     * page offers but this user can't take — a guest's Add or Subscribe.
     * Dimmed rather than dropped, so the row keeps its shape.
     */
    enabled: Boolean = true,
    brutalistAccent: Color? = null,
) {
    val tokens = LocalDesignTokens.current
    val haptics = rememberHaptics()
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduced && !tokens.isBrutalist) 0.92f else 1f,
        animationSpec = if (reduced) androidx.compose.animation.core.snap() else spring(stiffness = 900f),
        label = "circleButtonScale",
    )
    val btnShape = if (tokens.isBrutalist) tokens.cardShape else CircleShape
    val fillColor = when {
        tokens.isBrutalist && brutalistAccent != null -> brutalistAccent
        // The keycap draws an offset shadow behind the face. Keep the face
        // opaque even for a neutral action, so its dark shadow cannot bleed
        // through and swallow the icon in the light theme.
        tokens.isBrutalist -> palette.onBackground.copy(alpha = 0.08f).compositeOver(palette.background)
        else -> palette.onBackground.copy(alpha = LIGHT_FILL_ALPHA)
    }
    val iconTint = if (tokens.isBrutalist) {
        tokens.brutalistOnAccent(fillColor)
    } else palette.onBackground
    Box(
        modifier = Modifier
            .size(size)
            .let { mod ->
                if (tokens.isBrutalist && enabled) {
                    mod.brutalistKeycap(
                        offset = 3.dp,
                        color = tokens.shadowColor(palette.background),
                        cornerRadius = tokens.cardRadius,
                        pressed = pressed,
                    )
                } else {
                    mod.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                }
            }
            .alpha(if (enabled) 1f else DISABLED_ACTION_ALPHA)
            .clip(btnShape)
            .background(fillColor, btnShape)
            .then(
                if (tokens.isBrutalist) {
                    Modifier.border(tokens.borderWidth, palette.onBackground, btnShape)
                } else {
                    // The glass rim the floating bars wear, with Liquid Glass on. Rim
                    // only: over the page's flat tint a blurred fill would look the same.
                    Modifier
                        .liquidGlassRim(CircleShape)
                        .border(1.dp, palette.onBackground.copy(alpha = TOP_RELEASE_EDGE_ALPHA), CircleShape)
                },
            )
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = LocalIndication.current,
            ) {
                haptics.play(haptic)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(size * 0.44f),
        )
    }
}

/** "1.2M subscribers" and "3.4M monthly listeners", off the artist header. */
@Composable
private fun ArtistStatsRow(
    subscriberCountText: String?,
    monthlyListenerCount: String?,
    palette: ArtworkPalette,
) {
    // Stacked and left-aligned with the text under it, since this now sits in
    // the About section rather than across the header.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ARTIST_CONTENT_GUTTER, end = ARTIST_CONTENT_GUTTER, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        // YouTube's own count text already reads "1.2M subscribers" in full,
        // so only the number is kept and the label re-said in the app's own
        // words — the one way to fit both stats on one line on a narrow
        // screen without either wrapping into two.
        subscriberCountText?.let {
            StatChip(
                icon = Icons.Rounded.Person,
                text = stringResource(R.string.subscribers, extractCompactStatNumber(it)),
                palette = palette,
            )
        }
        monthlyListenerCount?.let {
            StatChip(
                icon = Icons.Rounded.GraphicEq,
                text = stringResource(R.string.monthly_listeners, extractCompactStatNumber(it)),
                palette = palette,
            )
        }
    }
}

@Composable
private fun StatChip(icon: ImageVector, text: String, palette: ArtworkPalette) {
    val tokens = LocalDesignTokens.current
    val chipShape = if (tokens.isBrutalist) tokens.fieldShape else CircleShape
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(
                if (tokens.isBrutalist) {
                    Modifier
                        .clip(chipShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(tokens.borderWidth, MaterialTheme.colorScheme.outline, chipShape)
                } else {
                    Modifier.lightweightLiquidGlass(
                        shape = CircleShape,
                        fallbackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                    )
                },
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.onBackgroundVariant,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (tokens.isBrutalist) text.uppercase() else text,
            style = if (tokens.isBrutalist) MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.labelMedium,
            color = palette.onBackgroundVariant,
        )
    }
}

private val COMPACT_STAT_REGEX = Regex("""^\s*([\d.,]+(?:\s*(?:[KMBkmb]|Mio\.?|Mrd\.?|тыс\.?|млн))?)""")

private fun extractCompactStatNumber(raw: String): String =
    COMPACT_STAT_REGEX.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
        ?: raw.substringBefore(' ')

/**
 * YouTube's own editorial note for a release or an artist, collapsed to a
 * few lines with a tap to read the rest — the same "About" block Apple
 * Music and YouTube Music itself show under the header.
 *
 * Whether there's anything to expand is only knowable once the text has
 * been laid out at the collapsed line count, so the "More" toggle is held
 * back until that measurement says the clipped text actually lost
 * something — otherwise a two-line bio would show a toggle with nothing
 * behind it to reveal.
 */
/** "Signed by **Name**" — the artist's name in bold, whatever order the language puts it in. */
@Composable
private fun SignedByCaption(
    name: String,
    palette: ArtworkPalette,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Center,
) {
    val signed = stringResource(R.string.signed_by, name)
    val nameAt = signed.indexOf(name)
    Text(
        text = buildAnnotatedString {
            append(signed)
            if (nameAt >= 0) {
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), nameAt, nameAt + name.length)
            }
        },
        style = MaterialTheme.typography.bodyMedium,
        color = palette.onBackground.copy(alpha = 0.8f),
        textAlign = textAlign,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * The handwritten signature with its signed-by line, closing the About section of an artist whose
 * header already carries Apple's title logo.
 */
@Composable
private fun AboutSignature(
    signature: ArtistSignature,
    name: String,
    palette: ArtworkPalette,
    horizontalPadding: Dp,
) {
    val context = LocalPlatformContext.current
    val isSvg = signature.format == "svg"
    val aspect = signature.aspect.coerceIn(0.4f, 6f)
    val request = remember(signature.imageUrl) {
        ImageRequest.Builder(context).data(signature.imageUrl).apply {
            if (isSvg) {
                size(SVG_DECODE_WIDTH, (SVG_DECODE_WIDTH / aspect).roundToInt())
            } else {
                size(coil3.size.Size.ORIGINAL)
                transformations(SignatureInkTransformation)
            }
        }.build()
    }
    var loaded by remember(signature.imageUrl) { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
        horizontalAlignment = Alignment.Start,
    ) {
        AsyncImage(
            model = request,
            contentDescription = name,
            contentScale = ContentScale.Fit,
            colorFilter = if (isSvg) ColorFilter.tint(palette.onBackground) else null,
            onState = { if (it is AsyncImagePainter.State.Success) loaded = true },
            modifier = Modifier
                .padding(top = 20.dp, bottom = 6.dp)
                .height(ABOUT_LOGO_HEIGHT)
                .aspectRatio(aspect),
        )
        if (loaded) SignedByCaption(name = name, palette = palette, textAlign = TextAlign.Start)
    }
}

@Composable
private fun AboutSection(
    title: String,
    text: String?,
    palette: ArtworkPalette,
    horizontalPadding: Dp = ABOUT_GUTTER,
    /** Drawn under the text. */
    stats: (@Composable () -> Unit)? = null,
    /** Drawn last, under the stats. */
    footer: (@Composable () -> Unit)? = null,
) {
    var expanded by remember(text) { mutableStateOf(false) }
    var clipped by remember(text) { mutableStateOf(false) }
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.onBackground,
            modifier = Modifier.padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 2.dp,
                bottom = 6.dp,
            ),
        )
        if (text != null) Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = palette.onBackgroundVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result -> if (!expanded) clipped = result.hasVisualOverflow },
            modifier = Modifier
                .fillMaxWidth()
                .then(if (reduced) Modifier else Modifier.animateContentSize())
                .padding(horizontal = horizontalPadding)
                .let { m -> if (clipped || expanded) m.clickable { expanded = !expanded } else m },
        )
        if (clipped || expanded) {
            Text(
                text = stringResource(if (expanded) R.string.less else R.string.more),
                style = MaterialTheme.typography.labelLarge,
                color = palette.accent,
                modifier = Modifier
                    .padding(horizontal = horizontalPadding, vertical = 4.dp)
                    .clickable { expanded = !expanded },
            )
        }
        if (stats != null) {
            Spacer(Modifier.height(if (text != null) 12.dp else 4.dp))
            stats()
        }
        footer?.invoke()
    }
}

@Composable
private fun SectionHeading(
    title: String,
    palette: ArtworkPalette,
    onShowAll: (() -> Unit)? = null,
    actionLabel: String = stringResource(R.string.show_all),
    horizontalPadding: Dp = PAGE_GUTTER,
    topPadding: Dp = 10.dp,
) {
    val tokens = LocalDesignTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = topPadding,
                bottom = 8.dp,
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (tokens.isBrutalist) title.uppercase() else title,
            style = if (tokens.isBrutalist) {
                MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            } else MaterialTheme.typography.headlineMedium,
            color = palette.onBackground,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (onShowAll != null) {
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(MidnightTokens.thumbnailRadius))
                    .clickable(onClick = onShowAll)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accent,
                )
            }
        }
    }
}

/** Compact row used inside the artist song grid; no swipe, to keep the
 *  horizontal pager's gestures unambiguous. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactSongRow(
    song: Song,
    palette: ArtworkPalette,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    downloadedTint: Color? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.trackArtSize(48.dp, song.isVideo)) {
            AsyncImage(
                model = song.artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(MidnightTokens.thumbnailRadius))
                    .thumbnailBorder(RoundedCornerShape(MidnightTokens.thumbnailRadius))
                    .background(palette.elevated),
            )
            if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            ExplicitSongTitle(
                song = song,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) palette.accent else palette.onBackground,
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onBackgroundVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (downloadedTint != null) {
            DownloadedBadge(song.videoId, downloadedTint)
        }
        RowMoreButton(onClick = onLongPress, tint = palette.onBackgroundVariant)
    }
}

/**
 * A row under "Suggested" — a track YouTube offers to round the playlist
 * out but that was never added. [onAdd] is the point of the row, so it gets
 * the trailing spot a track already on the playlist spends on "more"; the
 * long-press sheet is still one gesture away for anything else.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SuggestedSongRow(
    song: Song,
    palette: ArtworkPalette,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
    adding: Boolean,
    downloadedTint: Color? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .longPressMenuClickable(
                onClick = onClick,
                onLongClick = onLongPress,
                liftPadding = PaddingValues(horizontal = PAGE_GUTTER),
            )
            .padding(horizontal = PAGE_GUTTER, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.trackArtSize(52.dp, song.isVideo)) {
            AsyncImage(
                model = song.artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(MidnightTokens.thumbnailRadius))
                    .thumbnailBorder(RoundedCornerShape(MidnightTokens.thumbnailRadius))
                    .background(palette.elevated),
            )
            if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            ExplicitSongTitle(
                song = song,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) palette.accent else palette.onBackground,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onBackgroundVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (downloadedTint != null) {
            DownloadedBadge(song.videoId, downloadedTint)
        }
        val haptics = rememberHaptics()
        IconButton(onClick = onDismiss, enabled = !adding) {
            Icon(Icons.Rounded.Close, stringResource(R.string.release_dismiss), tint = palette.onBackgroundVariant)
        }
        val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
        val addInteraction = remember { MutableInteractionSource() }
        val addPressed by addInteraction.collectIsPressedAsState()
        val addScale by animateFloatAsState(
            targetValue = if (addPressed && !reduced) 0.88f else 1f,
            animationSpec = if (reduced) androidx.compose.animation.core.snap() else spring(stiffness = 700f),
            label = "suggestedAddScale",
        )
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(
                    enabled = !adding,
                    interactionSource = addInteraction,
                    indication = LocalIndication.current,
                ) {
                    haptics.play(Haptic.ToggleOn)
                    onAdd()
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .graphicsLayer {
                        scaleX = addScale
                        scaleY = addScale
                    }
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                if (adding) CircularProgressIndicator(Modifier.size(18.dp), color = palette.accent, strokeWidth = 2.dp)
                else Icon(
                    SonoraIcons.Plus,
                    contentDescription = stringResource(R.string.add_to_playlist),
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * The newest release on an artist's shelves — an album, or a single or EP that
 * came out after it. Playlists, videos and related artists share these shelves
 * and are skipped: only an `MPRE…` browse id is a release.
 *
 * Newest by the year in the card's subtitle, which is all a shelf item says
 * about when. Ties and releases with no year keep YouTube's own order, which
 * lists albums first.
 */
private fun List<HomeShelf>.topRelease(): ShelfItem? =
    asSequence()
        .flatMap { it.items.asSequence() }
        .filter { it.browseId?.startsWith("MPRE") == true }
        .withIndex()
        .maxWithOrNull(
            compareBy<IndexedValue<ShelfItem>> { it.value.releaseYear() ?: 0 }
                .thenByDescending { it.index },
        )?.value

private val RELEASE_YEAR = Regex("""\b(19|20)\d{2}\b""")

private fun ShelfItem.releaseYear(): Int? =
    RELEASE_YEAR.find(subtitle)?.value?.toIntOrNull()

/** "Recent Single" and "Recent EP" where the card says so, otherwise "Recent Album". */
@androidx.annotation.StringRes
private fun ShelfItem.recentLabel(): Int {
    val kind = subtitle.lowercase()
    return when {
        kind.contains("single") -> R.string.recent_single
        Regex("""\bep\b""").containsMatchIn(kind) -> R.string.recent_ep
        else -> R.string.recent_album
    }
}

/**
 * The artist page's top-release card: sleeve, what it is and when, and its
 * title, in a squircle panel the width of the page.
 *
 * Proportioned off Apple Music's: a 24pt continuous corner, a 96pt sleeve 12pt
 * in from the edge, the text 12pt after it, and a 32pt add button 19pt in
 * from the end. The panel and its button are a light veil with a light
 * hairline, as Apple's containers read slightly white against the page.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopReleaseCard(
    item: ShelfItem,
    palette: ArtworkPalette,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    /** Whether the album is in the library; null while that is still being read. */
    saved: Boolean?,
    /** Null hides the button. */
    onToggleSaved: (() -> Unit)?,
) {
    val tokens = LocalDesignTokens.current
    val shape = remember(tokens.isBrutalist) {
        if (tokens.isBrutalist) tokens.cardShape else RoundedCornerShape(TOP_RELEASE_CORNER).continuous()
    }
    // Concentric with the panel: its corner less the inset the sleeve sits at.
    val coverShape = remember(tokens.isBrutalist) {
        if (tokens.isBrutalist) tokens.thumbnailShape else RoundedCornerShape(TOP_RELEASE_CORNER - TOP_RELEASE_INSET).continuous()
    }
    val haptics = rememberHaptics()
    val hasButton = onToggleSaved != null && saved != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ARTIST_CONTENT_GUTTER)
            .padding(bottom = 22.dp)
            .let { mod ->
                if (tokens.isBrutalist) {
                    mod.brutalistHardShadow(tokens.hardShadowOffset, tokens.shadowColor(palette.background), tokens.cardRadius)
                } else mod
            }
            // A subtle veil tinted from the page's foreground ink so both
            // Dark and Light artist pages keep crisp card definition.
            .clip(shape)
            .background(if (tokens.isBrutalist) MaterialTheme.colorScheme.surface else palette.onBackground.copy(alpha = LIGHT_FILL_ALPHA), shape)
            .border(
                if (tokens.isBrutalist) tokens.borderWidth else 1.dp,
                if (tokens.isBrutalist) MaterialTheme.colorScheme.outline else palette.onBackground.copy(alpha = TOP_RELEASE_EDGE_ALPHA),
                shape,
            )
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .padding(
                start = TOP_RELEASE_INSET,
                top = TOP_RELEASE_INSET,
                bottom = TOP_RELEASE_INSET,
                end = if (hasButton) 11.dp else TOP_RELEASE_INSET,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
            contentDescription = null,
            modifier = Modifier
                .size(96.dp)
                .clip(coverShape)
                .border(
                    if (tokens.isBrutalist) tokens.borderWidth else 1.dp,
                    if (tokens.isBrutalist) MaterialTheme.colorScheme.outline else palette.onBackground.copy(alpha = TOP_RELEASE_COVER_EDGE_ALPHA),
                    coverShape,
                )
                .background(palette.elevated),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // The lines either side of the title in the player's secondary
            // treatment, the artist line's: the page's own colour, partly
            // transparent.
            val secondary = palette.onBackground.copy(alpha = TOP_RELEASE_SECONDARY_ALPHA)
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Faded out at the end of its last line, as the player's title is,
            // and set a little tighter than the scale for when it takes two.
            FadingText(
                text = item.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    lineHeight = TOP_RELEASE_TITLE_LINE_HEIGHT,
                    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
                ),
                color = palette.onBackground,
                maxLines = 2,
            )
            Text(
                text = stringResource(item.recentLabel()),
                style = MaterialTheme.typography.bodyMedium,
                color = secondary,
                maxLines = 1,
            )
        }
        if (onToggleSaved != null && saved != null) {
            Spacer(Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        haptics.play(if (saved) Haptic.ToggleOff else Haptic.ToggleOn)
                        onToggleSaved()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(palette.onBackground.copy(alpha = LIGHT_FILL_ALPHA), CircleShape)
                        .border(1.dp, palette.onBackground.copy(alpha = TOP_RELEASE_EDGE_ALPHA), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (saved) SonoraIcons.Check else SonoraIcons.Plus,
                        contentDescription = stringResource(
                            if (saved) R.string.remove_from_library else R.string.add_to_library,
                        ),
                        tint = palette.onBackground,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

/** The top-release panel's continuous corner, and the inset its sleeve sits at. */
private val TOP_RELEASE_CORNER = 24.dp
private val TOP_RELEASE_INSET = 12.dp

/** The panel's secondary lines, at the player's artist line's strength. */
private const val TOP_RELEASE_SECONDARY_ALPHA = 0.55f

/** The panel's title on two lines: a little under titleLarge's natural 24sp. */
private val TOP_RELEASE_TITLE_LINE_HEIGHT = 22.sp

/** The white veil under Apple-style containers and their buttons. */
private const val LIGHT_FILL_ALPHA = 0.07f
/** A side button this user can't use — a guest's Add or Subscribe. */
private const val DISABLED_ACTION_ALPHA = 0.38f

/** Brighter than the default 0.15 hairlines, as on Apple Music's own card. */
private const val TOP_RELEASE_EDGE_ALPHA = 0.10f
private const val TOP_RELEASE_COVER_EDGE_ALPHA = 0.215f

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SectionCard(
    item: ShelfItem,
    palette: ArtworkPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(SHELF_CARD_WIDTH),
    onLongPress: (() -> Unit)? = null,
) {
    // An artist's Videos shelf: widescreen, as on the web player.
    if (item.isVideo) {
        VideoShelfCard(
            item = item,
            onClick = onClick,
            onLongPress = onLongPress,
            modifier = modifier,
            titleColor = palette.onBackground,
            subtitleColor = palette.onBackgroundVariant,
            placeholderColor = palette.elevated,
        )
        return
    }
    val tokens = LocalDesignTokens.current
    val artShape = if (tokens.isBrutalist) tokens.artworkShape else RoundedCornerShape(MidnightTokens.artworkRadius)
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .pressScale(interaction)
            .longPressMenuClickable(
                onClick = onClick,
                onLongClick = onLongPress,
                interactionSource = interaction,
            ),
    ) {
        AsyncImage(
            model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .let { mod ->
                    if (tokens.isBrutalist) {
                        mod.brutalistHardShadow(tokens.hardShadowOffset, tokens.shadowColor(palette.background), tokens.artworkRadius)
                    } else mod
                }
                .clip(artShape)
                .then(
                    if (tokens.isBrutalist) Modifier.border(tokens.borderWidth, MaterialTheme.colorScheme.outline, artShape)
                    else Modifier.thumbnailBorder(artShape),
                )
                .background(palette.elevated),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = item.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.onBackgroundVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ArtistShelfGridPage(
    shelf: HomeShelf,
    palette: ArtworkPalette,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    BoxWithConstraints(modifier.fillMaxSize().background(palette.background)) {
        val grid = libraryGrid(maxWidth - PAGE_GUTTER * 2)
        LazyVerticalGrid(
            columns = GridCells.Fixed(grid.columns),
            state = gridState,
            contentPadding = PaddingValues(
                top = topBarContentPadding(),
                bottom = contentPadding.calculateBottomPadding() + 16.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = PAGE_GUTTER),
        ) {
            items(shelf.items, key = { it.browseId ?: it.videoId ?: it.title }) { item ->
                SectionCard(
                    item = item,
                    palette = palette,
                    onClick = { onItemClick(item) },
                    onLongPress = onItemLongPress?.let { { it(item) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Splits the one subtitle a browse row hands over — "Album • Travis Scott •
 * 2023", or sometimes just "Travis Scott" — into the credit line and the
 * metadata line the header shows separately.
 *
 * Everything is optional, because every caller supplies a different amount of
 * it: the player knows an album's artist but not its year, search knows both,
 * and a home card frequently knows neither.
 */
@Composable
private fun DetailPage.headerLines(trackCount: Int, playtime: String? = null): Pair<String, String> {
    val parts = subtitle.split("•", "·").map { it.trim() }.filter { it.isNotEmpty() }
    val year = parts.lastOrNull { it.length == 4 && it.all(Char::isDigit) }
    val kind = parts.firstOrNull { it.lowercase(Locale.ROOT) in KIND_WORDS }
    val visibility = parts.firstOrNull { it.lowercase(Locale.ROOT) in VISIBILITY_WORDS }
    val creditParts = parts.filter { it != year && it != kind && it != visibility }
    val playlistMeta = if (type == BrowseType.PLAYLIST) {
        playlistHeaderMetadata(
            author = playlistAuthor,
            creditParts = creditParts,
            reportedCount = playlistTrackCount,
            loadedCount = trackCount,
            hasContinuation = continuation != null,
        )
    } else null
    val credit = playlistMeta?.credit ?: creditParts.joinToString(", ")
    // Title case, "Playlist · 2022 · 10 Tracks · 38 min" — except the
    // playtime, whose "min" and "1h 25m" are units, not words.
    // An artist grouped out of a device folder is a plain track list, not an
    // artist page, but it is still billed as the artist it is.
    // A device directory plays like a playlist, but it is billed as a folder.
    val localKind = when {
        LocalGroups.isArtist(browseId) -> stringResource(R.string.artist)
        LocalGroups.isDirectory(browseId) -> stringResource(R.string.folder)
        else -> null
    }
    val effectiveCount = playlistMeta?.totalCount ?: trackCount.takeIf { it > 0 }
    val trackLabel = when {
        playlistMeta != null && playlistMeta.partial -> stringResource(
            R.string.playlist_partial_track_count, playlistMeta.loadedCount, requireNotNull(playlistMeta.totalCount),
        )
        effectiveCount != null -> pluralStringResource(R.plurals.track_count_plural, effectiveCount, effectiveCount)
        else -> null
    }
    val meta = listOfNotNull(
        (kind ?: localKind ?: type.localizedLabel())?.capitalizeWords(),
        year,
        trackLabel,
        // A duration summed over a partial listing is not the playlist's full duration.
        playtime.takeUnless { playlistMeta?.incomplete == true },
    ).joinToString(" · ")
    return credit to meta
}

/** The glyph on a release page's placeholder sleeve: what kind of thing has no cover. */
private fun DetailPage.placeholderIcon(): ImageVector = deviceFolderIcon(browseId) ?: when {
    LocalGroups.isArtist(browseId) -> Icons.Rounded.Person
    OfflinePlaylists.isLikedPage(browseId) -> SonoraIcons.HeartFilled
    LocalGroups.isDirectory(browseId) -> Icons.Rounded.Folder
    type == BrowseType.ALBUM -> Icons.Rounded.Album
    type == BrowseType.PLAYLIST -> Icons.AutoMirrored.Rounded.QueueMusic
    else -> SonoraIcons.MusicNote
}

/** "10 tracks" → "10 Tracks", "playlist" → "Playlist". */
private fun String.capitalizeWords(): String =
    split(' ').joinToString(" ") { word ->
        word.replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }

/** Subtitle words that name what a page *is* rather than who made it. */
private val KIND_WORDS = setOf(
    "album", "single", "ep", "playlist", "artist", "podcast", "episode", "song", "video",
)

private val VISIBILITY_WORDS = setOf("unlisted", "private", "public")

@Composable
private fun BrowseType.localizedLabel(): String? = when (this) {
        BrowseType.ALBUM -> stringResource(R.string.album)
        BrowseType.PLAYLIST -> stringResource(R.string.playlist)
        BrowseType.ARTIST -> stringResource(R.string.artist)
        BrowseType.OTHER -> null
    }

/**
 * How long the page plays for — "41 min", "1h 25m" — summed over the rows
 * on it, or null when none of them carry a duration. A playlist still filling
 * in counts up with it, so the figure is never ahead of the list it sits over.
 */
@Composable
private fun List<Song>.playtime(): String? {
    val minutes = remember(this) { sumOf { it.durationMillis() } / 60_000 }
    return when {
        minutes <= 0 -> null
        minutes < 60 -> stringResource(R.string.minutes_short, minutes.toInt())
        else -> stringResource(R.string.hours_minutes_short, (minutes / 60).toInt(), (minutes % 60).toInt())
    }
}
