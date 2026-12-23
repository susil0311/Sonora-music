package moe.susil.sonora

import moe.susil.sonora.ui.screens.SupportReminderPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportReminderPolicyTest {
    private val minute = 60_000L
    private val day = 24 * 60 * minute
    private val start = 100 * day

    @Test fun quickResumesAndClockRollbackDoNotCount() {
        val first = SupportReminderPolicy().recordOpen(start)
        assertEquals(first, first.recordOpen(start + 29 * minute))
        assertEquals(first, first.recordOpen(start - day))
        assertEquals(2, first.recordOpen(start + 30 * minute).opensSincePrompt)
    }

    @Test fun firstReminderNeedsBothFiveVisitsAndSevenDays() {
        var state = SupportReminderPolicy().recordOpen(start)
        repeat(3) { state = state.recordOpen(start + (it + 1) * day) }
        assertFalse(state.isDue(start + 7 * day))
        state = state.recordOpen(start + 4 * day)
        assertFalse(state.isDue(start + 7 * day - 1))
        assertTrue(state.isDue(start + 7 * day))
    }

    @Test fun showingResetsVisitsAndStartsThirtyDayCooldown() {
        val shown = start + 7 * day
        var state = (0..4).fold(SupportReminderPolicy()) { policy, i ->
            policy.recordOpen(start + i * day)
        }.recordOpen(shown).markShown(shown)
        assertEquals(0, state.opensSincePrompt)
        assertFalse(state.isDue(shown + 30 * day))
        repeat(5) { state = state.recordOpen(shown + (it + 1) * day) }
        assertFalse(state.isDue(shown + 30 * day - 1))
        assertTrue(state.isDue(shown + 30 * day))
    }

    @Test fun optingOutPreventsAllFutureAutomaticPrompts() {
        val optedOut = SupportReminderPolicy(disabled = true)
        assertEquals(optedOut, optedOut.recordOpen(start))
        assertFalse(optedOut.isDue(start + 100 * day))
        val eligible = (0..4).fold(SupportReminderPolicy()) { policy, i ->
            policy.recordOpen(start + i * day)
        }
        assertFalse(eligible.copy(disabled = true).isDue(start + 100 * day))
    }
}
