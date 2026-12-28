package moe.susil.sonora

import moe.susil.sonora.ui.personality.Voice
import moe.susil.sonora.ui.personality.VoiceLine
import org.junit.Assert.*
import org.junit.Test

class VoiceTest {
    @Test fun onboardingGreetingIsDistinctAndKeepsTheEnteredName() {
        val name = "தமிழ் 🎧"
        val greetings = Voice.entries.map { VoiceLine.SOUNDPRINT_READY_TITLE.render(it, name) }
        assertEquals(Voice.entries.size, greetings.distinct().size)
        assertTrue(greetings.all { name in it })
    }

    @Test fun bothVoicesKeepVersionsAndStableCopy() {
        for (voice in Voice.entries) {
            val version = "2.0-beta"
            val line = VoiceLine.UPDATE_AVAILABLE_BODY
            val message = line.render(voice, version)
            assertTrue(version in message)
            assertEquals(message, line.render(voice, version))
        }
    }

    @Test fun allStylesPreserveNamesQueriesAndVersions() {
        val dynamic = setOf(
            VoiceLine.SOUNDPRINT_READY_TITLE,
            VoiceLine.ARTIST_PICK_HINT,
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
            assertEquals(if (voice == Voice.FLIRTY) "Another time ♡" else "Maybe later", later)
            assertFalse("7 days" in never)
            assertNotEquals(later, never)
        }
    }


    @Test fun supportActionsStayLiteralAndOptional() {
        for (voice in Voice.entries) {
            assertTrue(VoiceLine.SUPPORT_REMINDER_STAR.render(voice).contains("GitHub", ignoreCase = true))
            assertTrue(VoiceLine.SUPPORT_REMINDER_DONATE.render(voice).contains("support", ignoreCase = true))
            assertTrue(VoiceLine.SUPPORT_REMINDER_BODY.render(voice).contains("optional", ignoreCase = true))
        }
    }

    @Test fun homeGreetingAndQuotesVaryDeterministicallyBySession() {
        val lines = listOf(VoiceLine.SEARCH_EMPTY, VoiceLine.HISTORY_EMPTY, VoiceLine.MORNING, VoiceLine.AFTERNOON, VoiceLine.EVENING, VoiceLine.NIGHT,
            VoiceLine.QUOTE1, VoiceLine.QUOTE2, VoiceLine.QUOTE3)
        for (line in lines) for (voice in Voice.entries) {
            val variants = (0..12).map { line.render(voice, seed = it) }
            assertTrue("${line.name} ${voice.name} should have at least three options", variants.distinct().size >= 3)
            for (seed in listOf(0, 1, -1, Int.MIN_VALUE, Int.MAX_VALUE)) {
                val copy = line.render(voice, seed = seed)
                assertTrue(copy.isNotBlank())
                repeat(10) { assertEquals(copy, line.render(voice, seed = seed)) }
            }
        }
    }

}
