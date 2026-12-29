package moe.susil.sonora.playback.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.abs
import kotlin.math.sign

internal data class HeadPose(val pan: Float, val elevation: Float)

/** Camera coordinates are unmirrored. Positive camera yaw is the listener's left. */
internal class PoseFilter {
    private var centreX = 0f
    private var centreY = 0f
    private var frames = 0
    private var pan = 0f
    private var elevation = 0f

    fun reset() {
        centreX = 0f
        centreY = 0f
        frames = 0
        pan = 0f
        elevation = 0f
    }

    fun sample(yaw: Float, pitch: Float): HeadPose? {
        if (!yaw.isFinite() || !pitch.isFinite()) return null
        if (frames < 5) {
            centreX += yaw / 5f
            centreY += pitch / 5f
            frames++
            return null
        }
        fun offset(delta: Float, span: Float) =
            sign(delta) * ((abs(delta) - 2f) / span).coerceIn(0f, 1f)
        pan += .48f * (offset(yaw - centreX, 55f) - pan)
        elevation += .48f * (offset(centreY - pitch, 40f) - elevation)
        return HeadPose(pan, elevation)
    }
}

/** Session only. Camera callbacks run on Main. Audio reads a single immutable snapshot. */
internal object HeadMotion {
    val enabled = MutableStateFlow(false)
    val message = MutableStateFlow("")
    val recenter = MutableStateFlow(0)
    @Volatile var pose: HeadPose? = null
    fun start() {
        pose = null
        message.value = "Starting front camera…"
        enabled.value = true
    }
    fun stop(reason: String = "") {
        enabled.value = false
        pose = null
        message.value = reason
    }
}
