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
    private val initialInstall = "44:1.0:1000"
    private val updatedInstall = "45:1.1:2000"

    @Test fun freshInstallIsImmediatelyEligible() {
        assertTrue(SupportReminderPolicy().isDue(initialInstall, start, false))
    }

    @Test fun installPromptDoesNotRepeatOnSameInstall() {
        val shown = SupportReminderPolicy().recordOpen(start).markShown(initialInstall, start, true)
        assertEquals(initialInstall, shown.lastShownInstall)
        assertFalse(shown.isDue(initialInstall, start, true))
    }

    @Test fun eachUpdateIsEligibleOnce() {
        val shown = SupportReminderPolicy().markShown(initialInstall, start, false)
        assertTrue(shown.isDue(updatedInstall, start + day, false))
        assertFalse(shown.markShown(updatedInstall, start + day, false).isDue(updatedInstall, start + day, false))
    }

    @Test fun replacingApkWithSameVersionStillCountsAsUpdate() {
        val shown = SupportReminderPolicy().markShown(initialInstall, start, false)
        assertTrue(shown.isInstallDue("44:1.0:2000"))
    }

    @Test fun quickResumesAndClockRollbackDoNotCount() {
        val first = SupportReminderPolicy().recordOpen(start)
        assertEquals(first, first.recordOpen(start + 29 * minute))
        assertEquals(first, first.recordOpen(start - day))
        assertEquals(2, first.recordOpen(start + 30 * minute).opensSincePrompt)
    }

    @Test fun firstPeriodicReminderStillNeedsFiveVisitsAndSevenDays() {
        var state = SupportReminderPolicy().recordOpen(start).markShown(initialInstall, start, true)
        repeat(3) { state = state.recordOpen(start + (it + 1) * day) }
        assertFalse(state.isPeriodicDue(start + 7 * day))
        state = state.recordOpen(start + 4 * day)
        assertFalse(state.isDue(initialInstall, start + 7 * day - 1, true))
        assertTrue(state.isDue(initialInstall, start + 7 * day, true))
        assertFalse(state.isDue(initialInstall, start + 7 * day, false))
    }

    @Test fun periodicReminderRepeatsAfterThirtyDaysAndFiveVisits() {
        val shown = start + 7 * day
        var state = (0..4).fold(SupportReminderPolicy()) { policy, i ->
            policy.recordOpen(start + i * day)
        }.recordOpen(shown).markShown(initialInstall, shown, true)
        assertEquals(0, state.opensSincePrompt)
        assertFalse(state.isPeriodicDue(shown + 30 * day))
        repeat(5) { state = state.recordOpen(shown + (it + 1) * day) }
        assertFalse(state.isPeriodicDue(shown + 30 * day - 1))
        assertTrue(state.isPeriodicDue(shown + 30 * day))
    }

    @Test fun updateBeforePeriodicDueDoesNotResetVisitCount() {
        val state = SupportReminderPolicy().recordOpen(start).markShown(initialInstall, start, true)
            .recordOpen(start + day).markShown(updatedInstall, start + day, true)
        assertEquals(2, state.opensSincePrompt)
        assertEquals(0L, state.lastShownAt)
    }

    @Test fun simultaneousUpdateAndPeriodicReminderAreSatisfiedByOnePrompt() {
        val now = start + 7 * day
        val state = (0..4).fold(SupportReminderPolicy()) { policy, i ->
            policy.recordOpen(start + i * day)
        }.recordOpen(now)
        val shown = state.markShown(updatedInstall, now, true)
        assertEquals(now, shown.lastShownAt)
        assertEquals(0, shown.opensSincePrompt)
        assertFalse(shown.isDue(updatedInstall, now, true))
        // An update can also show during a quick resume; coalesce the reminder
        // if its time and visit requirements have already been met.
        assertEquals(shown, state.markShown(updatedInstall, now, false))
    }

    @Test fun optingOutPreventsAllAutomaticPrompts() {
        val optedOut = SupportReminderPolicy(disabled = true)
        assertEquals(optedOut, optedOut.recordOpen(start))
        assertFalse(optedOut.isDue(initialInstall, start, true))
        assertFalse(optedOut.isDue(updatedInstall, start + 100 * day, true))
        val eligible = (0..4).fold(SupportReminderPolicy()) { policy, i ->
            policy.recordOpen(start + i * day)
        }
        assertFalse(eligible.copy(disabled = true).isDue(updatedInstall, start + 100 * day, true))
    }
}
