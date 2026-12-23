package moe.susil.sonora

import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.ui.navigation.AppDestination
import moe.susil.sonora.ui.navigation.AppRoute
import moe.susil.sonora.ui.navigation.NavigationMotion
import moe.susil.sonora.ui.navigation.RouteEntry
import moe.susil.sonora.ui.navigation.navigationMotion
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationMotionTest {
    private val home = AppDestination.Tab(0)
    private val library = AppDestination.Tab(3)
    private val settings = AppDestination.Route(RouteEntry(1, AppRoute.Settings, 0))
    private val sources = AppDestination.Route(RouteEntry(2, AppRoute.Sources, 0))
    private val album = AppDestination.Release("album")
    private val artist = AppDestination.Release("artist")

    private fun motion(from: AppDestination, to: AppDestination, vararg live: AppDestination) =
        navigationMotion(from, to, live.map { it.key }, library.index)

    @Test fun tabsAndLibraryGridUseTabMotion() {
        val grid = AppDestination.Route(RouteEntry(3, AppRoute.LibraryShowAll(HomeShelf("Playlists", emptyList())), 0))
        assertEquals(NavigationMotion.TAB, motion(home, library))
        assertEquals(NavigationMotion.TAB, motion(library, grid, grid))
        assertEquals(NavigationMotion.TAB, motion(grid, library))
    }

    @Test fun nestedSettingsPagesAnimateBackWhenPopped() {
        assertEquals(NavigationMotion.FORWARD, motion(home, settings, settings))
        assertEquals(NavigationMotion.FORWARD, motion(settings, sources, settings, sources))
        assertEquals(NavigationMotion.BACK, motion(sources, settings, settings))
        assertEquals(NavigationMotion.BACK, motion(settings, home))
    }

    @Test fun releasesAndRoutesUseTheSameBackDirection() {
        assertEquals(NavigationMotion.FORWARD, motion(artist, album, artist, album))
        assertEquals(NavigationMotion.BACK, motion(album, artist, artist))
        assertEquals(NavigationMotion.FORWARD, motion(album, settings, album, settings))
        assertEquals(NavigationMotion.BACK, motion(settings, album, album))
    }
}
