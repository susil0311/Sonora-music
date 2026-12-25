package moe.susil.sonora.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import moe.susil.sonora.ui.theme.BrutalistDesignTokens
import moe.susil.sonora.ui.theme.midnightContrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IndustrialPlayerStyleTest {
    @Test
    fun transportKeysFitPortraitAndLandscapeWidths() {
        for (compact in listOf(false, true)) {
            for (width in 156..720) {
                val sizes = industrialTransportSizes(width.dp, compact)
                assertTrue("Play touch target at ${width}dp", sizes.play >= 48.dp)
                assertTrue("Skip touch target at ${width}dp", sizes.skip >= 48.dp)
                assertTrue("Keys fit at ${width}dp", sizes.play + sizes.skip * 2f <= width.dp - 12.dp + 0.01.dp)
                assertTrue("Play stays prominent at ${width}dp", sizes.play >= sizes.skip)
            }
        }
    }

    @Test
    fun queueSelectionAndSwipeActionsContrastOnFixedDarkSurfaces() {
        val style = IndustrialPlayerStyle
        assertTrue(midnightContrast(style.secondaryInk, style.panel) >= 4.5f)
        assertTrue(midnightContrast(style.signal, style.key) >= 4.5f)
        assertTrue(midnightContrast(style.shadow, style.signal) >= 4.5f)
        for (tint in listOf(style.signal, style.destructiveInk)) {
            val reveal = style.swipeBackground(tint)
            assertEquals(1f, reveal.alpha, 0.001f)
            assertTrue("Swipe icon must contrast against its reveal", midnightContrast(tint, reveal) >= 4.5f)
        }
    }

    @Test
    fun instrumentSurfacesHaveReadableTextAndControls() {
        val style = IndustrialPlayerStyle
        assertTrue(midnightContrast(style.ink, style.panel) >= 4.5f)
        assertTrue(midnightContrast(style.secondaryInk, style.panel) >= 4.5f)
        assertTrue(midnightContrast(style.ink, style.key) >= 4.5f)
        assertTrue(midnightContrast(style.rim, style.panel) >= 3f)
        assertEquals(BrutalistDesignTokens.accentDark, style.signal)
        val primaryInk: Color = BrutalistDesignTokens.brutalistOnAccent(style.signal)
        assertTrue(midnightContrast(style.signal, style.shadow) >= 4.5f)
        assertTrue(midnightContrast(primaryInk, style.signal) >= 4.5f)
    }
}
