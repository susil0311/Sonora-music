package moe.susil.sonora

import moe.susil.sonora.ui.personality.MemeCopy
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

    @Test fun memeSelectionsStayStableAndPreserveVersionNumbers() {
        val pairs = mapOf(
            VoiceLine.QUEUE_IS_EMPTY to setOf("The aux is free. Pick a song.", "The queue has no plot yet. Pick a song."),
            VoiceLine.SEARCH_NO_MATCHES to setOf(
                "The song pulled a disappearing act. Try another spelling.",
                "Search party returned empty-handed. Check the spelling.",
            ),
            VoiceLine.NO_LYRICS_EMPTY_HINT to setOf(
                "No lyrics available. Time for the unofficial freestyle.",
                "No lyrics available. The chorus is yours to improvise.",
            ),
            VoiceLine.UPDATE_AVAILABLE_BODY to setOf(
                "New build just dropped. Sonora 2.0 is ready to download.",
                "Fresh build, same aux. Download Sonora 2.0 when you’re ready.",
            ),
        )
        for ((line, options) in pairs) {
            val selected = line.render(Voice.MEME, "2.0")
            assertTrue(selected in options)
            repeat(50) { assertEquals(selected, line.render(Voice.MEME, "2.0")) }
            Voice.entries.filterNot { it == Voice.MEME }.forEach {
                assertFalse(line.render(it, "2.0") in options)
            }
        }
        val playlist = MemeCopy.EMPTY_PLAYLIST
        assertTrue(playlist in setOf("A little quiet in here. Add a song to start the story.", "Zero tracks. Peak silence."))
        repeat(50) { assertEquals(playlist, MemeCopy.EMPTY_PLAYLIST) }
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


    @Test fun supportActionsStayLiteralAndOptional() {
        for (voice in Voice.entries) {
            assertTrue(VoiceLine.SUPPORT_REMINDER_STAR.render(voice).contains("GitHub", ignoreCase = true))
            assertTrue(VoiceLine.SUPPORT_REMINDER_DONATE.render(voice).contains("support", ignoreCase = true))
            assertTrue(VoiceLine.SUPPORT_REMINDER_BODY.render(voice).contains("optional", ignoreCase = true))
        }
    }

    @Test fun homeGreetingAndQuotesVaryDeterministicallyBySession() {
        val lines = listOf(VoiceLine.MORNING, VoiceLine.AFTERNOON, VoiceLine.EVENING, VoiceLine.NIGHT,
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
