package moe.susil.sonora.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MidnightAccentContrastTest {
    @Test
    fun baseSurfacesRetainTheBrandAccent() {
        assertEquals(MidnightTokens.crimsonDark, MidnightTokens.brandAccent(Color(0xFF17171A)))
        assertEquals(MidnightTokens.crimsonLight, MidnightTokens.brandAccent(Color(0xFFFCFAF7)))
    }

    @Test
    fun intermediateSurfacesKeepReadableInk() {
        for (gray in 0..255) {
            val background = Color(gray / 255f, gray / 255f, gray / 255f)
            assertTrue("Gray $gray must have readable ink",
                midnightContrast(MidnightTokens.brandAccent(background), background) >= 4.5f)
        }
    }
}
