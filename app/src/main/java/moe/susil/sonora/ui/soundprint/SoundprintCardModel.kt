package moe.susil.sonora.ui.soundprint

import moe.susil.sonora.data.stats.ReplaySummary

/** Only the fields a listener has chosen to put on the public card. No account ID or handle. */
internal data class SoundprintCardStats(
    val topArtist: String?,
    val minutesListened: Long,
    val totalPlays: Int,
    val hasPartialMinute: Boolean,
)

internal data class SoundprintCardModel(
    val displayName: String,
    val waveformSeed: String,
    val stats: SoundprintCardStats?,
)

/** Use the existing nickname and recorded Replay totals. Never infer a favourite from no history. */
internal fun soundprintCardModel(
    nickname: String,
    guestLabel: String,
    summary: ReplaySummary?,
    includeStats: Boolean,
): SoundprintCardModel {
    val name = nickname.trim()
    val stats = summary
        ?.takeIf { includeStats && (it.totalMs > 0 || it.totalPlays > 0) }
        ?.let { replay ->
            SoundprintCardStats(
                topArtist = replay.artists.firstOrNull { it.title.isNotBlank() && (it.ms > 0 || it.plays > 0) }
                    ?.title?.trim(),
                minutesListened = replay.minutes.coerceAtLeast(0L),
                totalPlays = replay.totalPlays.coerceAtLeast(0),
                hasPartialMinute = replay.totalMs in 1L..59_999L,
            )
        }
    return SoundprintCardModel(
        displayName = name.ifBlank { guestLabel },
        waveformSeed = name.ifBlank { "Sonora" },
        stats = stats,
    )
}
