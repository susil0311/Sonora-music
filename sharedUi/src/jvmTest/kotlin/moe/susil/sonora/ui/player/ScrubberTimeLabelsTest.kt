package moe.susil.sonora.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class ScrubberTimeLabelsTest {
    @Test
    fun `elapsed and remaining agree with the total`() {
        assertEquals("1:00" to "-3:00", scrubberTimeLabels(0.25f, 240_000L, false))
        assertEquals("1:00" to "4:00", scrubberTimeLabels(0.25f, 240_000L, true))
    }

    @Test
    fun `unknown duration is shown as unavailable`() {
        assertEquals("—" to "—", scrubberTimeLabels(0.5f, -1L, false))
        assertEquals("—" to "—", scrubberTimeLabels(0.5f, 0L, true))
    }

    @Test
    fun `non-finite and overshooting positions are bounded`() {
        assertEquals("0:00" to "-2:00", scrubberTimeLabels(Float.NaN, 120_000L, false))
        assertEquals("0:00" to "-2:00", scrubberTimeLabels(Float.NEGATIVE_INFINITY, 120_000L, false))
        assertEquals("2:00" to "0:00", scrubberTimeLabels(1.1f, 120_000L, false))
        assertEquals("0:00" to "-2:00", scrubberTimeLabels(-0.1f, 120_000L, false))
    }
    @Test
    fun `subsecond updates share the same display sample`() {
        assertEquals(scrubberTimeSample(.251f, 100_000L, true),
            scrubberTimeSample(.254f, 100_000L, true))
        assertEquals(scrubberTimeSample(.251f, 100_000L, false),
            scrubberTimeSample(.254f, 100_000L, false))
    }

    @Test
    fun `the last fraction of a second never displays negative zero`() {
        assertEquals("1:59" to "0:00", scrubberTimeLabels(.999f, 120_000L, false))
    }
}
