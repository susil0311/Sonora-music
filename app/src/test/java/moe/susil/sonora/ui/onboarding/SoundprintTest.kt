package moe.susil.sonora.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundprintTest {
    @Test
    fun deterministicAndTrimmed() {
        assertEquals(soundprintSamples("Susil"), soundprintSamples(" Susil "))
        assertEquals(soundprintSamples("தமிழ்"), soundprintSamples("தமிழ்"))
    }

    @Test
    fun differentNamesProduceDifferentMotifs() {
        assertNotEquals(soundprintSamples("Susil"), soundprintSamples("Malar"))
    }

    @Test
    fun soundprintIsBoundedAndWorksWithUnicode() {
        listOf("", "தமிழ்", "🎧", "தமிழ் 🎵", "A".repeat(40)).forEach { name ->
            val samples = soundprintSamples(name)
            assertEquals(49, samples.size)
            assertTrue(samples.all { it in 0f..1f && it.isFinite() })
        }
    }
}
