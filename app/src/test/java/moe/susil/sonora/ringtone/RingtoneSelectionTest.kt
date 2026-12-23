package moe.susil.sonora.ringtone

import moe.susil.sonora.data.settings.DownloadQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RingtoneSelectionTest {
    @Test fun initialUsesThirtySecondsOrTheWholeShortSong() {
        assertEquals(RingtoneSelection(0, 30_000), RingtoneSelection.initial(180_000))
        assertEquals(RingtoneSelection(0, 8_000), RingtoneSelection.initial(8_000))
    }

    @Test fun guaranteesAtLeastOneSecondAndNeverExceedsMeasuredDuration() {
        assertEquals(RingtoneSelection(9_000, 10_000), RingtoneSelection.clamp(12_000, 13_000, 10_000))
        assertEquals(RingtoneSelection(0, 1_000), RingtoneSelection.clamp(-50, 0, 10_000))
        assertEquals(RingtoneSelection(0, 500), RingtoneSelection.clamp(400, 450, 500))
    }

    @Test fun presetsKeepSelectionStartUnlessTheyWouldRunPastTheEnd() {
        assertEquals(RingtoneSelection(12_000, 27_000), RingtoneSelection.preset(12_000, 15_000, 100_000))
        assertEquals(RingtoneSelection(70_000, 100_000), RingtoneSelection.preset(95_000, 30_000, 100_000))
        assertEquals(RingtoneSelection(0, 8_000), RingtoneSelection.preset(6_000, 30_000, 8_000))
    }

    @Test fun fractionalSliderValuesRetainMillisecondPrecision() {
        assertEquals(RingtoneSelection(12_345, 27_678), RingtoneSelection.fromSeconds(12.345f..27.678f, 90_000))
    }

    @Test fun customDurationValidatesAgainstActualRecording() {
        assertEquals(45_000L, RingtoneSelection.customLengthMs("45", 180_000) ?: -1L)
        assertEquals(12_500L, RingtoneSelection.customLengthMs("12.5", 180_000) ?: -1L)
        assertEquals(12_345L, RingtoneSelection.customLengthMs("12,345", 180_000) ?: -1L)
        assertEquals(500L, RingtoneSelection.customLengthMs("0.5", 500) ?: -1L)
        assertEquals(null, RingtoneSelection.customLengthMs("0.5", 180_000))
        assertEquals(null, RingtoneSelection.customLengthMs("181", 180_000))
        assertEquals(null, RingtoneSelection.customLengthMs("NaN", 180_000))
        assertEquals(null, RingtoneSelection.customLengthMs("", 180_000))
        assertEquals(RingtoneSelection(135_000, 180_000), RingtoneSelection.preset(160_000, 45_000, 180_000))
    }

    @Test fun qualityControlsBothSourceRequestAndIndependentAacEncoding() {
        assertEquals(listOf(128, 192, 256, 320), RingtoneQuality.entries.map { it.bitrateKbps })
        assertEquals(DownloadQuality.STANDARD, RingtoneQuality.STANDARD.source)
        assertEquals(DownloadQuality.HIGH, RingtoneQuality.HIGH.source)
        assertTrue(RingtoneQuality.BEST.source.keepsLossless)
        assertTrue(RingtoneQuality.ULTRA.source.keepsLossless)
        assertEquals(320, RingtoneQuality.ULTRA.bitrateKbps)
    }
}
