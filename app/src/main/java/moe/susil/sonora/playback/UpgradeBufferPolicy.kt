package moe.susil.sonora.playback

/**
 * Automatic quality searches are speculative. Leave a small, speed-adjusted
 * runway for the stream already playing, especially on a metered network.
 * The normal playback progress tick retries once its buffer has filled.
 * Manual quality requests are deliberately exempt.
 */
internal fun hasUpgradeBuffer(
    positionMs: Long,
    bufferedPositionMs: Long,
    playbackSpeed: Float,
    metered: Boolean?,
): Boolean {
    // Null is offline (or the network has not yet been classified).
    if (metered == null) return false
    if (positionMs < 0 || bufferedPositionMs < positionMs ||
        !playbackSpeed.isFinite() || playbackSpeed <= 0f) return false
    val minimumMs = if (metered) 6_000L else 3_000L
    return (bufferedPositionMs - positionMs) / playbackSpeed >= minimumMs
}

/** Only shorten the opening runway on a known unmetered connection. */
internal fun initialPlaybackBufferMs(metered: Boolean?): Int = if (metered == false) 300 else 500
