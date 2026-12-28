package moe.susil.sonora

import moe.susil.sonora.ui.screens.SupportReminderPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportReminderPolicyTest {
    private val hour = 3_600_000L
    private val week = 168 * hour
    private val start = 10 * week

    @Test fun firstPromptRequiresThirtyCompleteListeningSteps() {
        var state = SupportReminderPolicy()
        repeat(29) { state = state.tick() }
        assertFalse(state.pending)
        assertFalse(state.checkSlot(start, true).pending)
        state = state.tick()
        assertTrue(state.pending)
        val first = state.shown(start)
        assertFalse(first.pending)
        assertEquals(3, first.listens.size)
        assertEquals(first.listens.sorted(), first.listens)
        assertTrue((first.listens + first.openAt).all { it in (start + 6 * hour) until (start + week) })
    }

    private val schedule = SupportReminderPolicy(
        lastShownAt = start, windowStart = start, openAt = start + 6 * hour,
        listens = listOf(start + 8 * hour, start + 10 * hour, start + 48 * hour),
    )

    @Test fun minimumGapAppliesAcrossBothTriggers() {
        val due = start + 12 * hour
        assertFalse(schedule.checkSlot(due - 1, true).pending)
        assertFalse(schedule.checkSlot(due - 1, false).pending)
        val open = schedule.checkSlot(due, true)
        assertTrue(open.pending)
        assertEquals(0L, open.openAt)
        val shown = open.shown(due)
        assertFalse(shown.checkSlot(due + 12 * hour - 1, false).pending)
        assertFalse(shown.checkSlot(due + 12 * hour, true).pending)
        val listen = shown.checkSlot(due + 12 * hour, false)
        assertTrue(listen.pending)
        assertEquals(listOf(start + 48 * hour), listen.listens)
    }

    @Test fun missedWindowsResetWithoutAnImmediatePrompt() {
        val next = schedule.checkSlot(start + week, true)
        assertEquals(start + week, next.windowStart)
        assertFalse(next.pending)
        assertEquals(3, next.listens.size)
        assertFalse(schedule.copy(windowStart = 0L).checkSlot(start + hour, true).pending)
    }

    @Test fun optOutAndSnoozeAreRespected() {
        val off = schedule.copy(disabled = true)
        assertEquals(off, off.checkSlot(start + week, true))
        assertFalse(schedule.copy(snoozedAt = start).checkSlot(start + 60 * hour, false).pending)
        assertEquals(schedule, schedule.checkSlot(start - 1, false))
    }
}
