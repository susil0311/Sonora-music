package moe.susil.sonora.ui

/** A short lifetime avoids repeatedly asking for the same typed prefix. */
private const val SEARCH_COMPLETION_TTL_MS = 120_000L

internal fun isSearchCompletionFresh(storedAtMs: Long, nowMs: Long): Boolean =
    nowMs >= storedAtMs && nowMs - storedAtMs < SEARCH_COMPLETION_TTL_MS

/** Full media search is optional; text completions always remain available. */
internal fun shouldFetchSearchMedia(
    query: String,
    hasMedia: Boolean,
    mediaChecked: Boolean,
    underPressure: Boolean,
): Boolean = query.length >= 3 && !hasMedia && !mediaChecked && !underPressure
