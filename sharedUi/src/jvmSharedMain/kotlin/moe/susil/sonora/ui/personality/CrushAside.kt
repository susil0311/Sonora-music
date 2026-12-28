package moe.susil.sonora.ui.personality

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

enum class CrushAside(val copy: String) {
    LIKE("Interesting choice. Should we read into that?"),
    REPEAT("Is it the song or the person it reminds you of?"),
    LYRICS("Picking a line for your next Instagram Note?"),
    SHARE("Share song · A confession in disguise?"),
    PLAYLIST("For yourself? Sure, let’s go with that."),
    ROOM("Two people, one queue. Interesting. Pick a song."),
    HISTORY("Any songs in here remind you of someone?"),
    AURA("A little hopeless romantic energy, perhaps?"),
}

// One draw per screen visit, never on each keystroke or playback tick.
@Composable
fun CrushAside.occasional(fallback: String): String {
    if (LocalVoice.current != Voice.FLIRTY) return fallback
    return if (remember(this) { kotlin.random.Random.nextInt(5) == 0 }) copy else fallback
}

/** Shared by player gestures. Use elapsed time so clock changes cannot reset the cooldown. */
class CrushNoticeGate {
    private var lastShown: Long? = null

    fun allow(nowMs: Long, draw: () -> Int = { kotlin.random.Random.nextInt(5) }): Boolean {
        lastShown?.let { if (nowMs - it < 120_000L) return false }
        if (draw() != 0) return false
        lastShown = nowMs
        return true
    }
}
