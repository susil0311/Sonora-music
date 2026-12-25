package moe.susil.sonora.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrutalistDesignTokensTest {
    private val tokens = BrutalistDesignTokens
    private val surfaces = listOf(
        Color(0xFF0B0B0B),
        Color.Black,
        Color(0xFFF5F0E6),
        Color(0xFFF2ECE0),
    )

    @Test
    fun neutralBrandAccentContrastsOnDarkAndPaper() {
        assertEquals(Color(0xFFF4F2EC), tokens.accentDark)
        assertEquals(Color(0xFF111111), tokens.accentLight)
        for (surface in surfaces) {
            assertTrue(midnightContrast(tokens.brandAccent(surface), surface) >= 4.5f)
        }
    }

    @Test
    fun everyAccentHasReadableInk() {
        for (surface in surfaces) {
            val fills = (0..5).map { tokens.brutalistAccentAt(it, surface) } +
                listOf(tokens.accentDark, tokens.accentLight, tokens.brutalistPink,
                    tokens.brutalistSky, tokens.brutalistYellow, tokens.brutalistMint(surface))
            for (fill in fills) {
                assertTrue("Ink must contrast against $fill",
                    midnightContrast(tokens.brutalistOnAccent(fill), fill) >= 4.5f)
            }
        }
    }

    @Test
    fun readableAccentsWorkAsTextOnDarkAndPaperSurfaces() {
        for (surface in surfaces) {
            for (i in 0..5) {
                val accent = tokens.brutalistAccentAt(i, surface)
                val readable = tokens.brutalistReadableAccent(accent, surface)
                assertTrue("Text must contrast against $surface",
                    midnightContrast(readable, surface) >= 4.5f)
            }
        }
    }

    @Test
    fun inkHandlesIntermediateLuminance() {
        for (gray in 0..255) {
            val fill = Color(gray / 255f, gray / 255f, gray / 255f)
            assertTrue(midnightContrast(tokens.brutalistOnAccent(fill), fill) >= 4.5f)
        }
        assertEquals(Color(0xFF111111), tokens.brutalistOnAccent(tokens.brutalistSky))
    }

    @Test
    fun foldingNavigationAndBlurAreIndependent() {
        assertTrue(tokens.foldingNavigationEnabled(false))
        assertTrue(tokens.foldingNavigationEnabled(true))
        assertTrue(tokens.reduceDynamicBlur(false))
        assertTrue(tokens.reduceDynamicBlur(true))

        assertFalse(MidnightDesignTokens.foldingNavigationEnabled(false))
        assertTrue(MidnightDesignTokens.foldingNavigationEnabled(true))
        assertFalse(MidnightDesignTokens.reduceDynamicBlur(false))
        assertTrue(MidnightDesignTokens.reduceDynamicBlur(true))
    }
}
