// fallback route wrapper for the active listen 2gather room; main flow renders inside a mochy sheet

package moe.susil.sonora.ui.screens.together

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import moe.susil.sonora.ui.component.LocalMenuState
import moe.susil.sonora.ui.utils.stableStatusBars

@Composable
fun RoomScreen(navController: NavController) {
    val menuState = LocalMenuState.current
    val top = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize().background(TogetherColors.Room).padding(top = top)) {
        RoomSheetBody(
            popup = menuState,
            inSheet = false,
            navController = navController,
            onClose = { navController.navigateUp() },
        )
    }
}
