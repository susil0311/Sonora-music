package moe.susil.sonora.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppDesignTest {
    @Test
    fun existingAndUnknownPreferencesKeepMidnight() {
        assertEquals(AppDesign.MIDNIGHT, AppDesign.fromStored(null))
        assertEquals(AppDesign.MIDNIGHT, AppDesign.fromStored("unknown"))
        assertEquals(AppDesign.BRUTALIST, AppDesign.fromStored("BRUTALIST"))
    }

    @Test
    fun radiusPreservesMidnightAndSharpensBrutalist() {
        assertEquals(22.dp, AppDesign.MIDNIGHT.radius(22.dp))
        assertEquals(2.dp, AppDesign.BRUTALIST.radius(22.dp))
        assertEquals(0.dp, AppDesign.BRUTALIST.radius(0.dp))
    }

    @Test
    fun accentStaysReadable() {
        for (gray in 0..255) {
            val background = Color(gray / 255f, gray / 255f, gray / 255f)
            assertTrue(midnightContrast(AppDesign.BRUTALIST.accent(background), background) >= 4.5f)
        }
    }
}
