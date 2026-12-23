package moe.susil.sonora.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SliderFractionTest {
    @Test
    fun touchesMapToTheTrackAndClampOutsideIt() {
        assertEquals(0f, sliderFractionAt(-10f, 200))
        assertEquals(0.25f, sliderFractionAt(50f, 200))
        assertEquals(1f, sliderFractionAt(250f, 200))
    }

    @Test
    fun invalidLayoutOrCoordinatesDoNotSeek() {
        assertNull(sliderFractionAt(10f, 0))
        assertNull(sliderFractionAt(10f, -1))
        assertNull(sliderFractionAt(Float.NaN, 200))
        assertNull(sliderFractionAt(Float.POSITIVE_INFINITY, 200))
    }
}
