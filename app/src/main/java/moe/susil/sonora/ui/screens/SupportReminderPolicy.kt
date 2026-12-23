package moe.susil.sonora.ui.screens

private const val MIN_OPEN_GAP = 30 * 60 * 1000L
private const val FIRST_WAIT = 7 * 24 * 60 * 60 * 1000L
private const val REPEAT_WAIT = 30 * 24 * 60 * 60 * 1000L
private const val REQUIRED_OPENS = 5

/** Install/update prompts and the original periodic reminders share one opt-out. */
internal data class SupportReminderPolicy(
    val firstOpenAt: Long = 0L,
    val lastOpenAt: Long = 0L,
    val lastShownAt: Long = 0L,
    val opensSincePrompt: Int = 0,
    val lastShownInstall: String? = null,
    val disabled: Boolean = false,
) {
    fun recordOpen(now: Long): SupportReminderPolicy = when {
        disabled || now <= 0L -> this
        firstOpenAt == 0L -> copy(firstOpenAt = now, lastOpenAt = now, opensSincePrompt = 1)
        now < lastOpenAt || now - lastOpenAt < MIN_OPEN_GAP -> this
        else -> copy(lastOpenAt = now, opensSincePrompt = (opensSincePrompt + 1).coerceAtMost(REQUIRED_OPENS))
    }

    fun isInstallDue(installId: String): Boolean =
        !disabled && lastShownInstall != installId

    fun isPeriodicDue(now: Long): Boolean =
        !disabled && firstOpenAt > 0L && now >= lastOpenAt &&
            opensSincePrompt >= REQUIRED_OPENS &&
            now - firstOpenAt >= FIRST_WAIT &&
            (lastShownAt == 0L || now - lastShownAt >= REPEAT_WAIT)

    fun isDue(installId: String, now: Long, allowPeriodic: Boolean): Boolean =
        isInstallDue(installId) || (allowPeriodic && isPeriodicDue(now))

    /** An update does not reset the original periodic schedule unless both are due. */
    fun markShown(installId: String, now: Long, allowPeriodic: Boolean): SupportReminderPolicy {
        val shown = copy(lastShownInstall = installId)
        return if ((allowPeriodic || isInstallDue(installId)) && isPeriodicDue(now)) {
            shown.copy(lastShownAt = now, opensSincePrompt = 0)
        } else {
            shown
        }
    }
}
