package moe.susil.sonora.ui.tv.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity

@Composable
internal fun tvWidth(): Int {
    val configuration = LocalConfiguration.current
    return (configuration.screenWidthDp * (configuration.densityDpi / 160f) / LocalDensity.current.density).toInt()
}

internal fun tvColumns(width: Int) = ((width - 76) / 158).coerceIn(3, 7)

internal fun tvEntryIndex(last: Int, first: Int, count: Int, visible: Boolean): Int =
    if (visible && last in 0 until count) last else first.coerceIn(0, (count - 1).coerceAtLeast(0))

internal fun tvTimeout(choice: Int) = when (choice) {
    0 -> 3_000L
    2 -> 10_000L
    else -> 5_000L
}
