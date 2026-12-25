package moe.susil.sonora

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import moe.susil.sonora.ui.theme.DarkColors
import moe.susil.sonora.ui.theme.LightColors
import moe.susil.sonora.ui.theme.MidnightTokens
import org.junit.Assert.assertTrue
import org.junit.Test

class MidnightThemeTest {
    private fun contrast(foreground: Color, background: Color): Float {
        val a = foreground.luminance()
        val b = background.luminance()
        return (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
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
    fun auraTransportAndAccentAreReadable() {
        for (scheme in listOf(DarkColors, LightColors)) {
            assertTrue(contrast(scheme.onPrimary, scheme.primary) >= 4.5f)
            assertTrue(contrast(scheme.onSecondary, scheme.secondary) >= 4.5f)
            assertTrue(contrast(scheme.onSurfaceVariant, scheme.surfaceContainerHigh) >= 4.5f)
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
}
