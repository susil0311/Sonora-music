package moe.susil.sonora

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import moe.susil.sonora.ui.theme.MaterialYouDarkColors
import moe.susil.sonora.ui.theme.MaterialYouLightColors
import moe.susil.sonora.ui.theme.MaterialYouPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaterialYouThemeTest {
    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance()
        val y = b.luminance()
        return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f)
    }

    @Test
    fun fallbackPaletteMaintainsReadableControlsAndSurfaces() {
        val palette = MaterialYouPalette(MaterialYouLightColors, MaterialYouDarkColors)
        for (scheme in listOf(palette.light, palette.dark, palette.scheme(true, true))) {
            for ((ink, fill) in listOf(
                scheme.onPrimary to scheme.primary,
                scheme.onPrimaryContainer to scheme.primaryContainer,
                scheme.onSecondaryContainer to scheme.secondaryContainer,
                scheme.onTertiary to scheme.tertiary,
                scheme.onBackground to scheme.background,
                scheme.onSurface to scheme.surfaceContainerHigh,
                scheme.onSurfaceVariant to scheme.surfaceContainerHigh,
            )) {
                assertTrue("Contrast for $ink on $fill", contrast(ink, fill) >= 4.5f)
            }
        }
    }

    @Test
    fun amoledPreservesAccentAndUsesBlackBackground() {
        val palette = MaterialYouPalette(MaterialYouLightColors, MaterialYouDarkColors)
        val black = palette.scheme(true, true)
        assertEquals(Color.Black, black.background)
        assertEquals(Color.Black, black.surface)
        assertEquals(palette.dark.primary, black.primary)
        assertEquals(palette.light, palette.scheme(false, true))
        assertEquals(palette.dark, palette.scheme(true, false))
        assertEquals(palette.light.primary, palette.tokens.accentLight)
        assertEquals(palette.dark.primary, palette.tokens.accentDark)
    }
}
