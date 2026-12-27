/*
 * Vendored from Kyant0/backdrop v2.0.0 (io.github.kyant0:backdrop)
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant0, Apache License 2.0
 *
 * Vendored so the library ships as source with this app (binary AARs compiled
 * against older Compose broke at runtime) and to add a backdrop resolution
 * scale for cheaper effect rendering. KMP expect/actual declarations were
 * merged into this single Android source set. Package renamed accordingly.
 */
package moe.susil.sonora.ui.components.backdrop.effects

import androidx.annotation.FloatRange
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import moe.susil.sonora.ui.components.backdrop.BackdropEffectScope
import moe.susil.sonora.ui.components.backdrop.isRenderEffectSupported

// Only cache standalone effects. A chained effect owns its input and
// must never retain another surface's rendering pipeline.
private data class BlurKey(val radius: Float, val edge: TileMode)
private val standaloneBlurs = android.util.LruCache<BlurKey, androidx.compose.ui.graphics.RenderEffect>(48)

internal fun sharedBlur(radius: Float, edge: TileMode): androidx.compose.ui.graphics.RenderEffect {
    val key = BlurKey(radius, edge)
    return standaloneBlurs.get(key) ?: BlurEffect(radius, radius, edge).also {
        standaloneBlurs.put(key, it)
    }
}

fun BackdropEffectScope.blur(
    @FloatRange(from = 0.0) radius: Float,
    edgeTreatment: TileMode = TileMode.Clamp
) {
    if (!isRenderEffectSupported()) return
    if (radius <= 0f) return

    if (edgeTreatment != TileMode.Clamp || renderEffect != null) {
        if (radius > padding) {
            padding = radius
        }
    }

    renderEffect = if (renderEffect == null) sharedBlur(radius, edgeTreatment) else
        BlurEffect(
            renderEffect,
            radius,
            radius,
            edgeTreatment
        )
}
