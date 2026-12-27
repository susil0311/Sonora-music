package moe.susil.sonora.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MaterialYouDesignTokensTest {
    @Test
    fun materialSurfaceHierarchy() {
        val tokens = MaterialYouDesignTokens
        assertEquals(12.dp, tokens.thumbnailRadius)
        assertEquals(20.dp, tokens.artworkRadius)
        assertEquals(24.dp, tokens.chromeRadius)
        assertEquals(32.dp, tokens.sheetRadius)
        assertTrue(tokens.disableBlur)
    }

    @Test
    fun materialYouIsOptInAndDoesNotChangeExistingStyles() {
        val tokens = MaterialYouDesignTokens
        assertEquals(DesignStyle.MATERIAL_YOU, tokens.style)
        assertEquals(DesignStyle.MIDNIGHT, DesignStyle.entries.first())
        assertTrue(tokens.isMaterialYou)
        assertFalse(tokens.isBrutalist)
        assertEquals(0.dp, tokens.hardShadowOffset)
        assertTrue(tokens.reduceDynamicBlur(false, floatingChrome = true))
        assertFalse(tokens.floatingGlassSamplesBackdrop(true, true, false))
        assertFalse(tokens.foldingNavigationEnabled(true))
        assertFalse(MidnightDesignTokens.reduceDynamicBlur(false))
        assertTrue(BrutalistDesignTokens.foldingNavigationEnabled(false))
        assertTrue(BrutalistDesignTokens.floatingGlassSamplesBackdrop(true, true, false))
        for (surface in listOf(Color.Black, Color.White)) {
            assertTrue(midnightContrast(tokens.brandAccent(surface), surface) >= 4.5f)
        }
    }
}
