package moe.susil.sonora.data.innertube

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FastHedgeHintTest {
    @Test
    fun noEarlyHedgeUntilThereIsAFastSuccessfulFallback() {
        val hint = FastHedgeHint()
        assertFalse(hint.isRecent(1_000L))
        hint.record(2_000L, 1_001L)
        assertFalse(hint.isRecent(2_001L))
        hint.record(3_000L, 450L)
        assertTrue(hint.isRecent(3_001L))
        assertFalse(hint.isRecent(2_999L))
        assertFalse(hint.isRecent(603_000L))
    }

    @Test
    fun slowFallbackOrSettingsChangeRemovesTheHint() {
        val hint = FastHedgeHint()
        hint.record(1_000L, 500L)
        hint.record(2_000L, 1_500L)
        assertFalse(hint.isRecent(2_001L))
        hint.record(3_000L, 500L)
        hint.clear()
        assertFalse(hint.isRecent(3_001L))
    }
}
