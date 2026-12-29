package moe.susil.sonora.ui.screens

import org.junit.Assert.*
import org.junit.Test

class SettingsSearchTest {
    @Test fun keywordAndCategoryCanSatisfyDifferentTerms() {
        val search = SettingsSearch("   AuDio   separator ")
        assertFalse(search.matches("Audio", "Studio"))
        assertFalse(search.anyMatch)
        assertTrue(search.matches("Audio", "Karaoke", "vocal separator"))
        assertTrue(search.anyMatch)
    }
}
