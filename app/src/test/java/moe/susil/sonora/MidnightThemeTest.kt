package moe.susil.sonora

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import moe.susil.sonora.ui.theme.BrutalistAmoledColors
import moe.susil.sonora.ui.theme.BrutalistDarkColors
import moe.susil.sonora.ui.theme.BrutalistLightColors
import moe.susil.sonora.ui.theme.BrutalistDesignTokens
import moe.susil.sonora.ui.theme.MidnightDesignTokens
import moe.susil.sonora.ui.theme.AmoledColors
import moe.susil.sonora.ui.theme.MaterialYouDarkColors
import moe.susil.sonora.ui.theme.MaterialYouLightColors
import moe.susil.sonora.ui.theme.DarkColors
import moe.susil.sonora.ui.theme.LightColors
import moe.susil.sonora.ui.theme.MidnightTokens
import moe.susil.sonora.ui.theme.Nocturne
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MidnightThemeTest {
    private fun contrast(foreground: Color, background: Color): Float {
        val a = foreground.luminance()
        val b = background.luminance()
        return (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
    }

    @Test
    fun nocturneControlsStayReadableOnBrightArtwork() {
        for (scheme in listOf(DarkColors, AmoledColors)) {
            assertEquals(Nocturne.champagne, scheme.primary)
            assertTrue(contrast(scheme.onPrimary, scheme.primary) >= 4.5f)
        }
        val glass = Nocturne.glass.compositeOver(Color.White)
        val selected = Nocturne.selection.compositeOver(glass)
        assertTrue(contrast(Nocturne.champagne, selected) >= 4.5f)
        assertTrue(contrast(Nocturne.ivory.copy(alpha = .78f).compositeOver(glass), glass) >= 4.5f)
        assertEquals(Color.Black, AmoledColors.background)
    }

    @Test
    fun brandAccentRemainsReadableOnThemeSurfaces() {
        for (scheme in listOf(DarkColors, LightColors)) {
            for (surface in listOf(scheme.background, scheme.surface, scheme.surfaceContainerHigh)) {
                val accent = MidnightTokens.brandAccent(surface)
                assertTrue("Accent contrast on $surface", contrast(accent, surface) >= 4.5f)
            }
        }
    }

    @Test
    fun selectedNavigationAndPlayerControlsStayLegible() {
        for (scheme in listOf(DarkColors, LightColors, AmoledColors, MaterialYouDarkColors, MaterialYouLightColors)) {
            assertTrue(contrast(scheme.onSecondaryContainer, scheme.secondaryContainer) >= 4.5f)
            assertTrue(contrast(scheme.onPrimary, scheme.primary) >= 4.5f)
        }
        for (scheme in listOf(DarkColors, LightColors, AmoledColors)) {
            assertTrue(contrast(scheme.onSurfaceVariant, scheme.surfaceContainerHighest) >= 4.5f)
        }
    }

    @Test
    fun metadataReadsOnSettingsAndRoomSurfaces() {
        for (scheme in listOf(DarkColors, LightColors)) {
            for (surface in listOf(scheme.background, scheme.surface, scheme.surfaceContainer)) {
                assertTrue(contrast(scheme.onSurfaceVariant, surface) >= 4.5f)
                assertTrue(contrast(scheme.onSurface, surface) >= 4.5f)
            }
        }
    }

    @Test
    fun brutalistMaterialAndAccentColorsRemainReadable() {
        for (scheme in listOf(BrutalistLightColors, BrutalistDarkColors, BrutalistAmoledColors)) {
            assertTrue(contrast(scheme.onPrimary, scheme.primary) >= 4.5f)
            assertTrue(contrast(scheme.onTertiary, scheme.tertiary) >= 4.5f)
            for (surface in listOf(scheme.background, scheme.surface, scheme.surfaceContainer)) {
                assertTrue(contrast(scheme.primary, surface) >= 4.5f)
                for (index in 0..5) {
                    val accent = BrutalistDesignTokens.brutalistAccentAt(index, surface)
                    assertTrue(contrast(BrutalistDesignTokens.brutalistOnAccent(accent), accent) >= 4.5f)
                    assertTrue(contrast(BrutalistDesignTokens.brutalistReadableAccent(accent, surface), surface) >= 4.5f)
                }
            }
        }
    }

    @Test
    fun industrialSurfacesSeparateWithReadableGrayOutlines() {
        assertEquals(Color.Black, BrutalistAmoledColors.background)
        assertEquals(Color(0xFFF5F0E6), BrutalistLightColors.background)
        assertEquals(Color(0xFF111111), BrutalistLightColors.outline)
        for (scheme in listOf(BrutalistDarkColors, BrutalistAmoledColors)) {
            assertTrue(scheme.surface.luminance() > scheme.background.luminance())
            assertTrue(scheme.surfaceContainerHighest.luminance() > scheme.surface.luminance())
            for (surface in listOf(scheme.background, scheme.surface, scheme.surfaceContainer,
                scheme.surfaceContainerHigh, scheme.surfaceContainerHighest)) {
                assertTrue(contrast(scheme.onSurface, surface) >= 4.5f)
                assertTrue(contrast(scheme.onSurfaceVariant, surface) >= 4.5f)
                assertTrue(contrast(scheme.outline, surface) >= 3f)
            }
        }
    }

    @Test
    fun brutalistKeepsFoldingWhenGlassIsDisabled() {
        assertTrue(BrutalistDesignTokens.foldingNavigationEnabled(false))
        assertTrue(BrutalistDesignTokens.reduceDynamicBlur(false))
        assertTrue(!MidnightDesignTokens.foldingNavigationEnabled(false))
        assertTrue(!MidnightDesignTokens.reduceDynamicBlur(false))
    }
}
