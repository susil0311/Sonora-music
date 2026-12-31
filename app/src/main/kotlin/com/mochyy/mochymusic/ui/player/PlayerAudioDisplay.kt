package com.mochyy.mochymusic.ui.player

import androidx.compose.runtime.Composable
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.SonoraBadgeKey
import com.mochyy.mochymusic.constants.SonoraStatsKey
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference

internal enum class PlayerAudioDisplay(val label: Int) {
    HEADER(R.string.player_audio_header),
    TITLE(R.string.player_audio_title),
    TIMELINE(R.string.player_audio_timeline),
    OFF(R.string.player_audio_off),
}

private val audioDisplayKey = stringPreferencesKey("sonoraAudioDisplayV1")

@Composable
internal fun rememberSonoraAudioDisplay(): Pair<PlayerAudioDisplay, (PlayerAudioDisplay) -> Unit> {
    // Preserve old selections until the user explicitly chooses a location.
    val (stats) = rememberPreference(SonoraStatsKey, defaultValue = false)
    val (badge) = rememberPreference(SonoraBadgeKey, defaultValue = false)
    val fallback = when {
        stats -> PlayerAudioDisplay.HEADER
        badge -> PlayerAudioDisplay.TITLE
        else -> PlayerAudioDisplay.TIMELINE
    }
    val (display, change) = rememberEnumPreference(audioDisplayKey, defaultValue = fallback)
    val select: (PlayerAudioDisplay) -> Unit = { change(it) }
    return display to select
}
