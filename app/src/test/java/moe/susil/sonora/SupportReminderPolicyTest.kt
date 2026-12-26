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
    private val zone = java.time.ZoneOffset.UTC

    @Test fun freshInstallNeedsSevenActiveDaysAndTenSessions() {
        var state = SupportReminderPolicy()
        repeat(6) { state = state.recordOpen(start + it * day, zone) }
        assertFalse(state.isDue(start + 20 * day))
        repeat(4) { state = state.recordOpen(start + 5 * day + (it + 1) * 30 * minute, zone) }
        assertEquals(10, state.opens)
        assertEquals(6, state.activeDays)
        assertFalse(state.isDue(start + 6 * day))
        state = state.recordOpen(start + 6 * day, zone)
        assertTrue(state.isDue(start + 6 * day))
    }

    @Test fun sevenDaysAloneAreNotEnough() {
        val state = (0..6).fold(SupportReminderPolicy()) { s, i -> s.recordOpen(start + i * day, zone) }
        assertFalse(state.isDue(start + 7 * day))
    }

    @Test fun quickResumesAndClockRollbackDoNotCount() {
        val first = SupportReminderPolicy().recordOpen(start, zone)
        assertEquals(first, first.recordOpen(start + 29 * minute, zone))
        assertEquals(first, first.recordOpen(start - day, zone))
        assertEquals(2, first.recordOpen(start + 30 * minute, zone).opens)
    }

    @Test fun periodicReminderIsDueAtFiveDaysWithoutExtraVisitQuota() {
        val shown = SupportReminderPolicy().markShown(start)
        assertFalse(shown.isDue(start + 5 * day - 1))
        assertTrue(shown.isDue(start + 5 * day))
        assertFalse(shown.markShown(start + 5 * day).isDue(start + 6 * day))
    }

    @Test fun snoozeRunsFromTapAndThenReturnsToFiveDays() {
        val tap = start + minute
        val later = SupportReminderPolicy().markShown(start).maybeLater(tap)
        val due = tap + 7 * day
        assertFalse(later.isDue(start + 5 * day))
        assertFalse(later.isDue(due - 1))
        assertTrue(later.isDue(due))
        val next = later.markShown(due)
        assertEquals(0L, next.snoozedAt)
        assertTrue(next.isDue(due + 5 * day))
    }

    @Test fun optOutSurvivesEveryDeadline() {
        val off = SupportReminderPolicy(disabled = true, lastShownAt = start)
        assertEquals(off, off.recordOpen(start + day, zone))
        assertFalse(off.isDue(start + 100 * day))
    }
}
