package moe.susil.sonora.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchWorkPolicyTest {
    @Test fun suggestionsKeepTypedTextAndSkipBlankAndEquivalentRows() {
        val input = "  Café Tamil "
        val rows = listOf("", " ", "CAFE\u0301   TAMIL", "தமிழ்", "தமிழ்") + List(100) { "item $it" }
        val result = completionRows(input, rows)
        org.junit.Assert.assertEquals(listOf(input, "தமிழ்", "item 0"), result.take(3))
        org.junit.Assert.assertEquals(12, result.size)
    }

    @Test fun completionCacheExpiresAndRejectsClockRollback() {
        assertTrue(isSearchCompletionFresh(1_000, 120_999))
        assertFalse(isSearchCompletionFresh(1_000, 121_000))
        assertFalse(isSearchCompletionFresh(1_000, 999))
    }

    @Test fun mediaFallbackOnlyRunsWhenItAddsValue() {
        assertTrue(shouldFetchSearchMedia("tamil", false, false, false))
        assertFalse(shouldFetchSearchMedia("ta", false, false, false))
        assertFalse(shouldFetchSearchMedia("tamil", true, false, false))
        assertFalse(shouldFetchSearchMedia("tamil", false, true, false))
        assertFalse(shouldFetchSearchMedia("tamil", false, false, true))
    }

    @Test fun pressureDoesNotPermanentlyMarkMediaAsChecked() {
        assertFalse(shouldFetchSearchMedia("tamil", false, false, true))
        assertTrue(shouldFetchSearchMedia("tamil", false, false, false))
    }
}
