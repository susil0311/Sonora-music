// where the app manager lives, and a way in that opens it on one slot's node

package moe.susil.sonora.ui.screens.settings.appmanager

import moe.susil.sonora.modules.graph.Slot

const val AppManagerRoute = "app_manager"
const val AppManagerRoutePattern = "$AppManagerRoute?focus={focus}"

fun appManagerRoute(focus: Slot? = null): String = if (focus == null) AppManagerRoute else "$AppManagerRoute?focus=${focus.wire}"
