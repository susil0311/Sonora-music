package moe.susil.sonora.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Scoped to dark Midnight, including the black OLED variant. */
val LocalNocturne = staticCompositionLocalOf { false }

object Nocturne {
    val ink = Color(0xFF080808)
    val graphite = Color(0xFF151515)
    val ivory = Color(0xFFFAF9F6)
    val champagne = Color(0xFFF5D69A)
    val muted = Color(0xFFB9B6B0)
    val glass = graphite.copy(alpha = .82f)
    val rim = ivory.copy(alpha = .15f)
    val selection = champagne.copy(alpha = .12f)
    val dialRadius = 9.dp
}
