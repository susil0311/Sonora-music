package moe.susil.sonora.ui.navigation

import android.os.Bundle
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import moe.susil.sonora.data.model.BrowseType
import moe.susil.sonora.data.model.DetailPage
import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.UiState
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.ui.MainViewModel
import moe.susil.sonora.ui.screens.SettingsCategory
import moe.susil.sonora.ui.screens.SettingsChoiceKind

private const val MAX_DEPTH = 16
private const val RESTORE_TIMEOUT_MS = 6_000L

private fun owner(viewModel: MainViewModel): String {
    val identity = listOf(
        viewModel.activeAccountId.value.orEmpty(),
        viewModel.activeProfileId.value.orEmpty(),
        AppSettings.spotifySpdcToken.value,
    ).joinToString("\u0000")
    return java.security.MessageDigest.getInstance("SHA-256")
        .digest(identity.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}

private fun routeName(route: AppRoute): String = when (route) {
    AppRoute.Settings -> "settings"
    AppRoute.AccountScrobbling -> "account"
    AppRoute.Sources -> "sources"
    AppRoute.ListenTogether -> "together"
    AppRoute.WearOs -> "wear"
    AppRoute.Connect -> "connect"
    AppRoute.Equalizer -> "equalizer"
    AppRoute.Replay -> "replay"
    AppRoute.History -> "history"
    AppRoute.Discord -> "discord"
    AppRoute.Spotify -> "spotify"
    AppRoute.Downloads -> "downloads"
    AppRoute.DriveBackup -> "drive"
    AppRoute.DriveDevices -> "devices"
    AppRoute.Moods -> "moods"
    AppRoute.EqualizerPresets -> "presets"
    AppRoute.About -> "about"
    AppRoute.Support -> "support"
    is AppRoute.SettingsSection -> "section"
    is AppRoute.SettingsChoice -> "choice"
    is AppRoute.LibraryShowAll -> "libraryShelf"
    is AppRoute.ArtistShelf -> "artistShelf"
}

private fun encodeRoute(entry: RouteEntry, details: List<DetailPage>) = Bundle().apply {
    putLong("id", entry.id)
    putInt("depth", entry.detailDepth)
    putString("kind", routeName(entry.route))
    when (val route = entry.route) {
        is AppRoute.SettingsSection -> putString("value", route.category.name)
        is AppRoute.SettingsChoice -> putString("value", route.choice.name)
        is AppRoute.LibraryShowAll -> putString("value", route.shelf.title.take(300))
        is AppRoute.ArtistShelf -> {
            putString("value", route.shelf.title.take(300))
            putString("browse", route.browseId)
            val page = details.getOrNull(entry.detailDepth - 1)
            putInt("index", page?.sections?.indexOf(route.shelf) ?: -1)
        }
        else -> Unit
    }
}

private suspend fun resolveRoute(bundle: Bundle, viewModel: MainViewModel): AppRoute? {
    val value = bundle.getString("value")
    return when (bundle.getString("kind")) {
        "settings" -> AppRoute.Settings
        "account" -> AppRoute.AccountScrobbling
        "sources" -> AppRoute.Sources
        "together" -> AppRoute.ListenTogether
        "wear" -> AppRoute.WearOs
        "connect" -> AppRoute.Connect
        "equalizer" -> AppRoute.Equalizer
        "replay" -> AppRoute.Replay
        "history" -> AppRoute.History
        "discord" -> AppRoute.Discord
        "spotify" -> AppRoute.Spotify
        "downloads" -> AppRoute.Downloads
        "drive" -> AppRoute.DriveBackup
        "devices" -> AppRoute.DriveDevices
        "moods" -> AppRoute.Moods
        "presets" -> AppRoute.EqualizerPresets
        "about" -> AppRoute.About
        "support" -> AppRoute.Support
        "section" -> SettingsCategory.entries.firstOrNull { it.name == value }?.let { AppRoute.SettingsSection(it) }
        "choice" -> SettingsChoiceKind.entries.firstOrNull { it.name == value }?.let { AppRoute.SettingsChoice(it) }
        "artistShelf" -> {
            val page = viewModel.detailStack.value.lastOrNull()?.takeIf { it.browseId == bundle.getString("browse") }
            val shelf = page?.sections?.getOrNull(bundle.getInt("index", -1))?.takeIf { it.title == value }
                ?: page?.sections?.filter { it.title == value }?.singleOrNull()
            if (page != null && shelf != null) AppRoute.ArtistShelf(page.browseId, shelf) else null
        }
        "libraryShelf" -> {
            if (value == null) null else if (
                value == moe.susil.sonora.data.YtMusicRepository.PLAYLISTS_SHELF ||
                value == moe.susil.sonora.data.YtMusicRepository.ARTISTS_SHELF
            ) {
                // These two shelves are already rehydrated by the Library UI.
                AppRoute.LibraryShowAll(HomeShelf(value, emptyList()))
            } else {
                viewModel.onLibraryShown()
                val state = withTimeoutOrNull(RESTORE_TIMEOUT_MS) {
                    viewModel.library.first { it !is UiState.Loading }
                }
                (state as? UiState.Success)?.data?.shelves?.filter { it.title == value }?.singleOrNull()
                    ?.let { AppRoute.LibraryShowAll(it) }
            }
        }
        else -> null
    }
}

@Suppress("DEPRECATION")
private suspend fun restore(
    saved: Bundle,
    viewModel: MainViewModel,
    detailListStates: MutableMap<String, LazyListState>,
) {
    val expectedOwner = owner(viewModel)
    if (saved.getString("owner") != expectedOwner) return
    val navigator = viewModel.navigator
    if (navigator.entries.isNotEmpty() || viewModel.detailStack.value.isNotEmpty()) return
    val details = saved.getParcelableArrayList<Bundle>("details").orEmpty().take(MAX_DEPTH)
    val routes = saved.getParcelableArrayList<Bundle>("routes").orEmpty().take(MAX_DEPTH * 2)
    var routeIndex = 0
    for (depth in 0..details.size) {
        if (owner(viewModel) != expectedOwner || viewModel.detailStack.value.size != depth) return
        while (routeIndex < routes.size && routes[routeIndex].getInt("depth", -1) == depth) {
            val entry = routes[routeIndex++]
            val route = resolveRoute(entry, viewModel) ?: return
            if (owner(viewModel) != expectedOwner || viewModel.detailStack.value.size != depth ||
                navigator.entries.size != routeIndex - 1
            ) return
            if (!navigator.restoreEntry(entry.getLong("id"), route, depth)) return
        }
        if (depth == details.size) break
        val descriptor = details[depth]
        val id = descriptor.getString("browse")?.takeIf { it.isNotBlank() && it.length <= 2048 } ?: return
        val type = BrowseType.entries.firstOrNull { it.name == descriptor.getString("type") } ?: return
        detailListStates[id] = LazyListState(
            descriptor.getInt("position").coerceAtLeast(0), descriptor.getInt("offset").coerceAtLeast(0),
        )
        viewModel.openDetail(id, "", type = type)
        val opened = withTimeoutOrNull(RESTORE_TIMEOUT_MS) {
            viewModel.detailStack.first { stack ->
                stack.size != depth + 1 ||
                    stack.lastOrNull()?.browseId != id ||
                    stack.lastOrNull()?.songs !is UiState.Loading
            }
        } ?: return
        if (opened.size != depth + 1 || opened.lastOrNull()?.browseId != id) return
        // Leave a retryable offline/error page visible; do not reopen private
        // or inaccessible descendants under it.
        val page = opened.last()
        if (page.songs is UiState.Error && page.sections.isEmpty()) return
    }
}

/**
 * Save IDs and small route descriptors only, not entire shelves or tokens.
 * Keeping this in a separate composable also keeps the already-large shell
 * from owning another set of navigation effects.
 */
@OptIn(FlowPreview::class)
@Composable
internal fun PersistNavigation(
    viewModel: MainViewModel,
    detailListStates: MutableMap<String, LazyListState>,
    canRestore: Boolean,
) {
    var saved by rememberSaveable { mutableStateOf<Bundle?>(null) }
    var restoring by remember { mutableStateOf(true) }
    val details by viewModel.detailStack.collectAsStateWithLifecycle()
    val account by viewModel.activeAccountId.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfileId.collectAsStateWithLifecycle()
    val spotify by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()
    val navigator = viewModel.navigator
    val routes = navigator.entries.toList()

    LaunchedEffect(Unit) {
        try {
            if (canRestore) saved?.let { restore(it, viewModel, detailListStates) }
        } finally {
            restoring = false
        }
    }
    val descriptorIds = details.map { it.browseId to it.type }
    LaunchedEffect(restoring, descriptorIds, routes, account, profile, spotify) {
        if (restoring) return@LaunchedEffect
        // Account switches invalidate the prior snapshot. The app's own
        // current stacks determine which routes can subsequently be saved.
        val identity = owner(viewModel)
        snapshotFlow {
            details.take(MAX_DEPTH).map { page ->
                val state = detailListStates[page.browseId]
                Triple(page, state?.firstVisibleItemIndex ?: 0, state?.firstVisibleItemScrollOffset ?: 0)
            }
        }.debounce(180L).collect { anchors ->
            val savedDetails = anchors.mapTo(ArrayList()) { (page, position, offset) ->
                Bundle().apply {
                    putString("browse", page.browseId.take(2048))
                    putString("type", page.type.name)
                    putInt("position", position)
                    putInt("offset", offset)
                }
            }
            saved = Bundle().apply {
                putString("owner", identity)
                putParcelableArrayList("details", savedDetails)
                putParcelableArrayList("routes", routes.filter { it.detailDepth <= savedDetails.size }
                    .take(MAX_DEPTH * 2).mapTo(ArrayList()) { encodeRoute(it, details) })
            }
        }
    }
}
