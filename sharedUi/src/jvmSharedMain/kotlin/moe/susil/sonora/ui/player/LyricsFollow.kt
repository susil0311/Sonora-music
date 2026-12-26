package moe.susil.sonora.ui.player

import moe.susil.sonora.data.lyrics.LyricLine

internal enum class LyricsPanelMode {
    LOADING,
    EMPTY,
    PLAIN_TEXT,
    SYNCED,
}

internal data class LyricsFollowState(
    val trackKey: String,
    val pausedByUser: Boolean = false,
    val resumeGeneration: Int = 0,
)

internal fun classifyLyricsPanelMode(
    lines: List<LyricLine>,
    looking: Boolean,
): LyricsPanelMode = when {
    lines.isEmpty() && looking -> LyricsPanelMode.LOADING
    lines.isEmpty() -> LyricsPanelMode.EMPTY
    lines.any { it.timeMs > 0L } || (lines.size == 1 && lines.first().timeMs == 0L) -> LyricsPanelMode.SYNCED
    else -> LyricsPanelMode.PLAIN_TEXT
}

internal fun onLyricsManualScroll(
    state: LyricsFollowState,
    isSynced: Boolean,
    picking: Boolean,
): LyricsFollowState {
    if (!isSynced || picking || state.pausedByUser) return state
    return state.copy(pausedByUser = true)
}

internal fun onLyricsResumeFollow(state: LyricsFollowState): LyricsFollowState =
    state.copy(
        pausedByUser = false,
        resumeGeneration = state.resumeGeneration + 1,
    )

internal fun onLyricsTrackChanged(
    state: LyricsFollowState,
    newTrackKey: String,
): LyricsFollowState =
    if (state.trackKey == newTrackKey) state else LyricsFollowState(trackKey = newTrackKey)

internal fun shouldShowBackToCurrentLine(
    pausedByUser: Boolean,
    isSynced: Boolean,
    picking: Boolean,
    currentLine: Int,
    lineCount: Int,
): Boolean = isSynced && pausedByUser && !picking && currentLine in 0 until lineCount

/** Only initial placement jumps; following and returning remain smooth in every effects mode. */
internal fun shouldSnapLyricsFollow(
    placed: Boolean,
    resuming: Boolean,
): Boolean = !placed && !resuming

/** Reduced motion keeps the essential reading transition, without the long decorative travel. */
internal fun lyricFollowDuration(reduceMotion: Boolean, normalMs: Int): Int =
    if (reduceMotion) minOf(normalMs, 240) else normalMs
