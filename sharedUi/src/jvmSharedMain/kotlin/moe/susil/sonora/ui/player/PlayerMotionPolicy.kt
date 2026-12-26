package moe.susil.sonora.ui.player

import kotlin.math.abs
import kotlin.math.roundToInt

/** One shared timing for sleeve collapse and queue travel. */
internal fun playerPanelTravelMs(lightweightMotion: Boolean): Int =
    if (lightweightMotion) 210 else 420

/**
 * Finish a drag in proportion to the remaining distance. Never restart a
 * full-length animation when releasing near an endpoint.
 */
internal fun queueTravelDurationMs(from: Float, target: Float, lightweightMotion: Boolean): Int =
    (playerPanelTravelMs(lightweightMotion) * abs(target - from).coerceIn(0f, 1f)).roundToInt()
