// NavigationBuilder.kt

package moe.susil.sonora.ui.screens

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import moe.susil.sonora.db.entities.FormatEntity
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable as navigationComposable
import androidx.navigation.compose.dialog
import moe.susil.sonora.ui.component.PageCloseTween
import moe.susil.sonora.ui.motion.MotionGroup
import moe.susil.sonora.ui.motion.curved
import moe.susil.sonora.ui.motion.spring
import moe.susil.sonora.ui.motion.tween
import moe.susil.sonora.ui.theme.CircleShape
import moe.susil.sonora.ui.theme.RoundedCornerShape
import moe.susil.sonora.ui.utils.motionEnter
import moe.susil.sonora.ui.utils.motionExit
import androidx.navigation.navArgument
import moe.susil.sonora.R
import moe.susil.sonora.LocalDatabase
import moe.susil.sonora.constants.DarkModeKey
import moe.susil.sonora.ui.theme.ForceDarkTheme
import moe.susil.sonora.constants.PlaylistSortType
import moe.susil.sonora.constants.PureBlackKey
import moe.susil.sonora.db.entities.ArtistEntity
import moe.susil.sonora.db.entities.SongArtistMap
import moe.susil.sonora.db.entities.SongEntity
import moe.susil.sonora.ui.component.ContainerOpenDamping
import moe.susil.sonora.ui.component.ContainerOpenStiffness
import moe.susil.sonora.ui.component.LocalMenuState
import moe.susil.sonora.ui.component.LocalNavAnimatedContentScope
import moe.susil.sonora.ui.screens.together.showListenTogetherSheet
import moe.susil.sonora.ui.component.NavigationTitle
import moe.susil.sonora.ui.component.containerTransformTarget
import moe.susil.sonora.ui.screens.artist.ArtistAlbumsScreen
import moe.susil.sonora.ui.screens.artist.ArtistItemsScreen
import moe.susil.sonora.ui.screens.artist.ArtistScreen
import moe.susil.sonora.ui.screens.artist.ArtistSongsScreen
import moe.susil.sonora.ui.screens.playlist.AutoPlaylistScreen
import moe.susil.sonora.ui.screens.playlist.CachePlaylistScreen
import moe.susil.sonora.ui.screens.playlist.LocalPlaylistScreen
import moe.susil.sonora.ui.screens.playlist.OnlinePlaylistScreen
import moe.susil.sonora.ui.screens.playlist.TopPlaylistScreen
import moe.susil.sonora.ui.screens.search.GenreScreen
import moe.susil.sonora.ui.screens.search.OnlineSearchResult
import moe.susil.sonora.ui.screens.search.SearchScreen
import moe.susil.sonora.utils.rememberEnumPreference
import moe.susil.sonora.utils.rememberPreference
import moe.susil.sonora.ui.screens.settings.ProfileScreen
import moe.susil.sonora.ui.screens.library.LibraryAlbumsScreen
import moe.susil.sonora.ui.screens.SectionDetailScreen
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import moe.susil.sonora.viewmodels.HomeViewModel
import moe.susil.sonora.ui.screens.library.LibraryArtistsScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.util.UUID

private val CoverRoutes = listOf("album/", "local_playlist/", "online_playlist/", "auto_playlist/", "module_store/")

private fun String?.opensFromCover(): Boolean = this != null && CoverRoutes.any { startsWith(it) }

// smooth decelerating fallback when closing a detail page that has no matching card to shrink back into
private val CoverFallbackCloseEasing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 0f, 0f, 1f)

private fun coverFallbackEnter(): EnterTransition =
    scaleIn(HomeRecedeSpring, initialScale = 0.72f, transformOrigin = TransformOrigin(0.5f, 0.22f))

private fun coverFallbackPopExit(): ExitTransition =
    scaleOut(
        animationSpec = MotionGroup.PAGES.tween(340, easing = CoverFallbackCloseEasing),
        targetScale = 0f,
        transformOrigin = TransformOrigin(0.5f, 0.22f),
    )

// home moves on the card's clocks, the open spring going out and the close ease coming back, the tiny threshold keeps the spring from snapping the last 1% of the scale at the end
private val HomeRecedeSpring by curved(MotionGroup.PAGES) {
    MotionGroup.PAGES.spring(
        dampingRatio = ContainerOpenDamping,
        stiffness = ContainerOpenStiffness,
        visibilityThreshold = 0.001f,
    )
}

// track the page behind each card separately during nested navigation
private object CoverRecedeDimRegistry {
    private val states = HashMap<String, androidx.compose.runtime.MutableState<Boolean>>()

    fun stateFor(entryId: String): androidx.compose.runtime.MutableState<Boolean> =
        states.getOrPut(entryId) { mutableStateOf(false) }

    fun mark(entryId: String) {
        stateFor(entryId).value = true
    }

    fun clear(entryId: String) {
        states[entryId]?.value = false
    }

    fun release(entryId: String, state: androidx.compose.runtime.MutableState<Boolean>) {
        if (states[entryId] === state) states.remove(entryId)
    }
}

// maps a cover destination entry to its shared transform key so we can skip redundant nav fades when a card morphs directly
private fun coverEntryTransformKey(entry: androidx.navigation.NavBackStackEntry): String? {
    val route = entry.destination.route ?: return null
    val args = entry.arguments ?: return null
    return when {
        route.startsWith("module_store/") -> args.getString("post")?.let { moe.susil.sonora.ui.screens.settings.modules.moduleTransitionKey(it) }
        route.startsWith("album/") -> args.getString("albumId")?.let { "album-$it" }
        route.startsWith("local_playlist/") -> args.getString("playlistId")?.let { "playlist-$it" }
        route.startsWith("online_playlist/") -> args.getString("playlistId")?.let { "playlist-$it" }
        route.startsWith("auto_playlist/") -> args.getString("playlist")?.let { "playlist-$it" }
        else -> null
    }
}

private val CoverEnter: NavEnter = {
    val key = coverEntryTransformKey(targetState)
    if (moe.susil.sonora.ui.component.prepareContainerTransformEnter(key, initialState.id, targetState.id)) {
        EnterTransition.None
    } else {
        coverFallbackEnter()
    }
}

private val CoverPopExit: NavExit = {
    val key = coverEntryTransformKey(initialState)
    if (moe.susil.sonora.ui.component.hasContainerTransformTarget(key, targetState.id)) {
        ExitTransition.None
    } else {
        coverFallbackPopExit()
    }
}

private fun libraryExitTo(
    entryId: String,
    route: String?,
): androidx.compose.animation.ExitTransition? =
    if (route.opensFromCover()) {
        CoverRecedeDimRegistry.mark(entryId)
        scaleOut(HomeRecedeSpring, targetScale = 0.92f)
    } else {
        CoverRecedeDimRegistry.clear(entryId)
        null
    }

// coming back from a cover page on the same clock as home without an offscreen alpha layer
private fun coverReturnFrom(
    entryId: String,
    route: String?,
): androidx.compose.animation.EnterTransition? =
    if (route.opensFromCover()) {
        CoverRecedeDimRegistry.mark(entryId)
        scaleIn(PageCloseTween, initialScale = 0.92f)
    } else {
        CoverRecedeDimRegistry.clear(entryId)
        null
    }

// a screen an album or playlist can be opened from, like the library's pages, search, an artist or home's section pages, it hands its transition scope to its covers so the page grows out of the tapped one and sinks back while the page is open like home does
private fun NavGraphBuilder.coverSourceComposable(
    route: String,
    arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    content: @Composable androidx.compose.animation.AnimatedContentScope.(androidx.navigation.NavBackStackEntry) -> Unit,
) = composable(
    route = route,
    arguments = arguments,
    exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) },
    popEnterTransition = { coverReturnFrom(targetState.id, initialState.destination.route) },
) { entry ->
    CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
        content(entry)
    }
}

private fun resolvedSettingsGridRoute(entry: androidx.navigation.NavBackStackEntry): String? {
    val route = entry.destination.route ?: return null
    if (route == moe.susil.sonora.ui.screens.settings.modules.ModulePageRoutePattern) {
        val id = entry.arguments?.getString("id") ?: return null
        val page = entry.arguments?.getString("page") ?: return null
        return moe.susil.sonora.ui.screens.settings.modules.modulePageRoute(id, page)
    }
    return route
}

// a settings page that expands out of its grid card when opened from the Settings grid redesign, while keeping normal transitions from list view, search, recommendations, or nested links
private fun NavGraphBuilder.settingsGridComposable(
    route: String,
    arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    exitTransition: NavExit? = null,
    popEnterTransition: NavEnter? = null,
    content: @Composable androidx.compose.animation.AnimatedContentScope.(androidx.navigation.NavBackStackEntry) -> Unit,
) = composable(
    route = route,
    arguments = arguments,
    enterTransition = {
        val fromGrid = initialState.destination.route == moe.susil.sonora.ui.screens.settings.SettingsListRoute &&
            moe.susil.sonora.ui.screens.settings.SettingsGridTransition.claimForEntry(
                targetState,
                resolvedSettingsGridRoute(targetState),
            )
        if (!fromGrid) {
            null
        } else {
            val key = moe.susil.sonora.ui.screens.settings.SettingsGridTransition.keyForEntry(targetState.id)
            if (moe.susil.sonora.ui.component.prepareContainerTransformEnter(key, initialState.id, targetState.id)) {
                EnterTransition.None
            } else {
                coverFallbackEnter()
            }
        }
    },
    exitTransition = exitTransition,
    popEnterTransition = popEnterTransition,
    popExitTransition = {
        val toSettingsGrid = targetState.destination.route == moe.susil.sonora.ui.screens.settings.SettingsListRoute &&
            moe.susil.sonora.ui.screens.settings.SettingsGridTransition.keyForEntry(initialState.id) != null
        if (toSettingsGrid) {
            val key = moe.susil.sonora.ui.screens.settings.SettingsGridTransition.keyForEntry(initialState.id)
            if (moe.susil.sonora.ui.component.hasContainerTransformTarget(key, targetState.id)) {
                ExitTransition.None
            } else {
                coverFallbackPopExit()
            }
        } else {
            null
        }
    },
) { entry ->
    val resolved = resolvedSettingsGridRoute(entry)
    val gridTransformKey = remember(entry.id, resolved) {
        moe.susil.sonora.ui.screens.settings.SettingsGridTransition.claimForEntry(entry, resolved)
        moe.susil.sonora.ui.screens.settings.SettingsGridTransition.keyForEntry(entry.id)
    }
    val customBg = moe.susil.sonora.modules.skin.ActiveSkin.appBackground?.let { bg ->
        bg.background.screens.isEmpty() || route in bg.background.screens || "settings" in bg.background.screens
    } == true
    CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
        if (gridTransformKey != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .containerTransformTarget(
                        key = gridTransformKey,
                        sourceCornerRadius = moe.susil.sonora.ui.screens.settings.SettingsGridCardCornerRadius,
                        requireSource = true,
                    )
                    .background(if (customBg) androidx.compose.ui.graphics.Color.Transparent else androidx.compose.ui.graphics.Color.Black),
            ) {
                content(entry)
            }
        } else {
            content(entry)
        }
    }
}

private fun libraryReturnFrom(
    entryId: String,
    route: String?,
): androidx.compose.animation.EnterTransition =
    if (route.opensFromCover()) {
        CoverRecedeDimRegistry.mark(entryId)
        scaleIn(PageCloseTween, initialScale = 0.92f)
    } else {
        CoverRecedeDimRegistry.clear(entryId)
        fadeIn(MotionGroup.PAGES.tween(150))
    }

// keep page content in one slot while the background blurs and dims on the same clock as its scale
@Composable
private fun CoverRecedeDimBox(
    entryId: String,
    scope: androidx.compose.animation.AnimatedContentScope,
    content: @Composable () -> Unit,
) {
    val activeState = remember(entryId) { CoverRecedeDimRegistry.stateFor(entryId) }
    DisposableEffect(entryId, activeState) {
        onDispose { CoverRecedeDimRegistry.release(entryId, activeState) }
    }
    val progress = if (activeState.value) {
        scope.transition.animateFloat(
            transitionSpec = {
                if (targetState == EnterExitState.PostExit) HomeRecedeSpring else PageCloseTween
            },
            label = "coverRecede",
        ) { state -> if (state == EnterExitState.Visible) 0f else 1f }
    } else null
    Box(Modifier.fillMaxSize()) {
        val moving = progress != null && scope.transition.currentState != scope.transition.targetState
        moe.susil.sonora.ui.component.RecedingPage(if (moving) progress else null, content)
        if (progress != null) {
            val dimTint = moe.susil.sonora.ui.theme.LookTheme.background ?: Color.Black
            Box(Modifier.fillMaxSize().drawBehind {
                val a = progress.value.coerceIn(0f, 1f) * 0.55f
                if (a > 0.001f) drawRect(dimTint.copy(alpha = a))
            })
        }
    }
}

private typealias NavEnter =
    androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> androidx.compose.animation.EnterTransition?
private typealias NavExit =
    androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> androidx.compose.animation.ExitTransition?

// every page of this graph goes through here instead of straight to the composable so its own transitions answer settings appearance animation, off means the page swaps in place, with the same defaults as navigation's
private fun NavGraphBuilder.composable(
    route: String,
    arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    enterTransition: NavEnter? = null,
    exitTransition: NavExit? = null,
    popEnterTransition: NavEnter? = enterTransition,
    popExitTransition: NavExit? = exitTransition,
    content: @Composable androidx.compose.animation.AnimatedContentScope.(androidx.navigation.NavBackStackEntry) -> Unit,
) = navigationComposable(
    route = route,
    arguments = arguments,
    enterTransition = { motionEnter { enterTransition?.invoke(this) } },
    exitTransition = { motionExit { exitTransition?.invoke(this) } },
    // the page behind a cover page has to be there from the first frame of a swipe, so with nothing of its own it comes forward like home does
    popEnterTransition = {
        motionEnter { popEnterTransition?.invoke(this) ?: coverReturnFrom(targetState.id, initialState.destination.route) }
    },
    popExitTransition = { motionExit { popExitTransition?.invoke(this) } },
    // a module's page can stand in for any page here, every route at once (ModuleTakeover)
    content = { entry ->
        val scope = this
        moe.susil.sonora.ui.component.PageBackScope(carried = route.opensFromCover()) {
            moe.susil.sonora.ui.theme.DetailAccentHost(entry, scope) {
                // a module's page standing in here skips the route's own content, so it gets the page's animation scope from here and its covers can grow into pages
                CompositionLocalProvider(moe.susil.sonora.ui.component.LocalNavAnimatedContentScope provides scope) {
                    CoverRecedeDimBox(entry.id, scope) {
                        moe.susil.sonora.ui.screens.settings.modules.ModuleTakeover(route, entry) { scope.content(entry) }
                    }
                }
            }
        }
    },
)

@OptIn(ExperimentalMaterial3Api::class)
fun NavGraphBuilder.navigationBuilder(
    navController: NavHostController,
    scrollBehavior: TopAppBarScrollBehavior,
    activity: Activity,
    snackbarHostState: SnackbarHostState
) {
    composable(
        route = Screens.Home.route,
        // opening a cover, home sinks back and dims while the card grows toward you then comes forward again on the way back in step with the card so a back swipe scrubs both
        exitTransition = {
            if (targetState.destination.route.opensFromCover()) {
                CoverRecedeDimRegistry.mark(initialState.id)
                scaleOut(HomeRecedeSpring, targetScale = 0.92f)
            } else {
                CoverRecedeDimRegistry.clear(initialState.id)
                null
            }
        },
        popEnterTransition = {
            if (initialState.destination.route.opensFromCover()) {
                CoverRecedeDimRegistry.mark(targetState.id)
                scaleIn(PageCloseTween, initialScale = 0.92f)
            } else {
                CoverRecedeDimRegistry.clear(targetState.id)
                fadeIn(MotionGroup.PAGES.tween(150))
            }
        },
    ) {

        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            HomeScreen(navController = navController, snackbarHostState = snackbarHostState)
        }
    }

    coverSourceComposable(
        route = "section_detail/{sectionId}",
        arguments = listOf(
            navArgument("sectionId") {
                type = NavType.StringType
            },
        ),
    ) { backStackEntry ->
        val sectionId = backStackEntry.arguments?.getString("sectionId") ?: return@coverSourceComposable

        val homeEntry = remember(backStackEntry) {
            runCatching { navController.getBackStackEntry(Screens.Home.route) }.getOrNull()
        }
        val homeViewModel: HomeViewModel = if (homeEntry != null) hiltViewModel(homeEntry) else hiltViewModel()
        SectionDetailScreen(
            navController = navController,
            sectionId = sectionId,
            homeViewModel = homeViewModel
        )
    }

    coverSourceComposable("history") {
        HistoryScreen(navController = navController)
    }

    composable(
        route = "coming_soon/{sectionTitle}",
        arguments = listOf(
            navArgument("sectionTitle") {
                type = NavType.StringType
            },
        ),
    ) { backStackEntry ->
        val sectionTitle = backStackEntry.arguments?.getString("sectionTitle") ?: return@composable
        ComingSoonScreen(navController = navController, sectionTitle = sectionTitle)
    }

    coverSourceComposable(Screens.Search.route) {
        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = false)
        val useDarkTheme = ForceDarkTheme
        val pureBlack = remember(pureBlackEnabled, useDarkTheme) {
            pureBlackEnabled && useDarkTheme
        }
        SearchScreen(
            navController = navController,
            pureBlack = pureBlack
        )
    }

    composable(
        route = "library",
        // a playlist opening from its cover: the Library sinks back while it grows, as Home does
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) },
        popEnterTransition = { libraryReturnFrom(targetState.id, initialState.destination.route) },
    ) {
        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = false)
        val useDarkTheme = ForceDarkTheme
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            moe.susil.sonora.ui.screens.library.LibraryHomeScreen(
                navController = navController,
                pureBlack = remember(pureBlackEnabled, useDarkTheme) { pureBlackEnabled && useDarkTheme },
            )
        }
    }

    coverSourceComposable("library/songs") {
        moe.susil.sonora.ui.screens.library.LibrarySongsScreen(navController = navController)
    }

    composable(
        route = "library/playlists",
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) },
        popEnterTransition = { libraryReturnFrom(targetState.id, initialState.destination.route) },
    ) {
        // the scope a playlist's cover needs to grow into its page, as on Home
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            moe.susil.sonora.ui.screens.library.LibraryPlaylistsScreen(navController = navController)
        }
    }

    coverSourceComposable("library/added") {
        moe.susil.sonora.ui.screens.library.LibraryRecentlyAddedScreen(navController = navController)
    }

    // one genre from the Library's Genres tab: the songs on the phone tagged with it
    coverSourceComposable(
        route = "local_genre/{name}",
        arguments = listOf(navArgument("name") { type = NavType.StringType }),
    ) {
        moe.susil.sonora.ui.screens.library.LibraryGenreScreen(navController = navController)
    }

    // the library's local and cached tabs open these, the same pages again counting only that tab's songs
    moe.susil.sonora.viewmodels.LibraryShelfKind.entries.forEach { shelf ->
        coverSourceComposable("library/${shelf.key}/added") {
            moe.susil.sonora.ui.screens.library.LibraryRecentlyAddedScreen(navController = navController, shelf = shelf)
        }

        coverSourceComposable("library/${shelf.key}/albums") {
            moe.susil.sonora.ui.screens.library.LibraryAlbumsScreen(navController = navController, shelf = shelf)
        }

        coverSourceComposable("library/${shelf.key}/artists") {
            moe.susil.sonora.ui.screens.library.LibraryArtistsScreen(navController = navController, shelf = shelf)
        }

        composable(
            route = "library/${shelf.key}/playlists",
            exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) },
            popEnterTransition = { libraryReturnFrom(targetState.id, initialState.destination.route) },
        ) {
            CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
                moe.susil.sonora.ui.screens.library.LibraryPlaylistsScreen(navController = navController, shelf = shelf)
            }
        }
    }

    // one folder of the local tab, the path rides as a query so the folder of files with no known place opens too
    coverSourceComposable(
        route = moe.susil.sonora.ui.screens.library.LocalFolderRoutePattern,
        arguments = listOf(
            navArgument("path") {
                type = NavType.StringType
                defaultValue = ""
            },
        ),
    ) {
        moe.susil.sonora.ui.screens.library.LocalFolderScreen(navController = navController)
    }

    // manage folders on the local tab, built from the settings rows
    settingsGridComposable(moe.susil.sonora.ui.screens.library.MusicFoldersRoute) {
        moe.susil.sonora.ui.screens.library.MusicFoldersScreen(navController = navController)
    }

    // Everything one service brought in, whatever playlist it went into: Imported from Spotify.
    coverSourceComposable(
        route = "library/imported/{source}",
        arguments = listOf(navArgument("source") { type = NavType.StringType }),
    ) {
        moe.susil.sonora.ui.screens.library.LibraryImportedScreen(navController = navController)
    }

    // The Imported tab's Playlists cards: the playlists one service brought in.
    composable(
        route = "library/imported/{source}/playlists",
        arguments = listOf(navArgument("source") { type = NavType.StringType }),
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) },
        popEnterTransition = { libraryReturnFrom(targetState.id, initialState.destination.route) },
    ) { entry ->
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            moe.susil.sonora.ui.screens.library.LibraryPlaylistsScreen(
                navController = navController,
                source = moe.susil.sonora.importer.ImportSource.fromKey(entry.arguments?.getString("source")),
            )
        }
    }

    // the Imported tab's Albums cards: the albums one service's songs come from
    coverSourceComposable(
        route = "library/imported/{source}/albums",
        arguments = listOf(navArgument("source") { type = NavType.StringType }),
    ) {
        moe.susil.sonora.ui.screens.library.LibraryAlbumsScreen(
            navController = navController,
            source = moe.susil.sonora.importer.ImportSource.fromKey(it.arguments?.getString("source")),
        )
    }

    composable(Screens.Settings.route) {
        ProfileScreen(navController = navController)
    }

    composable("stats") {
        moe.susil.sonora.ui.screens.recap.StatsScreen(navController = navController)
    }

    composable("cipher_settings") {
        moe.susil.sonora.ui.screens.settings.CipherSettingsScreen(navController = navController)
    }

    composable("playback_diagnostics") {
        moe.susil.sonora.ui.screens.settings.PlaybackDiagnosticsScreen(navController = navController)
    }

    composable(
        route = moe.susil.sonora.ui.screens.settings.SettingsListRoute,
        // in Grid view, opening a category card sinks settings back and dims it just like Home when opening an album/playlist; list view keeps normal navigation
        exitTransition = {
            if (moe.susil.sonora.ui.screens.settings.SettingsGridTransition.claimForEntry(targetState, resolvedSettingsGridRoute(targetState))) {
                CoverRecedeDimRegistry.mark(initialState.id)
                scaleOut(HomeRecedeSpring, targetScale = 0.92f)
            } else {
                CoverRecedeDimRegistry.clear(initialState.id)
                null
            }
        },
        popEnterTransition = {
            if (moe.susil.sonora.ui.screens.settings.SettingsGridTransition.keyForEntry(initialState.id) != null) {
                CoverRecedeDimRegistry.mark(targetState.id)
                scaleIn(PageCloseTween, initialScale = 0.92f)
            } else {
                CoverRecedeDimRegistry.clear(targetState.id)
                null
            }
        },
    ) {
        // on a wide screen the list itself stays at the left (MainActivity), so this side waits for a pick
        if (moe.susil.sonora.ui.utils.isWideLayout()) {
            moe.susil.sonora.ui.screens.settings.SettingsPanePlaceholder()
        } else {
            CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
                moe.susil.sonora.ui.screens.settings.MochySettingsScreen(navController = navController)
            }
        }
    }

    // app behaviour kept general's route, so old links and search results still land on it
    settingsGridComposable("general_settings") {
        moe.susil.sonora.ui.screens.settings.AppBehaviourSettingsScreen(navController = navController)
    }

    settingsGridComposable(moe.susil.sonora.ui.screens.settings.SecuritySettingsRoute) {
        moe.susil.sonora.ui.screens.settings.SecuritySettingsScreen(navController = navController)
    }

    settingsGridComposable(moe.susil.sonora.ui.screens.settings.PlaybackSettingsRoute) {
        moe.susil.sonora.ui.screens.settings.PlaybackSettingsScreen(navController = navController)
    }

    settingsGridComposable(moe.susil.sonora.ui.screens.settings.NowPlayingSettingsRoute) {
        moe.susil.sonora.ui.screens.settings.NowPlayingSettingsScreen(navController = navController)
    }

    composable(
        route = moe.susil.sonora.ui.screens.devices.SteeredSettingsRoute,
        arguments = listOf(navArgument("section") { type = NavType.StringType }),
    ) { entry ->
        val section = entry.arguments?.getString("section").orEmpty()
        moe.susil.sonora.ui.screens.devices.SteeredSettingsCategoryScreen(
            navController = navController,
            sectionId = section,
        )
    }

    settingsGridComposable(moe.susil.sonora.ui.screens.settings.integrations.IntegrationsRoute) {
        moe.susil.sonora.ui.screens.settings.integrations.IntegrationsScreen(navController = navController)
    }



    // one service's manage page, for every integration module
    composable(
        route = moe.susil.sonora.ui.screens.settings.integrations.IntegrationManageRoutePattern,
        arguments = listOf(navArgument("id") { type = NavType.StringType }),
    ) { entry ->
        moe.susil.sonora.ui.screens.settings.integrations.IntegrationManageScreen(
            navController = navController,
            serviceId = entry.arguments?.getString("id").orEmpty(),
        )
    }

    composable(moe.susil.sonora.ui.screens.settings.integrations.discord.DiscordRoute) {
        moe.susil.sonora.ui.screens.settings.integrations.discord.DiscordScreen(navController = navController)
    }

    composable(moe.susil.sonora.ui.screens.social.SocialRoutes.Socials) {
        val menuState = LocalMenuState.current
        moe.susil.sonora.ui.screens.social.SocialsScreen(
            navController = navController,
            onListenTogether = { local -> menuState.showListenTogetherSheet(local, navController) },
        )
    }

    composable(
        moe.susil.sonora.ui.screens.together.TogetherRoutes.Hub,
        arguments = listOf(navArgument("local") { type = NavType.BoolType; defaultValue = false }),
    ) { entry ->
        moe.susil.sonora.ui.screens.together.ListenTogetherScreen(navController = navController, local = entry.arguments?.getBoolean("local") == true)
    }

    composable(
        moe.susil.sonora.ui.screens.together.TogetherRoutes.Create,
        arguments = listOf(navArgument("local") { type = NavType.BoolType; defaultValue = false }),
    ) { entry ->
        moe.susil.sonora.ui.screens.together.CreateRoomScreen(navController = navController, local = entry.arguments?.getBoolean("local") == true)
    }

    composable(
        moe.susil.sonora.ui.screens.together.TogetherRoutes.Join,
        arguments = listOf(navArgument("local") { type = NavType.BoolType; defaultValue = false }),
    ) { entry ->
        moe.susil.sonora.ui.screens.together.JoinRoomScreen(navController = navController, local = entry.arguments?.getBoolean("local") == true)
    }

    composable(moe.susil.sonora.ui.screens.together.TogetherRoutes.Room) {
        moe.susil.sonora.ui.screens.together.RoomScreen(navController = navController)
    }

    composable(
        moe.susil.sonora.ui.screens.social.SocialRoutes.Profile,
        arguments = listOf(navArgument("handle") { type = NavType.StringType }),
    ) {
        val menuState = LocalMenuState.current
        moe.susil.sonora.ui.screens.social.SocialProfileScreen(
            navController = navController,
            onListenTogether = { local -> menuState.showListenTogetherSheet(local, navController) },
        )
    }

    composable(moe.susil.sonora.ui.screens.social.SocialRoutes.Edit) {
        moe.susil.sonora.ui.screens.social.EditSocialProfileScreen(navController = navController)
    }

    composable(
        moe.susil.sonora.ui.screens.social.SocialRoutes.People,
        arguments = listOf(navArgument("handle") { type = NavType.StringType }, navArgument("list") { type = NavType.StringType }),
    ) {
        moe.susil.sonora.ui.screens.social.SocialPeopleScreen(navController = navController)
    }

    composable(moe.susil.sonora.ui.screens.settings.integrations.backup.BackupRoute) {
        moe.susil.sonora.ui.screens.settings.integrations.backup.BackupScreen(navController = navController)
    }

    composable(
        route = moe.susil.sonora.ui.screens.settings.integrations.ScrobbleServiceRoute,
        arguments = listOf(navArgument("site") { type = NavType.StringType }),
    ) { entry ->
        val site = moe.susil.sonora.scrobble.ScrobbleSite.entries
            .find { it.name == entry.arguments?.getString("site") }
            ?: moe.susil.sonora.scrobble.ScrobbleSite.LASTFM
        moe.susil.sonora.ui.screens.settings.integrations.ScrobbleServiceScreen(navController = navController, site = site)
    }

    composable(moe.susil.sonora.ui.screens.settings.ProxySettingsRoute) {
        moe.susil.sonora.ui.screens.settings.ProxySettingsScreen(navController = navController)
    }

    composable("crossmix_settings") {
        moe.susil.sonora.ui.screens.settings.CrossmixSettingsScreen(navController = navController)
    }

    composable(
        route = "developer_space?person={person}",
        arguments = listOf(navArgument("person") { type = NavType.IntType; defaultValue = 0 }),
    ) { entry ->
        val person = entry.arguments?.getInt("person") ?: 0
        moe.susil.sonora.ui.screens.settings.devspace.DeveloperSpaceScreen(
            navController = navController,
            initialPage = person,
        )
    }

    composable(moe.susil.sonora.ui.screens.settings.devspace.DevPlaygroundRoute) {
        moe.susil.sonora.ui.screens.settings.devspace.DevPlaygroundScreen(navController = navController)
    }

    settingsGridComposable(moe.susil.sonora.ui.screens.settings.storage.StorageRoute) {
        moe.susil.sonora.ui.screens.settings.storage.StorageScreen(navController = navController)
    }

    composable("experimental_settings") {
        moe.susil.sonora.ui.screens.settings.ExperimentalSettingsScreen(navController = navController)
    }

    composable(moe.susil.sonora.ui.screens.settings.importsync.ImportSyncRoute) {
        moe.susil.sonora.ui.screens.settings.importsync.ImportSyncScreen(navController = navController)
    }

    composable(moe.susil.sonora.ui.screens.settings.importsync.ImportProvidersRoute) {
        moe.susil.sonora.ui.screens.settings.importsync.ImportProvidersScreen(navController = navController)
    }

    composable(moe.susil.sonora.ui.screens.settings.importsync.ImportTuneMyMusicRoute) {
        moe.susil.sonora.ui.screens.settings.importsync.TuneMyMusicImportScreen(navController = navController)
    }

    composable(moe.susil.sonora.ui.screens.settings.importsync.ImportProgressRoute) {
        moe.susil.sonora.ui.screens.settings.importsync.ImportProgressScreen(navController = navController)
    }

    composable(moe.susil.sonora.ui.screens.settings.importsync.YouTubeSyncRoute) {
        moe.susil.sonora.ui.screens.settings.importsync.YouTubeSyncScreen(navController = navController)
    }

    composable(
        route = moe.susil.sonora.ui.screens.settings.importsync.AccountImportRoutePattern,
        arguments = listOf(
            navArgument("service") { type = NavType.StringType },
            // what a Re-sync opened the page for, and the services Re-sync all goes on to
            navArgument("resync") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
            navArgument("then") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) {
        moe.susil.sonora.ui.screens.settings.importsync.AccountImportScreen(navController = navController)
    }


    composable("equalizer") {
        moe.susil.sonora.ui.screens.equalizer.EqualizerScreen(navController = navController)
    }

    composable("gesture_settings") {
        moe.susil.sonora.ui.screens.gesture.GestureScreen(navController = navController)
    }

    settingsGridComposable("customisation_settings") {
        moe.susil.sonora.ui.screens.gesture.CustomisationScreen(navController = navController)
    }

    composable(moe.susil.sonora.ui.screens.gesture.MotionCurvesRoute) {
        moe.susil.sonora.ui.screens.gesture.MotionCurvesScreen(navController = navController)
    }

    settingsGridComposable("audio_lab") {
        moe.susil.sonora.ui.screens.audiolab.AudioLabScreen(navController = navController)
    }

    composable("audio_fx") {
        moe.susil.sonora.ui.screens.audiolab.AudioFxScreen(navController = navController)
    }

    composable("audio_stage") {
        moe.susil.sonora.ui.screens.audiolab.stage.StageScreen(navController = navController)
    }

    composable("audio_mixer") {
        moe.susil.sonora.ui.screens.audiolab.mixer.MixerScreen(navController = navController)
    }

    composable("audio_mixer_bus/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
        moe.susil.sonora.ui.screens.audiolab.mixer.BusScreen(navController = navController, busId = entry.arguments?.getInt("id") ?: 0)
    }

    composable("audio_liveprog/{uid}", arguments = listOf(navArgument("uid") { type = NavType.LongType })) { entry ->
        moe.susil.sonora.ui.screens.audiolab.mixer.LiveprogEditorScreen(navController = navController, uid = entry.arguments?.getLong("uid") ?: 0L)
    }

    settingsGridComposable("audio_quality") {
        moe.susil.sonora.ui.screens.audiolab.AudioQualityScreen(navController = navController)
    }

    composable("audio_pass") {
        moe.susil.sonora.ui.screens.audiolab.AudioPassScreen(navController = navController)
    }

    settingsGridComposable(moe.susil.sonora.ui.screens.settings.modules.ModulesRoute) {
        moe.susil.sonora.ui.screens.settings.modules.ModulesScreen(navController = navController)
    }
    // one shelf of the module manager
    composable(
        route = moe.susil.sonora.ui.screens.settings.modules.ModuleCategoryRoutePattern,
        arguments = listOf(navArgument("id") { type = NavType.StringType }),
    ) { entry ->
        moe.susil.sonora.ui.screens.settings.modules.ModuleCategoryScreen(
            navController = navController,
            category = moe.susil.sonora.modules.ModuleCategory.fromWire(entry.arguments?.getString("id")) ?: moe.susil.sonora.modules.ModuleCategory.Sources,
        )
    }
    // the node editor, opened on one slot's node when a setting sent us here
    settingsGridComposable(
        route = moe.susil.sonora.ui.screens.settings.appmanager.AppManagerRoutePattern,
        arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { entry ->
        moe.susil.sonora.ui.screens.settings.appmanager.AppManagerScreen(
            navController = navController,
            focus = moe.susil.sonora.modules.graph.Slot.fromWire(entry.arguments?.getString("focus")),
        )
    }
    // expands from the Module store card in Settings grid, and also acts as a cover source when a module opens its store page
    settingsGridComposable(
        route = moe.susil.sonora.ui.screens.settings.modules.ModuleBrowserRoute,
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) },
        popEnterTransition = { coverReturnFrom(targetState.id, initialState.destination.route) },
    ) {
        moe.susil.sonora.ui.screens.settings.modules.ModuleBrowserScreen(navController = navController)
    }
    // one of the store's charts on its own page, on the store's own list so it never asks the feed again
    coverSourceComposable(
        route = moe.susil.sonora.ui.screens.settings.modules.ModuleChartRoutePattern,
        arguments = listOf(
            navArgument("chart") { type = NavType.StringType },
            navArgument("kind") { type = NavType.StringType; nullable = true; defaultValue = null },
        ),
    ) { entry ->
        val browser = remember(entry) { navController.getBackStackEntry(moe.susil.sonora.ui.screens.settings.modules.ModuleBrowserRoute) }
        moe.susil.sonora.ui.screens.settings.modules.ModuleChartScreen(
            navController = navController,
            chart = moe.susil.sonora.modules.browser.StoreChart.fromWire(entry.arguments?.getString("chart"))
                ?: moe.susil.sonora.modules.browser.StoreChart.Popular,
            viewModel = hiltViewModel(browser),
            kind = moe.susil.sonora.modules.browser.FeedKind.entries.firstOrNull { it.name == entry.arguments?.getString("kind") },
        )
    }
    // a ranking's page: its leader, then each type's top three, each with its own ranked list
    coverSourceComposable(
        route = moe.susil.sonora.ui.screens.settings.modules.ModuleRankingRoutePattern,
        arguments = listOf(navArgument("chart") { type = NavType.StringType }),
    ) { entry ->
        val browser = remember(entry) { navController.getBackStackEntry(moe.susil.sonora.ui.screens.settings.modules.ModuleBrowserRoute) }
        moe.susil.sonora.ui.screens.settings.modules.ModuleRankingScreen(
            navController = navController,
            chart = moe.susil.sonora.modules.browser.StoreChart.fromWire(entry.arguments?.getString("chart"))
                ?: moe.susil.sonora.modules.browser.StoreChart.Trending,
            viewModel = hiltViewModel(browser),
        )
    }
    composable(
        route = moe.susil.sonora.ui.screens.settings.modules.ModuleStoreRoutePattern,
        arguments = listOf(navArgument("post") { type = NavType.StringType }),
        enterTransition = CoverEnter,
        popExitTransition = CoverPopExit,
    ) { entry ->
        // the store page borrows the browser's list, so opening a module never waits on the feed again
        val browser = remember(entry) { navController.getBackStackEntry(moe.susil.sonora.ui.screens.settings.modules.ModuleBrowserRoute) }
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            moe.susil.sonora.ui.screens.settings.modules.ModuleStoreScreen(
                navController = navController,
                post = entry.arguments?.getString("post").orEmpty(),
                viewModel = hiltViewModel(browser),
            )
        }
    }

    composable(
        route = moe.susil.sonora.ui.screens.settings.modules.ModuleRoutePattern,
        arguments = listOf(navArgument("id") { type = NavType.StringType }),
    ) { entry ->
        moe.susil.sonora.ui.screens.settings.modules.ModuleScreen(
            navController = navController,
            id = entry.arguments?.getString("id").orEmpty(),
        )
    }

    settingsGridComposable(
        route = moe.susil.sonora.ui.screens.settings.modules.ModulePageRoutePattern,
        arguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("page") { type = NavType.StringType }),
    ) { entry ->
        moe.susil.sonora.ui.screens.settings.modules.ModulePageScreen(
            navController = navController,
            id = entry.arguments?.getString("id").orEmpty(),
            pageId = entry.arguments?.getString("page").orEmpty(),
        )
    }

    composable(
        route = "browse/{browseId}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
            }
        )
    ) {
        BrowseScreen(
            navController,
            scrollBehavior,
            it.arguments?.getString("browseId")
        )
    }

    composable(
        route = "search/{query}?provider={provider}",
        arguments = listOf(
            navArgument("provider") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
            navArgument("query") {
                type = NavType.StringType
            },
        ),
        enterTransition = {
            fadeIn(MotionGroup.PAGES.tween(250))
        },
        exitTransition = {
            when {
                targetState.destination.route.opensFromCover() -> libraryExitTo(initialState.id, targetState.destination.route)
                targetState.destination.route?.startsWith("search/") == true -> fadeOut(MotionGroup.PAGES.tween(200))
                else -> fadeOut(MotionGroup.PAGES.tween(200)) + slideOutHorizontally { -it / 2 }
            }
        },
        popEnterTransition = {
            when {
                initialState.destination.route.opensFromCover() -> coverReturnFrom(targetState.id, initialState.destination.route)
                initialState.destination.route?.startsWith("search/") == true -> fadeIn(MotionGroup.PAGES.tween(250))
                else -> fadeIn(MotionGroup.PAGES.tween(250)) + slideInHorizontally { -it / 2 }
            }
        },
        popExitTransition = {
            fadeOut(MotionGroup.PAGES.tween(200))
        },
    ) {
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            OnlineSearchResult(navController)
        }
    }

    composable(
        route = "album/{albumId}",
        arguments = listOf(
            navArgument("albumId") {
                type = NavType.StringType
            },
        ),

        enterTransition = CoverEnter,
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) ?: fadeOut(MotionGroup.PAGES.tween(200)) },
        popEnterTransition = { coverReturnFrom(targetState.id, initialState.destination.route) ?: fadeIn(MotionGroup.PAGES.tween(300)) },

        popExitTransition = CoverPopExit,
    ) {
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            AlbumScreen(navController, scrollBehavior)
        }
    }

    coverSourceComposable(
        route = "artist/{artistId}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) {
        ArtistScreen(navController, scrollBehavior)
    }

    coverSourceComposable(
        route = "artist/{artistId}/songs",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) {
        ArtistSongsScreen(navController, scrollBehavior)
    }

    coverSourceComposable(
        route = "artist/{artistId}/albums",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            }
        )
    ) {
        ArtistAlbumsScreen(navController, scrollBehavior)
    }

    // "similar to <artist>": the artists, playlists and songs around one artist, from its page
    coverSourceComposable(
        route = "artist/{artistId}/similar",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) {
        moe.susil.sonora.ui.screens.artist.ArtistSimilarScreen(navController)
    }

    coverSourceComposable(
        route = "artist/{artistId}/items?browseId={browseId}?params={params}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        ArtistItemsScreen(navController, scrollBehavior)
    }

    composable(
        route = "online_playlist/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
        enterTransition = CoverEnter,
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) ?: fadeOut(MotionGroup.PAGES.tween(200)) },
        popEnterTransition = { coverReturnFrom(targetState.id, initialState.destination.route) ?: fadeIn(MotionGroup.PAGES.tween(300)) },

        popExitTransition = CoverPopExit,
    ) {
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            OnlinePlaylistScreen(navController, scrollBehavior)
        }
    }

    composable(
        route = "local_playlist/{playlistId}?mixIt={mixIt}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
            navArgument("mixIt") {
                type = NavType.BoolType
                defaultValue = false
            },
        ),
        enterTransition = CoverEnter,
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) ?: fadeOut(MotionGroup.PAGES.tween(200)) },
        popEnterTransition = { coverReturnFrom(targetState.id, initialState.destination.route) ?: fadeIn(MotionGroup.PAGES.tween(300)) },

        popExitTransition = CoverPopExit,
    ) {
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            LocalPlaylistScreen(navController, scrollBehavior)
        }
    }

    composable(
        route = "auto_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
        enterTransition = CoverEnter,
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) ?: fadeOut(MotionGroup.PAGES.tween(200)) },
        popEnterTransition = { coverReturnFrom(targetState.id, initialState.destination.route) ?: fadeIn(MotionGroup.PAGES.tween(300)) },

        popExitTransition = CoverPopExit,
    ) {
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            AutoPlaylistScreen(navController, scrollBehavior)
        }
    }

    composable(
        route = "cache_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
    ) {
        CachePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "top_playlist/{top}",
        arguments = listOf(
            navArgument("top") {
                type = NavType.StringType
            },
        ),
    ) {
        TopPlaylistScreen(navController, scrollBehavior)
    }

    coverSourceComposable(
        route = "genre/{browseId}?params={params}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = false)
        val useDarkTheme = ForceDarkTheme
        GenreScreen(
            navController = navController,
            pureBlack = remember(pureBlackEnabled, useDarkTheme) {
                pureBlackEnabled && useDarkTheme
            },
        )
    }

    composable(
        route = "youtube_browse/{browseId}?params={params}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        YouTubeBrowseScreen(navController)
    }

    coverSourceComposable("library/albums") {
        moe.susil.sonora.ui.screens.library.LibraryAlbumsScreen(navController = navController)
    }

    coverSourceComposable("library/artists") {
        moe.susil.sonora.ui.screens.library.LibraryArtistsScreen(navController = navController)
    }
}
