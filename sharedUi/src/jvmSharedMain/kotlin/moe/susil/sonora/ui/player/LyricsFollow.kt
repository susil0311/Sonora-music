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
    lines.any { it.timeMs > 0L } -> LyricsPanelMode.SYNCED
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

/** Initial placement and reduced motion never travel through unrelated lyrics. */
internal fun shouldSnapLyricsFollow(
    reduceMotion: Boolean,
    placed: Boolean,
    resuming: Boolean,
): Boolean = reduceMotion || (!placed && !resuming)
