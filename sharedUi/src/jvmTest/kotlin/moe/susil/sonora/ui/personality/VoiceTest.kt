package moe.susil.sonora.ui.personality

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTest {
    @Test fun crushVisitsCycleBeforeRepeating() {
        val line = VoiceLine.SEARCH_EMPTY
        val samples = List(5) { line.render(Voice.FLIRTY, seed = VoiceRotation.next(Voice.FLIRTY, line)) }
        assertEquals(4, samples.take(4).distinct().size)
        assertEquals(samples.first(), samples.last())
    }

    @Test fun occasionalNoticesRespectTheSharedCooldown() {
        val gate = CrushNoticeGate()
        assertTrue(!gate.allow(0L) { 1 })
        assertTrue(gate.allow(1L) { 0 })
        assertTrue(!gate.allow(120_000L) { error("No draw during cooldown") })
        assertTrue(gate.allow(120_001L) { 0 })
    }

    @Test fun oldPreferencesNeverEnableCrush() {
        assertEquals(4, Voice.entries.size)
        assertEquals(Voice.SONORA, Voice.fromPreference("friendly_v2"))
        listOf(null, "CLASSIC", "PLAYFUL", "MEME", "FLIRTY", "unknown").forEach {
            assertEquals(Voice.SONORA, Voice.fromPreference(it))
        }
        Voice.entries.forEach { assertEquals(it, Voice.fromPreference(it.preference)) }
    }

    @Test fun crushSamplesRotateWithoutChangingWhileReading() {
        for (line in listOf(VoiceLine.MORNING, VoiceLine.QUOTE1, VoiceLine.SEARCH_NO_MATCHES,
            VoiceLine.LIBRARY_FIRST_PLAYLIST_HINT, VoiceLine.QUEUE_IS_EMPTY, VoiceLine.RECOGNITION_NO_MATCH)) {
            val samples = (0..2).map { line.render(Voice.FLIRTY, seed = it) }
            assertEquals(line.name, 3, samples.distinct().size)
            assertEquals(samples.first(), line.render(Voice.FLIRTY, seed = 0))
        }
    }

    @Test fun stylesHaveDistinctPreviews() {
        for (line in listOf(VoiceLine.SEARCH_NO_MATCHES, VoiceLine.LIBRARY_FIRST_PLAYLIST_HINT, VoiceLine.QUOTE1)) {
            assertEquals(Voice.entries.size, Voice.entries.map { line.render(it) }.distinct().size)
        }
    }

    @Test fun eachEditorialLineHasTwoVoicesAndStableVariants() {
        for (line in VoiceLine.entries) {
            if (line == VoiceLine.SUPPORT_REMINDER_OPTOUT) continue
            val normal = line.render(Voice.SONORA, "sample")
            val crush = line.render(Voice.FLIRTY, "sample")
            assertTrue(line.name, normal != crush)
            for (voice in Voice.entries) {
                val first = line.render(voice, "sample", 17)
                assertEquals(first, line.render(voice, "sample", 17))
            }
        }
    }

    @Test fun namesAndSearchTextAreLiteralInBothVoices() {
        val input = "சுசில் ~ 100%"
        Voice.entries.forEach { voice ->
            listOf(VoiceLine.SOUNDPRINT_READY_TITLE, VoiceLine.SETTINGS_SEARCH_EMPTY).forEach {
                assertTrue(it.render(voice, input).contains(input))
            }
            VoiceLine.entries.forEach { line ->
                assertTrue(line.render(voice, input, Int.MIN_VALUE).isNotBlank())
            }
        }
    }
}
