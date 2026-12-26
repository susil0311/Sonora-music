package moe.susil.sonora.ui.screens

import java.time.Instant
import java.time.ZoneId

private const val MIN_OPEN_GAP = 30 * 60 * 1000L
private const val DAY = 24 * 60 * 60 * 1000L
private const val REQUIRED_ACTIVE_DAYS = 7
private const val REQUIRED_OPENS = 10

/** First ask uses active calendar days. Repeat and snooze use elapsed time across updates. */
internal data class SupportReminderPolicy(
    val lastOpenAt: Long = 0L,
    val opens: Int = 0,
    val activeDays: Int = 0,
    val lastShownAt: Long = 0L,
    val snoozedAt: Long = 0L,
    val disabled: Boolean = false,
) {
    fun recordOpen(now: Long, zone: ZoneId = ZoneId.systemDefault()): SupportReminderPolicy {
        if (disabled || now <= 0L || now < lastOpenAt ||
            (lastOpenAt > 0L && now - lastOpenAt < MIN_OPEN_GAP)
        ) return this
        fun date(time: Long) = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
        val newDay = lastOpenAt == 0L || date(now).isAfter(date(lastOpenAt))
        return copy(
            lastOpenAt = now,
            opens = (opens + 1).coerceAtMost(REQUIRED_OPENS),
            activeDays = if (newDay) (activeDays + 1).coerceAtMost(REQUIRED_ACTIVE_DAYS) else activeDays,
        )
    }

    fun isDue(now: Long): Boolean {
        if (disabled || now <= 0L || now < lastOpenAt) return false
        if (snoozedAt > 0L && now - snoozedAt < 7 * DAY) return false
        return if (lastShownAt > 0L) now - lastShownAt >= 5 * DAY
        else opens >= REQUIRED_OPENS && activeDays >= REQUIRED_ACTIVE_DAYS
    }

    fun markShown(now: Long) = copy(lastShownAt = now, snoozedAt = 0L)
    fun maybeLater(now: Long) = copy(snoozedAt = maxOf(now, lastShownAt))
}
