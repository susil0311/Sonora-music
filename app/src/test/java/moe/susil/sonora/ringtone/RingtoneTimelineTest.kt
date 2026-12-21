package moe.susil.sonora.ringtone

import org.junit.Assert.assertEquals
import org.junit.Test

class RingtoneTimelineTest {
    @Test fun fullTrackRemainsFixedWhenSelectingAClip() {
        assertEquals(0f, ringtoneTimelineFraction(0, 120_000, false), 0f)
        assertEquals(0.25f, ringtoneTimelineFraction(30_000, 120_000, false), 0.00001f)
        assertEquals(0.5f, ringtoneTimelineFraction(60_000, 120_000, false), 0.00001f)
        assertEquals(1f, ringtoneTimelineFraction(120_000, 120_000, false), 0f)
    }

    @Test fun timelineClampsOutOfRangeTimesAndHandlesShortClips() {
        assertEquals(0f, ringtoneTimelineFraction(-100, 500, false), 0f)
        assertEquals(0.5f, ringtoneTimelineFraction(250, 500, false), 0.00001f)
        assertEquals(1f, ringtoneTimelineFraction(999, 500, false), 0f)
        assertEquals(0f, ringtoneTimelineFraction(0, 0, false), 0f)
    }

    @Test fun timelineMirrorsTheWholeTrackInRtl() {
        assertEquals(1f, ringtoneTimelineFraction(0, 120_000, true), 0f)
        assertEquals(0.75f, ringtoneTimelineFraction(30_000, 120_000, true), 0.00001f)
        assertEquals(0f, ringtoneTimelineFraction(120_000, 120_000, true), 0f)
    }
}
