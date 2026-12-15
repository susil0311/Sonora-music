package moe.susil.sonora.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingNameTest {
    @Test
    fun keepsWholeGraphemesAtTheFortiethCharacter() {
        val prefix = "a".repeat(39)
        val joinedEmoji = "\uD83D\uDC69\u200D\uD83C\uDFA4"
        assertEquals(prefix + joinedEmoji, limitOnboardingName(prefix + joinedEmoji + "b"))
        assertEquals(prefix + "e\u0301", limitOnboardingName(prefix + "e\u0301" + "b"))
    }

    @Test
    fun respectsStorageLimitWithoutSplittingAnEmoji() {
        val flag = "\uD83C\uDDEE\uD83C\uDDF3"
        val prefix = flag.repeat(19) + "abc"
        assertEquals(prefix, limitOnboardingName(prefix + flag))
    }

    @Test
    fun rejectsBlankNames() {
        assertNull(normalizeOnboardingName("\u00a0\u2003"))
        assertNull(normalizeOnboardingName(""))
        assertNull(normalizeOnboardingName(" \t\n "))
    }

    @Test
    fun trimsOuterSpaceAndPreservesUnicodeNames() {
        assertEquals("சுசில் குமார்", normalizeOnboardingName("  சுசில் குமார்  "))
        assertEquals("Zoë 奈緒", normalizeOnboardingName(" Zoë 奈緒 "))
    }
}
