// fallback route wrapper for listen 2gather hub; main entry opens directly as a mochy sheet

package moe.susil.sonora.ui.screens.together

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import moe.susil.sonora.di.SocialsEntryPoint
import moe.susil.sonora.ui.component.LocalMenuState
import moe.susil.sonora.ui.utils.stableStatusBars
import dagger.hilt.android.EntryPointAccessors

@Composable
fun ListenTogetherScreen(navController: NavController, local: Boolean) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val together = remember { EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java).together() }
    val room by together.room.collectAsState()

    LaunchedEffect(room != null) {
        if (room != null) navController.navigate(TogetherRoutes.Room)
    }

    val top = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize().background(TogetherColors.Sheet).padding(top = top)) {
        ListenTogetherHubBody(
            local = local,
            inSheet = false,
            onBack = { navController.navigateUp() },
            onOpenServers = { menuState.showTogetherServersSheet() },
            onJoin = { navController.navigate(TogetherRoutes.join(local)) },
            onCreate = { navController.navigate(TogetherRoutes.create(local)) },
        )
    }
}
