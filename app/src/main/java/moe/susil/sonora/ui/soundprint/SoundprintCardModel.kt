package moe.susil.sonora.ui.soundprint

import moe.susil.sonora.data.stats.RankedEntry
import moe.susil.sonora.data.stats.ReplayPeriod
import moe.susil.sonora.data.stats.ReplaySummary
import moe.susil.sonora.ui.onboarding.soundprintSamples
import java.util.Locale

/** Only the fields the listener has chosen to put on the public card. No account ID or handle. */
internal data class SoundprintCardStats(
    val topArtist: String?,
    val topGenre: String?,
    val minutesListened: Long,
    val totalPlays: Int,
    val hasPartialMinute: Boolean,
    val period: ReplayPeriod,
)

internal data class SoundprintCardModel(
    val displayName: String,
    val waveformSeed: String,
    val stats: SoundprintCardStats?,
    val waveform: List<Float>,
)

/**
 * Blend a small, weighted group of signatures rather than reseeding the entire name on
 * every play. More time with an artist moves the waveform gradually toward that artist;
 * a track played twice as often but with the same listening mix does not change its shape.
 * When listening time is absent, use play counts. No artwork, IDs or account data are used.
 */
private fun listeningMix(entries: List<RankedEntry>, kind: String): List<Float>? {
    val ranked = entries.filter { it.title.isNotBlank() && (it.ms > 0 || it.plays > 0) }.take(5)
    if (ranked.isEmpty()) return null
    val useTime = ranked.any { it.ms > 0 }
    val weighted = ranked.map { entry ->
        val weight = if (useTime) entry.ms.coerceAtLeast(0).toDouble()
            else entry.plays.coerceAtLeast(0).toDouble()
        val samples = soundprintSamples("$kind:${entry.title.trim().lowercase(Locale.ROOT)}")
        samples to weight
    }
    val total = weighted.sumOf { it.second }
    if (total <= 0.0) return null
    return List(weighted.first().first.size) { index ->
        (weighted.sumOf { (samples, weight) -> samples[index] * weight } / total).toFloat()
    }
}

/** The name-only waveform remains identical to onboarding; history is an optional layer. */
internal fun soundprintCardModel(
    nickname: String,
    guestLabel: String,
    summary: ReplaySummary?,
    includeStats: Boolean,
    includeGenres: Boolean = false,
): SoundprintCardModel {
    val name = nickname.trim()
    val seed = name.ifBlank { "Sonora" }
    val base = soundprintSamples(seed)
    val replay = summary?.takeIf { includeStats && (it.totalMs > 0 || it.totalPlays > 0) }
    val artists = replay?.artists.orEmpty()
    val genres = if (includeGenres) replay?.genres.orEmpty() else emptyList()
    val stats = replay?.let {
        SoundprintCardStats(
            topArtist = artists.firstOrNull { entry -> entry.title.isNotBlank() && (entry.ms > 0 || entry.plays > 0) }
                ?.title?.trim(),
            topGenre = genres.firstOrNull { entry -> entry.title.isNotBlank() && (entry.ms > 0 || entry.plays > 0) }
                ?.title?.trim(),
            minutesListened = it.minutes.coerceAtLeast(0L),
            totalPlays = it.totalPlays.coerceAtLeast(0),
            hasPartialMinute = it.totalMs in 1L..59_999L,
            period = it.period,
        )
    }
    val artistMix = listeningMix(artists, "artist")
    val genreMix = listeningMix(genres, "genre")
    val waveform = if (artistMix == null && genreMix == null) base else base.mapIndexed { index, value ->
        val artistWeight = if (artistMix == null) 0f else if (genreMix == null) 0.55f else 0.40f
        val genreWeight = if (genreMix == null) 0f else if (artistMix == null) 0.55f else 0.15f
        (value * (1f - artistWeight - genreWeight) +
            (artistMix?.get(index) ?: 0f) * artistWeight +
            (genreMix?.get(index) ?: 0f) * genreWeight).coerceIn(0f, 1f)
    }
    return SoundprintCardModel(
        displayName = name.ifBlank { guestLabel },
        waveformSeed = seed,
        stats = stats,
        waveform = waveform,
    )
}
