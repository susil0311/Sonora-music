package moe.susil.sonora.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** Shared visual dimensions for artwork, inputs and compact chrome. */
object MidnightTokens {
    val artworkRadius = 16.dp
    val thumbnailRadius = 10.dp
    val cardRadius = 22.dp
    val chromeRadius = 20.dp
    val fieldRadius = 14.dp
    val sheetRadius = 28.dp
    val miniPlayerArtworkSize = 40.dp
    val miniPlayerControlSize = 48.dp
    val miniPlayerProgressHeight = 2.dp

    // A small brand accent, never a replacement for the artwork palette or
    // neutral transport. Both shades are readable on their base surfaces.
    val crimsonDark = Color(0xFFE46B85)
    val crimsonLight = Color(0xFF9B264A)
    fun brandAccent(background: Color): Color {
        val lightSurface = background.luminance() >= .5f
        val preferred = if (lightSurface) crimsonLight else crimsonDark
        val alternate = if (lightSurface) crimsonDark else crimsonLight
        if (midnightContrast(preferred, background) >= 4.5f) return preferred
        if (midnightContrast(alternate, background) >= 4.5f) return alternate
        // Mixed or artwork-tinted surfaces sometimes need neutral ink for legibility.
        return if (midnightContrast(Color.White, background) >= midnightContrast(Color.Black, background))
            Color.White else Color.Black
    }

    // Neutral Midnight surfaces shared by dark-only player chrome and drawers.
    val darkBackground = Color(0xFF0D0D0F)
    val darkSurface = Color(0xFF17171A)
    val darkSurfaceElevated = Color(0xFF1C1C20)
    val darkSurfaceHigh = Color(0xFF232327)
    val darkSurfaceFocused = Color(0xFF28282D)

    val shelfSpacing = 24.dp
    val compactShelfSpacing = 12.dp
    const val quickMotionMs = 180
    const val standardMotionMs = 280
    const val paletteMotionMs = 260
}

/** Contrast of opaque UI colors in linear relative luminance. */
internal fun midnightContrast(foreground: Color, background: Color): Float {
    val a = foreground.luminance()
    val b = background.luminance()
    return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
}
