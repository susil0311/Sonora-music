package moe.susil.sonora.ui.screens

import kotlin.random.Random

internal const val LISTEN_STEP_MS = 10_000L
internal const val FIRST_REMINDER_MS = 300_000L
internal const val QUALIFYING_LISTEN_MS = 30_000L
private const val HOUR = 3_600_000L
private const val WEEK = 168 * HOUR

/** One open and three listening opportunities per window. Missed slots never stack. */
internal data class SupportReminderPolicy(
    val playedMs: Long = 0L,
    val lastShownAt: Long = 0L,
    val windowStart: Long = 0L,
    val openAt: Long = 0L,
    val listens: List<Long> = emptyList(),
    val pending: Boolean = false,
    val snoozedAt: Long = 0L,
    val disabled: Boolean = false,
) {
    private fun schedule(now: Long): SupportReminderPolicy {
        fun next() = now + Random.nextLong(6 * HOUR, WEEK)
        return copy(windowStart = now, openAt = next(), listens = List(3) { next() }.sorted())
    }

    fun tick(): SupportReminderPolicy {
        if (disabled || pending || lastShownAt != 0L) return this
        val total = (playedMs + LISTEN_STEP_MS).coerceAtMost(FIRST_REMINDER_MS)
        return copy(playedMs = total, pending = total == FIRST_REMINDER_MS)
    }

    fun checkSlot(now: Long, appOpen: Boolean): SupportReminderPolicy {
        if (disabled || pending || lastShownAt == 0L || now < lastShownAt) return this
        if (windowStart == 0L || now - windowStart >= WEEK) return schedule(now)
        if (now - lastShownAt < 12 * HOUR || (snoozedAt > 0 && now - snoozedAt < WEEK)) return this
        return when {
            appOpen && openAt in 1L..now -> copy(openAt = 0, pending = true)
            !appOpen && listens.any { it <= now } -> copy(listens = listens.filter { it > now }, pending = true)
            else -> this
        }
    }

    fun shown(now: Long): SupportReminderPolicy {
        val next = if (windowStart == 0L) schedule(now) else this
        return next.copy(pending = false, lastShownAt = now, snoozedAt = 0L)
    }
}
