package moe.susil.sonora.ui.personality

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTest {
    @Test fun oldPreferencesNeverEnableCrush() {
        assertEquals(2, Voice.entries.size)
        listOf(null, "CLASSIC", "PLAYFUL", "MEME", "FLIRTY", "unknown").forEach {
            assertEquals(Voice.SONORA, Voice.fromPreference(it))
        }
        Voice.entries.forEach { assertEquals(it, Voice.fromPreference(it.preference)) }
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
