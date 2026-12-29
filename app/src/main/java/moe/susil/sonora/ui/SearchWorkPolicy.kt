package moe.susil.sonora.ui

import moe.susil.sonora.data.model.SearchResult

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

private val whitespace = Regex("\\s+")

internal fun normalizedSearch(query: String): String =
    java.text.Normalizer.normalize(query, java.text.Normalizer.Form.NFC).trim().replace(whitespace, " ")

internal fun completionRows(input: String, rows: List<String>): List<String> {
    val seen = HashSet<String>()
    return buildList {
        fun key(value: String) = normalizedSearch(value).lowercase(java.util.Locale.ROOT)
        add(input)
        seen.add(key(input))
        for (row in rows) {
            val normalized = key(row)
            if (normalized.isNotBlank() && seen.add(normalized)) add(row)
            if (size == 12) break
        }
    }
}

internal fun searchResultKey(row: SearchResult): String = when (row) {
    is SearchResult.TopTrack -> "v:${row.song.videoId}"
    is SearchResult.Track -> "v:${row.song.videoId}"
    is SearchResult.Browse -> "b:${row.item.browseId}"
}
