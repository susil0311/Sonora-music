package moe.susil.sonora.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewChromeModeTest {
    @Test fun whiteIconsStayReadableEvenOnWhiteArtwork() {
        val background = PreviewControlScrim.compositeOver(Color.White)
        val contrast = (Color.White.luminance() + 0.05f) / (background.luminance() + 0.05f)
        assertTrue("White icon contrast: $contrast", contrast >= 4.5f)
    }

    @Test fun reducedBlurAlwaysChoosesSolid() {
        for (requested in listOf(false, true)) {
            for (supported in listOf(false, true)) {
                assertEquals(PreviewChromeMode.SOLID, previewChromeMode(requested, true, supported))
            }
        }
    }

    @Test fun disabledOrUnsupportedGlassUsesFrost() {
        assertEquals(PreviewChromeMode.FROSTED, previewChromeMode(false, false, true))
        assertEquals(PreviewChromeMode.FROSTED, previewChromeMode(false, false, false))
        assertEquals(PreviewChromeMode.FROSTED, previewChromeMode(true, false, false))
    }

    @Test fun enabledSupportedGlassUsesLiquidGlass() {
        assertEquals(PreviewChromeMode.LIQUID_GLASS, previewChromeMode(true, false, true))
    }
}
