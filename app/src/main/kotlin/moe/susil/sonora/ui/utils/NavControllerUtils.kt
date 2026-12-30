// NavControllerUtils.kt

package moe.susil.sonora.ui.utils

import androidx.navigation.NavController
import moe.susil.sonora.ui.screens.Screens

fun NavController.backToMain() {
    val mainRoutes = Screens.MainScreens.map { it.route }

    while (previousBackStackEntry != null &&
        currentBackStackEntry?.destination?.route !in mainRoutes
    ) {
        popBackStack()
    }
}
