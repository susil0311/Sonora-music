package moe.susil.sonora.ui.home

import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withPermit
import moe.susil.sonora.R
import moe.susil.sonora.data.YtMusicRepository
import moe.susil.sonora.data.MusicTastePreferences
import moe.susil.sonora.data.RecommendationPreferences
import moe.susil.sonora.data.home.*
import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.ShelfItem
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.stats.ListeningStats
import moe.susil.sonora.data.stats.ReplayPeriod
import moe.susil.sonora.data.stats.ReplaySummary

private val catalogVideoId = Regex("[A-Za-z0-9_-]{11}")

/** Reads the existing feed and local listening summary, without another Home request. */
@Composable
internal fun rememberSonoraHomeDial(
    shelves: List<HomeShelf>,
    profileKey: String,
    moodTitle: String?,
    refreshing: Boolean,
    settled: Boolean,
    hideVideos: Boolean,
    signedIn: Boolean,
): HomeDialPresentation {
    val source by AppSettings.homeDialSource.collectAsStateWithLifecycle()
    val rows by AppSettings.homeDialRows.collectAsStateWithLifecycle()
    val showSpeed by AppSettings.homeSpeedDial.collectAsStateWithLifecycle()
    val pins by AppSettings.homeDialPins.collectAsStateWithLifecycle()
    val hidden by AppSettings.homeDialHidden.collectAsStateWithLifecycle()
    val taste by MusicTastePreferences.state.collectAsStateWithLifecycle()
    val rules by RecommendationPreferences.rules.collectAsStateWithLifecycle()
    val mood = moodTitle != null
    // Guest onboarding publishes its preferred shelf progressively. Allow that
    // first personalized deal to replace the provisional discovery cards.
    val personalizedDial = taste.canSeed && !mood && shelves.any { SpeedDial.shelfRank(it.title) == 0 }
    // Only read listening statistics when the listener chooses History mode.
    var stats by remember(profileKey, source) { mutableStateOf<ReplaySummary?>(null) }
    LaunchedEffect(profileKey, source, refreshing, showSpeed, mood) {
        if (source == HomeDialSource.HISTORY && showSpeed && !mood && !refreshing) {
            stats = try { ListeningStats.summary(ReplayPeriod.ALL_TIME) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { null }
        }
    }
    val recents = remember(shelves) {
        shelves.firstOrNull { it.title == YtMusicRepository.RECENT_TITLE }?.items.orEmpty()
    }
    val played = remember(stats, hideVideos, rules, shelves) {
        // Summaries can contain local-file or provider IDs without their URI, and
        // don't preserve a video's upload type. Keep only catalog IDs; when the
        // video filter is on, require known music-only metadata from the feed.
        val musicIds = if (hideVideos) shelves.asSequence().flatMap { it.items.asSequence() }
            .filterNot { it.isVideo }.mapNotNull { it.videoId }.toSet() else emptySet()
        val eligible = stats?.songs.orEmpty().filter {
            it.song.videoId.matches(catalogVideoId) && it.song.localUri == null &&
                rules.allows(it.song) && (!hideVideos || it.song.videoId in musicIds)
        }
        (eligible.sortedByDescending { it.lastPlayedMs }.take(12) + eligible.take(SpeedDial.MAX_ITEMS))
            .distinctBy { it.song.videoId }.map { it.song.toDialShelfItem() }
    }
    val live = remember(shelves, recents, played, hidden, source, mood, signedIn, taste.cacheKey, personalizedDial) {
        when {
            mood -> SpeedDial.moodPool(shelves, hidden)
            // On a fresh guest install, don't let generic regional shelves become
            // the stable dial before the onboarding-selected music arrives.
            source == HomeDialSource.FOR_YOU && !signedIn && taste.canSeed && !personalizedDial ->
                SpeedDial.pool(emptyList(), recents, hidden, source = source, mostPlayed = played)
            else -> SpeedDial.pool(shelves, recents, hidden, source = source, mostPlayed = played)
        }
    }
    // This state lives outside the lazy list, so scrolling and starting music don't redeal cards.
    var previous by remember(profileKey, moodTitle, source, hideVideos, rules, taste.cacheKey, personalizedDial) { mutableStateOf(emptyList<ShelfItem>()) }
    var refreshPending by remember(profileKey, moodTitle, source, hideVideos, rules, taste.cacheKey, personalizedDial) { mutableStateOf(false) }
    LaunchedEffect(live, pins, hidden, refreshing, settled) {
        if (refreshing) {
            refreshPending = true
        } else if (settled) {
            previous = SpeedDial.stableDeal(
                previous.filterNot { it.dialId in hidden }, live,
                if (mood) emptySet() else pins, refreshPending,
            )
            refreshPending = false
        }
    }
    val entries = remember(previous, live, pins, hidden, shelves, mood) {
        SpeedDial.entriesFromPool(
            previous.ifEmpty { live }, if (mood) emptySet() else pins, hidden,
            SpeedDial.newReleaseIds(shelves),
        )
    }
    val artists = remember(shelves, hidden, mood, taste, rules, stats) {
        if (mood) emptyList() else {
            val favorites = taste.artists.filterNot { rules.artistBlocked(it.name) }.map {
                ShelfItem(it.name, "", it.artwork, null, it.id)
            }
            val listened = stats?.artists.orEmpty().mapNotNull { entry ->
                val channel = entry.browseId?.takeIf { it.startsWith("UC") } ?: return@mapNotNull null
                if (rules.artistBlocked(entry.title)) null else ShelfItem(entry.title, "", entry.artworkUrl, null, channel)
            }
            ArtistDial.tiles(listOf(HomeShelf("Favourites", favorites + listened)) + shelves, hidden).map { DialEntry(it) }
        }
    }
    val lucky = remember(entries, mood) {
        if (mood) emptyList() else entries.map { it.item }.filter {
            it.dialKind == DialKind.TRACK || it.dialKind == DialKind.PLAYLIST
        }
    }
    return HomeDialPresentation(entries, artists, lucky, showSpeed, rows, mood)
}

@Composable
internal fun SonoraHomeDial(
    data: HomeDialPresentation,
    moodTitle: String?,
    onOpen: (ShelfItem) -> Unit,
    onMore: (ShelfItem) -> Unit,
    onHistory: () -> Unit,
    currentId: String?,
    isPlaying: Boolean,
) {
    val reduce by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lightweight by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val permits = remember { kotlinx.coroutines.sync.Semaphore(2) }
    val portraits = remember { mutableMapOf<String, String?>() }
    HomeDialSection(
        reduceMotion = reduce || lightweight,
        portraitLookup = { id ->
            permits.withPermit {
                if (!portraits.containsKey(id)) {
                    val page = kotlinx.coroutines.withTimeoutOrNull(4500L) {
                        YtMusicRepository.artistLanding(id).getOrNull()
                    }
                    if (page != null) {
                        if (portraits.size >= 96) portraits.clear()
                        portraits[id] = page.thumbnailUrl?.takeIf { it.startsWith("https://") }
                    }
                }
                portraits[id]
            }
        },
        data = data,
        speedDialTitle = moodTitle ?: stringResource(R.string.home_dial_speed_dial),
        artistsTitle = stringResource(R.string.home_dial_artists),
        newBadgeLabel = stringResource(R.string.home_dial_new),
        historyLabel = stringResource(R.string.home_dial_history),
        surpriseLabel = stringResource(R.string.home_dial_lucky),
        emptyLabel = stringResource(R.string.home_dial_empty),
        pageLabel = { index, count -> stringResource(R.string.home_dial_page, index, count) },
        onItemClick = onOpen,
        onHistory = onHistory,
        onItemMore = onMore,
        pinLabel = stringResource(R.string.home_dial_pin),
        unpinLabel = stringResource(R.string.home_dial_unpin),
        removeLabel = stringResource(R.string.home_dial_remove),
        moreLabel = stringResource(R.string.home_dial_more),
        onTogglePin = AppSettings::toggleHomeDialPin,
        onRemove = AppSettings::hideHomeDialItem,
        currentId = currentId,
        isPlaying = isPlaying,
    )
}
