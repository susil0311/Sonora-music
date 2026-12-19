package moe.susil.sonora.playback

/**
 * Direct mode honours the configured optional source search wait, while
 * reserving ten seconds of the 25-second next-track window for fallback and
 * buffering when the preference is longer than that window can accommodate.
 */
internal fun directStartupWaitMs(configuredMs: Long): Long =
    configuredMs.coerceIn(0L, 15_000L)

/** A second reader joining a lookup inherits its remaining time, not a new wait. */
internal fun directRemainingWaitMs(budgetMs: Long, elapsedMs: Long): Long =
    (budgetMs - elapsedMs.coerceAtLeast(0L)).coerceAtLeast(0L)
