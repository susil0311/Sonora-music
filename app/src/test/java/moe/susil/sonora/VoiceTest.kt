package moe.susil.sonora

import moe.susil.sonora.ui.personality.Voice
import moe.susil.sonora.ui.personality.VoiceLine
import org.junit.Assert.*
import org.junit.Test

class VoiceTest {
    @Test fun memeLinesStayInMemeMode() {
        val lines = mapOf(
            VoiceLine.QUEUE_IS_EMPTY to "DJ, you've got one job.",
            VoiceLine.SEARCH_NO_MATCHES to "Bro, does this song even exist?",
            VoiceLine.NO_LYRICS_EMPTY_HINT to "Time to confidently sing the wrong lyrics",
        )
        for ((line, joke) in lines) {
            assertEquals(joke, line.render(Voice.MEME))
            Voice.entries.filterNot { it == Voice.MEME }.forEach { assertNotEquals(joke, line.render(it)) }
        }
        val update = VoiceLine.UPDATE_AVAILABLE_BODY.render(Voice.MEME, "2.0")
        assertTrue(update.contains("2.0"))
        assertTrue(update.contains("We fixed some bugs. Probably introduced others."))
    }

    @Test fun allStylesPreserveNamesQueriesAndVersions() {
        val dynamic = setOf(
            VoiceLine.SOUNDPRINT_READY_TITLE,
            VoiceLine.SEARCH_ADDONS_NO_RESULTS,
            VoiceLine.SEARCH_LIBRARY_NO_RESULTS,
            VoiceLine.SETTINGS_SEARCH_EMPTY,
            VoiceLine.LIBRARY_PAGE_SEARCH_NO_MATCHES,
            VoiceLine.NOTHING_MATCHES,
            VoiceLine.NO_PLAYLISTS_MATCH,
            VoiceLine.UPDATE_AVAILABLE_BODY,
        )
        val input = "தமிழ் 🎧 %1\$s ~"
        for (line in VoiceLine.entries) for (voice in Voice.entries) {
            val text = line.render(voice, input)
            assertTrue(text.isNotBlank())
            assertEquals(line.name, line in dynamic, text.contains(input))
        }
    }

    @Test fun snoozeAndOptOutStayDistinct() {
        for (voice in Voice.entries) {
            val later = VoiceLine.SUPPORT_REMINDER_LATER.render(voice)
            val never = VoiceLine.SUPPORT_REMINDER_OPTOUT.render(voice)
            assertTrue("7 days" in later)
            assertFalse("7 days" in never)
            assertNotEquals(later, never)
        }
    }
}
