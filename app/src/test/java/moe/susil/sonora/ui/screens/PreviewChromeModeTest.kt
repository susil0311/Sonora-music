package moe.susil.sonora.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewChromeModeTest {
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
