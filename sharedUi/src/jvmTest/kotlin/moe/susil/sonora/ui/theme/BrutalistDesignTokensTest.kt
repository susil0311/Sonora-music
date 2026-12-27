package moe.susil.sonora.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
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
    fun darkVariantsSoftenChromeWithoutChangingPaperOrPlaybackTokens() {
        val paper = Color(0xFFF5F0E6)
        assertEquals(2.dp, tokens.borderWidth)
        assertEquals(4.dp, tokens.hardShadowOffset)
        assertEquals(Color(0xFFFFE600), tokens.brutalistAccentAt(0, paper))
        assertFalse(tokens.mutedBrutalistAccents)

        for (dark in listOf(BrutalistDarkDesignTokens, BrutalistAmoledDesignTokens)) {
            assertTrue(dark.isBrutalist)
            assertTrue(dark.mutedBrutalistAccents)
            assertEquals(1.dp, dark.borderWidth)
            assertTrue(dark.hardShadowOffset < tokens.hardShadowOffset)
            assertEquals(tokens.accentDark, dark.accentDark)
            assertEquals(tokens.cardRadius, dark.cardRadius)
            assertTrue(dark.reduceDynamicBlur(false))
            for (surface in listOf(Color.Black, Color(0xFF101110), Color(0xFF20211E))) {
                val fills = (0..5).map { dark.brutalistAccentAt(it, surface) } +
                    listOf(dark.brutalistPink, dark.brutalistSky, dark.brutalistYellow, dark.brutalistMint(surface))
                for (fill in fills) {
                    assertTrue(midnightContrast(dark.brutalistOnAccent(fill), fill) >= 4.5f)
                    assertTrue(midnightContrast(dark.brutalistReadableAccent(fill, surface), surface) >= 4.5f)
                }
                assertTrue(dark.brutalistShadowAt(0, surface).alpha < 0.25f)
            }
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
    fun translucentTextIsCheckedAgainstItsActualComposite() {
        val paper = Color(0xFFF5F0E6)
        val dark = Color(0xFF101110)
        for ((surface, ink) in listOf(paper to Color.Black, dark to Color.White)) {
            val faintInk = ink.copy(alpha = 0.15f)
            val readable = tokens.brutalistReadableAccent(faintInk, surface)
            assertTrue(midnightContrast(readable.compositeOver(surface), surface) >= 4.5f)
            assertTrue(readable != faintInk)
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
    fun pureBlackQueueIsExclusiveToAmoledBrutalist() {
        assertTrue(BrutalistAmoledDesignTokens.pureBlackQueue)
        assertFalse(BrutalistDarkDesignTokens.pureBlackQueue)
        assertFalse(BrutalistDesignTokens.pureBlackQueue)
        assertFalse(MidnightDesignTokens.pureBlackQueue)
    }

    @Test
    fun optionalFloatingGlassRespectsPreferenceAndDeviceSupportInEveryStyle() {
        for (style in listOf(tokens, BrutalistDarkDesignTokens, BrutalistAmoledDesignTokens, MidnightDesignTokens)) {
            for (requested in listOf(false, true)) {
                for (supported in listOf(false, true)) {
                    for (reduced in listOf(false, true)) {
                        assertEquals(requested && supported && !reduced,
                            style.floatingGlassSamplesBackdrop(requested, supported, reduced))
                    }
                }
            }
            assertEquals(style.isBrutalist, style.reduceDynamicBlur(false))
            assertFalse(style.reduceDynamicBlur(false, floatingChrome = true))
            assertTrue(style.reduceDynamicBlur(true, floatingChrome = true))
        }
    }

    @Test
    fun pastelCardsAndSelectedSearchChipsHaveReadableInk() {
        val paper = Color(0xFFF5F0E6)
        for (index in 0..5) {
            val fill = tokens.brutalistCardFillAt(index, paper)
            assertTrue(midnightContrast(tokens.brutalistOnAccent(fill), fill) >= 4.5f)
        }
        assertTrue(midnightContrast(tokens.brutalistOnAccent(tokens.brutalistYellow), tokens.brutalistYellow) >= 4.5f)
        for (style in listOf(BrutalistDarkDesignTokens, BrutalistAmoledDesignTokens)) {
            val fill = style.brutalistMint(Color.Black)
            assertTrue(midnightContrast(style.brutalistOnAccent(fill), fill) >= 4.5f)
        }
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

    @Test
    fun dialAndTransportLabelsStayReadableAcrossPalettes() {
        for ((style, base) in listOf(
            BrutalistDesignTokens to Color(0xFFF5F0E6),
            BrutalistDarkDesignTokens to Color(0xFF101010),
            BrutalistAmoledDesignTokens to Color.Black,
        )) {
            val fills = (0..2).map { style.brutalistAccentAt(it, base) } +
                style.brutalistCardFillAt(3, base)
            for (fill in fills) {
                assertTrue(midnightContrast(style.brutalistOnAccent(fill), fill) >= 4.5f)
            }
        }
    }
}
