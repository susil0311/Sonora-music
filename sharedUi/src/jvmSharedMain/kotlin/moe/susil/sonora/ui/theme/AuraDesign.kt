package moe.susil.sonora.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/** Only the Android Aura shell opts in; other shared UI hosts retain their own styling. */
val LocalAuraDesign = compositionLocalOf { false }
val LocalAuraDisplayFamily = compositionLocalOf<FontFamily?> { null }

object AuraMetrics {
    val navigationRadius = 22.dp
    val miniPlayerRadius = 20.dp
    val miniPlayerArtwork = 46.dp
    val miniPlayerArtworkRadius = 12.dp
    val heroRadius = 24.dp
    val artworkRadius = 18.dp
}
