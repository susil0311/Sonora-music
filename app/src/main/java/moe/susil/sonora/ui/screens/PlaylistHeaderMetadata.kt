package moe.susil.sonora.ui.screens

/**
 * Keep a playlist's catalogue count separate from the rows currently loaded.
 * Header subtitles sometimes include the count as part of the author credit.
 */
internal data class PlaylistHeaderMetadata(
    val credit: String,
    val loadedCount: Int,
    val totalCount: Int?,
    val incomplete: Boolean,
) {
    val partial: Boolean
        get() = totalCount != null && loadedCount > 0 && loadedCount < totalCount
}

/** Match an explicit trailing tally, never a number in a curator's name. */
private val playlistTrackTally = Regex(
    """(?:^|[,•·]\s*|\s+)([\p{Nd}]+(?:[,.'’\u00A0\u202F ][\p{Nd}]{3})*)\s+(?:songs?|tracks?)\s*$""",
    RegexOption.IGNORE_CASE,
)

private fun String.withoutTrackTally(): String =
    replace(playlistTrackTally, "").trim().trimEnd(',', '•', '·').trimEnd()

internal fun playlistHeaderMetadata(
    author: String?,
    creditParts: List<String>,
    reportedCount: Int?,
    loadedCount: Int,
    hasContinuation: Boolean,
): PlaylistHeaderMetadata {
    val authorParts = author.orEmpty().split('•', '·').map(String::trim)
    val cleanAuthor = authorParts.map { it.withoutTrackTally() }
        .filter(String::isNotBlank).joinToString(", ")
    val fallbackCredit = creditParts.map { it.withoutTrackTally() }
        .filter(String::isNotBlank).joinToString(", ")
    val embeddedCount = (authorParts + creditParts).firstNotNullOfOrNull { part ->
        playlistTrackTally.find(part)?.groupValues?.get(1)
            ?.filter(Char::isDigit)?.toIntOrNull()?.takeIf { it > 0 }
    }
    val total = maxOf(loadedCount, reportedCount?.takeIf { it > 0 } ?: embeddedCount ?: 0)
        .takeIf { it > 0 }
    return PlaylistHeaderMetadata(
        credit = cleanAuthor.ifBlank { fallbackCredit },
        loadedCount = loadedCount,
        totalCount = total,
        incomplete = hasContinuation || (total != null && loadedCount < total),
    )
}
