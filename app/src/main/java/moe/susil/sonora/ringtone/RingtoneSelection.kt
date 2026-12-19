package moe.susil.sonora.ringtone

import moe.susil.sonora.data.settings.DownloadQuality
import kotlin.math.roundToLong

/** The ringtone's own quality, never a mutation of the player's or downloads' settings. */
internal enum class RingtoneQuality(val source: DownloadQuality, val bitrateKbps: Int) {
    STANDARD(DownloadQuality.STANDARD, 128),
    HIGH(DownloadQuality.HIGH, 192),
    BEST(DownloadQuality.LOSSLESS, 256),
    ULTRA(DownloadQuality.LOSSLESS, 320),
}

internal data class RingtoneSelection(val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = endMs - startMs

    companion object {
        const val MAX_PRESET_MS = 30_000L

        fun initial(durationMs: Long): RingtoneSelection =
            RingtoneSelection(0L, minOf(durationMs, MAX_PRESET_MS))

        /** A short recording is selectable in its entirety; all others need at least one second. */
        fun clamp(startMs: Long, endMs: Long, durationMs: Long): RingtoneSelection {
            require(durationMs > 0)
            val minimum = minOf(1000L, durationMs)
            val start = startMs.coerceIn(0L, durationMs - minimum)
            return RingtoneSelection(start, endMs.coerceIn(start + minimum, durationMs))
        }

        fun fromSeconds(range: ClosedFloatingPointRange<Float>, durationMs: Long): RingtoneSelection =
            clamp((range.start * 1000).roundToLong(), (range.endInclusive * 1000).roundToLong(), durationMs)

        /** Parse custom seconds (up to millisecond precision), without silently shortening them. */
        fun customLengthMs(text: String, durationMs: Long): Long? {
            if (durationMs <= 0) return null
            val normalized = text.trim().replace(',', '.')
            if (!normalized.matches(Regex("[0-9]{1,9}(\\.[0-9]{1,3})?"))) return null
            val seconds = normalized.toDoubleOrNull() ?: return null
            val length = (seconds * 1000).roundToLong()
            return length.takeIf { it in minOf(1000L, durationMs)..durationMs }
        }

        /** Keep the chosen start unless the preset would run beyond the recording. */
        fun preset(startMs: Long, lengthMs: Long, durationMs: Long): RingtoneSelection {
            val length = lengthMs.coerceIn(minOf(1000L, durationMs), durationMs)
            val start = startMs.coerceIn(0L, durationMs - length)
            return RingtoneSelection(start, start + length)
        }
    }
}
