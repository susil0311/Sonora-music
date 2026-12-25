package moe.susil.sonora.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricTypographyTest {
    @Test
    fun `Tamil lead is slightly smaller outside picking mode without changing Latin`() {
        assertEquals(32f, mainLyricFontSize("தமிழ்", true, false), 0.001f)
        assertEquals(29f, mainLyricFontSize("தமிழ்", false, false), 0.001f)
        assertEquals(28f, mainLyricFontSize("தமிழ்", true, true), 0.001f)
        assertEquals(34f, mainLyricFontSize("Hello", true, false), 0.001f)
        assertEquals(43.2f, readableLyricLineHeight("தமிழ்", 32f, 41f), 0.001f)
    }

    @Test
    fun `Latin spacing stays unchanged`() {
        assertEquals(41f, readableLyricLineHeight("Hello", 34f, 41f), 0.001f)
    }

    @Test
    fun `Tamil main line and smaller voices receive more space`() {
        assertEquals(45.9f, readableLyricLineHeight("தமிழ்", 34f, 41f), 0.001f)
        assertEquals(27f, readableLyricLineHeight("தமிழ்", 20f, 25f), 0.001f)
    }

    @Test
    fun `mixed script and other Indic scripts receive extra room`() {
        assertEquals(40.5f, readableLyricLineHeight("Hello தமிழ்", 30f, 38f), 0.001f)
        assertEquals(43.5f, readableLyricLineHeight("नमस्ते", 30f, 38f), 0.001f)
    }

    @Test
    fun `existing generous spacing is preserved and scaling remains proportional`() {
        assertEquals(50f, readableLyricLineHeight("தமிழ்", 30f, 50f), 0.001f)
        assertEquals(54f, readableLyricLineHeight("தமிழ்", 40f, 50f), 0.001f)
    }
}
