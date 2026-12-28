package moe.susil.sonora.ui.personality

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTest {
    @Test fun oldPreferencesNeverEnableCrush() {
        assertEquals(5, Voice.entries.size)
        listOf(null, "CLASSIC", "PLAYFUL", "MEME", "FLIRTY", "unknown").forEach {
            assertEquals(Voice.SONORA, Voice.fromPreference(it))
        }
        Voice.entries.forEach { assertEquals(it, Voice.fromPreference(it.preference)) }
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
