package moe.susil.sonora.data.search

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoiceSearchPolicyTest {
    @Test fun normalizesFinalTextWithoutChangingLanguage() {
        assertEquals("தமிழ் பாடல்", VoiceSearchPolicy.query("  தமிழ்   பாடல் "))
        assertNull(VoiceSearchPolicy.query("  "))
        assertNull(VoiceSearchPolicy.query(null))
        assertEquals(256, VoiceSearchPolicy.query("a".repeat(1000))?.length)
    }

    @Test fun limitsLanguageSwitchingAndHonorsExplicitLanguage() {
        assertEquals("ta-IN", VoiceSearchPolicy.primaryLanguage("TA-in", "en-US"))
        assertEquals(listOf("ta-IN"), VoiceSearchPolicy.candidates("ta-IN", "en-US"))
        assertEquals("en-IN", VoiceSearchPolicy.primaryLanguage(null, "invalid tag"))
        val auto = VoiceSearchPolicy.candidates(null, "fr-FR")
        assertEquals("fr-FR", auto.first())
        assertTrue("ta-IN" in auto)
        assertTrue(auto.size <= 7)
        assertEquals(auto.size, auto.distinct().size)
    }
}
