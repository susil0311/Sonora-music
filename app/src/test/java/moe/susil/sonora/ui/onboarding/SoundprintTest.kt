package moe.susil.sonora.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundprintTest {
    @Test fun cardStagesSettleBeforeSharing() {
        for (start in listOf(0f, .1f, .25f, .4f, .58f)) {
            assertEquals(0f, auraStage(start, start), 0f)
            assertEquals(1f, auraStage(1f, start), 0f)
            val values = (0..100).map { auraStage(it / 100f, start) }
            assertTrue(values.zipWithNext().all { (a, b) -> a <= b })
        }
    }

    @Test
    fun acceptedTermsAreSkippedInBothDirections() {
        val flow = listOf(SoundprintPage.WELCOME, SoundprintPage.SIGN_IN, SoundprintPage.NAME,
            SoundprintPage.LANGUAGES, SoundprintPage.ARTISTS, SoundprintPage.APPEARANCE, SoundprintPage.READY)
        assertEquals(flow, SoundprintPage.entries.filterNot { it == SoundprintPage.TERMS })
        flow.zipWithNext().forEach { (before, after) -> assertEquals(before, after.previous(true)) }
        assertEquals(SoundprintPage.TERMS, SoundprintPage.SIGN_IN.previous(false))
        flow.forEachIndexed { index, page ->
            assertEquals((index + 1) / 7f, page.progress(skipTerms = true), .0001f)
        }
        assertEquals(4f / 8, SoundprintPage.NAME.progress(skipTerms = false), .0001f)
    }

    @Test
    fun progressIncludesWelcomeAndClampsAtReady() {
        assertEquals(0.25f, onboardingStepProgress(0, 4), 0f)
        assertEquals(0.5f, onboardingStepProgress(1, 4), 0f)
        assertEquals(1f, onboardingStepProgress(3, 4), 0f)
        assertEquals(1f, onboardingStepProgress(5, 4), 0f)
        assertEquals(0f, onboardingStepProgress(0, 0), 0f)
    }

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
    @Test
    fun waveformMorphPreservesEndpointsAndHandlesInterruptions() {
        val from = soundprintSamples("Su")
        val to = soundprintSamples("Susil")
        val midway = from.indices.map { soundprintInterpolatedLevel(from[it], to[it], 0.5f) }
        val next = soundprintSamples("Susilo")
        from.indices.forEach { index ->
            assertEquals(from[index], soundprintInterpolatedLevel(from[index], to[index], 0f), 0f)
            assertEquals(to[index], soundprintInterpolatedLevel(from[index], to[index], 1f), 0f)
            assertTrue(midway[index] in minOf(from[index], to[index])..maxOf(from[index], to[index]))
            assertEquals(midway[index], soundprintInterpolatedLevel(midway[index], next[index], 0f), 0f)
            assertEquals(next[index], soundprintInterpolatedLevel(midway[index], next[index], 1f), 0f)
        }
    }

    @Test
    fun termsReviewWaitsForMeasuredEnd() {
        assertFalse(soundprintTermsEndReached(Int.MAX_VALUE, 0))
        assertFalse(soundprintTermsEndReached(300, 298))
        assertTrue(soundprintTermsEndReached(300, 299))
        assertTrue(soundprintTermsEndReached(300, 300))
        assertTrue(soundprintTermsEndReached(0, 0))
    }
}
