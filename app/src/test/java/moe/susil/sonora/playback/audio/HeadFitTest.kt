package moe.susil.sonora.playback.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeadFitTest {
    @Test fun proportionalGuidesGiveTheSameWidth() {
        assertEquals(15.75f, requireNotNull(estimatedWidthCm(.2f, .5f, 63f)), .001f)
        assertEquals(15.75f, requireNotNull(estimatedWidthCm(.3f, .75f, 63f)), .001f)
    }

    @Test fun invalidMeasurementsAreRejectedInsteadOfClamped() {
        assertNull(estimatedWidthCm(0f, .5f, 63f))
        assertNull(estimatedWidthCm(Float.NaN, .5f, 63f))
        assertNull(estimatedWidthCm(.1f, .9f, 63f))
        assertNull(estimatedWidthCm(.3f, .4f, 63f))
        assertNull(estimatedWidthCm(.2f, .5f, 90f))
    }
}
