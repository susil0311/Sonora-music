package com.mochyy.mochymusic.ui.player

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.isSupported
import androidx.compose.ui.graphics.layer.drawLayer

// Apply outside the content's own fades so the destination is the player artwork.
internal fun Modifier.sonoraAdd(enabled: Boolean, strength: Float = 0.73f): Modifier =
    if (!enabled || !BlendMode.Plus.isSupported()) this else drawWithCache {
        val glyphs = obtainGraphicsLayer().apply {
            blendMode = BlendMode.Plus
            alpha = strength
        }
        onDrawWithContent {
            glyphs.record { this@onDrawWithContent.drawContent() }
            drawLayer(glyphs)
        }
    }

// A neutral mask lets the artwork supply the hue. A small additive pass keeps
// controls visible over black, where multiplying brightness alone has no effect.
internal fun Modifier.sonoraDodge(ink: Color?): Modifier {
    if (ink == null) return this
    if (!BlendMode.ColorDodge.isSupported()) return sonoraAdd(true)
    return drawWithCache {
        val tint = ColorFilter.tint(ink)
        val floor = obtainGraphicsLayer().apply {
            colorFilter = tint
            blendMode = BlendMode.Plus
            alpha = 0.12f
        }
        val dodge = obtainGraphicsLayer().apply {
            colorFilter = tint
            blendMode = BlendMode.ColorDodge
        }
        onDrawWithContent {
            floor.record { this@onDrawWithContent.drawContent() }
            dodge.record { this@onDrawWithContent.drawContent() }
            drawLayer(floor)
            drawLayer(dodge)
        }
    }
}
