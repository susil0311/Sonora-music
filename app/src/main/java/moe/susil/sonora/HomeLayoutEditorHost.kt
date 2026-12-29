package moe.susil.sonora

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.data.model.HomeLayout
import moe.susil.sonora.data.model.prioritizeHomeSections
import moe.susil.sonora.data.model.HomeSectionPref
import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.UiState
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.ui.screens.isSpeedDialSource
import moe.susil.sonora.ui.components.HomeLayoutDialog
import moe.susil.sonora.data.YtMusicRepository
import dev.chrisbanes.haze.HazeState

@Composable
internal fun HomeLayoutEditorHost(
    state: UiState<List<HomeShelf>>,
    includeTopPicks: Boolean,
    includeMoods: Boolean,
    hazeState: HazeState,
    onDismiss: () -> Unit,
) {
    // Titles here are only ever seen in the editor, so they use the app's
    // language even when YouTube names a shelf in another.
    val topPicksTitle = stringResource(R.string.home_section_top_picks)
    val moodsTitle = stringResource(R.string.find_your_mood)
    val recentsTitle = stringResource(R.string.shelf_recents)
    val speedDialEnabled by AppSettings.homeSpeedDial.collectAsStateWithLifecycle()
    val speedDialTitle = stringResource(R.string.speed_dial).takeIf { speedDialEnabled }
    val sections = remember(state, includeTopPicks, includeMoods, topPicksTitle, moodsTitle, recentsTitle, speedDialTitle) {
        homeSectionsFor(
            state = state,
            topPicksTitle = topPicksTitle,
            moodsTitle = moodsTitle,
            recentsTitle = recentsTitle,
            includeTopPicks = includeTopPicks,
            includeMoods = includeMoods,
            speedDialTitle = speedDialTitle,
        )
    }
    BackHandler(onBack = onDismiss)
    HomeLayoutDialog(sections = sections, hazeState = hazeState, onDismiss = onDismiss)
}

/**
 * The Home rows as the feed would draw them, for [HomeLayoutDialog].
 *
 * Held outside the composition because the app host is already at the JVM's
 * method-size limit; the editor only ever needs the keys and readable titles,
 * not the row contents.
 */
private fun homeSectionsFor(
    state: UiState<List<HomeShelf>>,
    topPicksTitle: String,
    moodsTitle: String,
    recentsTitle: String,
    includeTopPicks: Boolean,
    includeMoods: Boolean,
    /**
     * Speed dial's title while it is switched on, else null. Its shelf is then
     * listed under that name, as Home shows it, rather than YouTube's.
     */
    speedDialTitle: String? = null,
): List<HomeSectionPref> {
    val shelves = (state as? UiState.Success)?.data.orEmpty()
    val speedDialShelf = speedDialTitle?.let {
        shelves.firstOrNull { shelf -> isSpeedDialSource(shelf.title) && shelf.items.isNotEmpty() }
    }
    val speedDialKey = speedDialShelf?.let { HomeLayout.keyForShelf(it.title, YtMusicRepository.RECENT_TITLE) }
    return buildList {
        if (includeTopPicks) add(HomeSectionPref(HomeLayout.TOP_PICKS, topPicksTitle))
        shelves.forEachIndexed { index, shelf ->
            val key = HomeLayout.keyForShelf(shelf.title, YtMusicRepository.RECENT_TITLE)
            val title = when {
                shelf === speedDialShelf -> speedDialTitle ?: shelf.title
                key == HomeLayout.RECENTS -> recentsTitle
                else -> shelf.title
            }
            add(HomeSectionPref(key, title))
            if (index == 0 && includeMoods) {
                add(HomeSectionPref(HomeLayout.FIND_YOUR_MOOD, moodsTitle))
            }
        }
        if (shelves.isEmpty() && includeMoods) {
            add(HomeSectionPref(HomeLayout.FIND_YOUR_MOOD, moodsTitle))
        }
    }.distinctBy { it.key }.prioritizeHomeSections(speedDialKey)
}
