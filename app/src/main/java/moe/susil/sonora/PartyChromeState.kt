package moe.susil.sonora

import moe.susil.sonora.data.listentogether.ListenTogether
import moe.susil.sonora.playback.autoplayEnabledFor

/** Only the Listen Together fields which can change the app shell's UI. */
internal data class PartyChromeState(
    val code: String?,
    val controlsLocked: Boolean,
    val autoplayOverride: Boolean?,
    val playedVideoId: String?,
    val playedByName: String?,
) {
    val inParty: Boolean get() = code != null
}

internal fun partyChromeState(state: ListenTogether.State): PartyChromeState {
    val playback = state.playback
    return PartyChromeState(
        code = state.code,
        controlsLocked = state.controlsLocked,
        autoplayOverride = if (state.inParty) autoplayEnabledFor(state, false) else null,
        playedVideoId = playback.track?.videoId,
        playedByName = playback.startedByName?.takeIf(String::isNotBlank)
            ?: state.members.firstOrNull { it.memberId == playback.startedBy }
                ?.displayName?.takeIf(String::isNotBlank),
    )
}
