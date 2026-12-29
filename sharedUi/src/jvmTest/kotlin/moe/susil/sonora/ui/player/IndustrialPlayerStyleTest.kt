package moe.susil.sonora.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import moe.susil.sonora.ui.theme.BrutalistDesignTokens
import moe.susil.sonora.ui.theme.midnightContrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IndustrialPlayerStyleTest {
    @Test
    fun measuredSeekRailRejectsPartialAndStaleTracks() {
        val samples = (0..48).map {
            moe.susil.sonora.playback.smart.EnergySample(it.toDouble(), if (it == 20) 1.0 else .1)
        }
        val state = moe.susil.sonora.data.settings.SmartAnalysis(mediaId = "song", energy = samples)
        val bars = requireNotNull(seekEnvelope(state, "song", 48000L))
        assertTrue(bars[20] > bars[5])
        assertTrue(bars.all { it in 0f..1f })
        assertTrue(seekEnvelope(state, "next", 48000L) == null)
        assertTrue(seekEnvelope(state, "song", 120000L) == null)
        assertTrue(seekEnvelope(state.copy(energy = emptyList()), "song", 48000L) == null)
    }

    @Test
    fun artworkAccentKeepsControlsReadable() {
        assertEquals(IndustrialPlayerStyle.queueAccent, playerAccent(emptyList()))
        assertEquals(IndustrialPlayerStyle.queueAccent, playerAccent(listOf(Color.Gray)))
        for (seed in listOf(Color.Red, Color.Green, Color.Blue, Color.Cyan, Color.Yellow)) {
            val accent = playerAccent(listOf(Color.Black, seed))
            assertTrue(midnightContrast(IndustrialPlayerStyle.shadow, accent) >= 4.5f)
            assertTrue(midnightContrast(BrutalistDesignTokens.brutalistOnAccent(accent), accent) >= 4.5f)
        }
    }

    @Test
    fun transportKeysFitPortraitAndLandscapeWidths() {
        for (compact in listOf(false, true)) {
            for (width in 156..720) {
                val sizes = industrialTransportSizes(width.dp, compact)
                assertTrue("Play touch target at ${width}dp", sizes.play >= 48.dp)
                assertTrue("Skip touch target at ${width}dp", sizes.skip >= 48.dp)
                assertTrue("Keys fit at ${width}dp", sizes.play + sizes.skip * 2f <= width.dp - 12.dp + 0.01.dp)
                assertTrue("Play stays prominent at ${width}dp", sizes.play >= sizes.skip)
            }
        }
    }

    @Test
    fun queueSelectionAndSwipeActionsContrastOnFixedDarkSurfaces() {
        val style = IndustrialPlayerStyle
        assertTrue(midnightContrast(style.secondaryInk, style.panel) >= 4.5f)
        assertTrue(midnightContrast(style.signal, style.key) >= 4.5f)
        assertTrue(midnightContrast(style.shadow, style.signal) >= 4.5f)
        for (tint in listOf(style.queueAccent, style.destructiveInk)) {
            assertTrue(midnightContrast(style.shadow, tint) >= 4.5f)
            val reveal = style.swipeBackground(tint)
            assertEquals(1f, reveal.alpha, 0.001f)
            assertTrue("Swipe icon must contrast against its reveal", midnightContrast(tint, reveal) >= 4.5f)
        }
    }

    @Test
    fun amoledQueueAndSageSelectionMaintainContrast() {
        val style = IndustrialPlayerStyle
        assertEquals(1f, style.amoledQueuePanel.alpha, 0.001f)
        assertTrue(midnightContrast(style.ink, style.amoledQueuePanel) >= 4.5f)
        assertTrue(midnightContrast(style.secondaryInk, style.amoledQueuePanel) >= 4.5f)
        assertTrue(midnightContrast(style.rim, style.amoledQueuePanel) >= 3f)
        assertTrue(midnightContrast(style.queueAccent, style.amoledQueuePanel) >= 4.5f)
        assertTrue(midnightContrast(style.shadow, style.queueAccent) >= 4.5f)
    }

    @Test
    fun tintedQueueRowsAndUpcomingLyricsRemainReadable() {
        val style = IndustrialPlayerStyle
        for (backdrop in listOf(Color.Black, Color.White, Color(0xFF777777))) {
            val card = style.queuePanel.compositeOver(backdrop)
            assertTrue(midnightContrast(style.ink, card) >= 4.5f)
            assertTrue(midnightContrast(style.secondaryInk, card) >= 4.5f)
        }
        val mutedBackdrop = Color(0xFF505050)
        val upcoming = Color.White.copy(
            alpha = style.lyricInactiveAlphaFloor * style.lyricUnsungAlpha,
        ).compositeOver(mutedBackdrop)
        assertTrue(midnightContrast(upcoming, mutedBackdrop) >= 4.5f)
        assertTrue(style.lyricUnsungAlpha < 1f)
        assertEquals(32f, mainLyricFontSize("தமிழ்", synced = true, picking = false), 0.001f)
        assertTrue(style.lyricInactiveAlphaFloor < style.lyricBrowsingAlpha)
        assertTrue(midnightContrast(style.queueAccent, mutedBackdrop) >= 4.5f)
        assertTrue(style.tamilLineHeightEm >= 1.4f)
    }

    @Test
    fun instrumentSurfacesHaveReadableTextAndControls() {
        val style = IndustrialPlayerStyle
        assertTrue(midnightContrast(style.ink, style.panel) >= 4.5f)
        assertTrue(midnightContrast(style.secondaryInk, style.panel) >= 4.5f)
        assertTrue(midnightContrast(style.ink, style.key) >= 4.5f)
        assertTrue(midnightContrast(style.rim, style.panel) >= 3f)
        assertEquals(BrutalistDesignTokens.accentDark, style.signal)
        val primaryInk: Color = BrutalistDesignTokens.brutalistOnAccent(style.signal)
        assertTrue(midnightContrast(style.signal, style.shadow) >= 4.5f)
        assertTrue(midnightContrast(primaryInk, style.signal) >= 4.5f)
    }
}
