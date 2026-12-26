package moe.susil.sonora.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchWorkPolicyTest {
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
