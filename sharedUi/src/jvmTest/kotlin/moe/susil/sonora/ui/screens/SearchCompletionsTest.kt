package moe.susil.sonora.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchCompletionsTest {
    @Test fun completionsExcludeTheQueryBlankAndRepeatedKeys() {
        val suggestions = listOf("  Tamil ", "Tamil", "", "  ", "Tamil hits", "tamil HITS", "தமிழ்", "காதல்", "extra")
        assertEquals(listOf("Tamil hits", "தமிழ்", "காதல்"), searchCompletions(suggestions))
    }

    @Test fun typedQueryStandsAloneUntilSuggestionsArrive() {
        assertEquals(emptyList<String>(), searchCompletions(listOf("Ilaiyaraaja")))
        assertEquals(emptyList<String>(), searchCompletions(emptyList()))
    }
}
