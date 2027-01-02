package com.mochyy.mochymusic.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Portrait geometry from Sonora's discovery player. The sheet owns the moving
// artwork and output bar so they can continue travelling to the miniplayer.
internal val SonoraGutter = 30.dp
internal val SonoraPlayerWidth = 560.dp + SonoraGutter * 2
internal val SonoraVolumeHeight = 32.dp
internal val SonoraVolumeGap = 6.dp
internal val SonoraActionHeight = 44.dp
internal val SonoraDeviceHeight = 18.dp + 20.dp
internal val SonoraHeaderArt = 54.dp
internal val SonoraHeaderTop = 32.dp + 8.dp

internal fun Modifier.sonoraHeader() = wrapContentWidth().widthIn(max = SonoraPlayerWidth).fillMaxWidth()
    .padding(horizontal = SonoraGutter).padding(top = SonoraHeaderTop)

@Composable
internal fun PlayerControlStack(
    sonora: Boolean,
    volumeVisible: Boolean,
    fullBleed: Boolean = false,
    mochySpacer: Dp,
    topReserve: Dp,
    modifier: Modifier,
    details: @Composable () -> Unit,
    transport: @Composable () -> Unit,
) {
    if (!sonora) {
        Column(modifier) {
            details()
            Spacer(Modifier.height(mochySpacer))
            transport()
        }
        return
    }
    SonoraNowPlaying(modifier, volumeVisible, fullBleed, topReserve, details, transport)
}

@Composable
private fun SonoraNowPlaying(
    modifier: Modifier,
    volumeVisible: Boolean,
    fullBleed: Boolean,
    topReserve: Dp,
    details: @Composable () -> Unit,
    transport: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier,
        content = {
            Box { details() }
            Box(Modifier.padding(horizontal = SonoraGutter)) { transport() }
        },
    ) { children, bounds ->
        val loose = bounds.copy(minHeight = 0)
        val keys = children[1].measure(loose)
        val info = children[0].measure(loose.copy(maxHeight = (bounds.maxHeight - keys.height).coerceAtLeast(0)))
        val free = (bounds.maxHeight - keys.height - info.height).coerceAtLeast(0)
        // Reserve the sleeve before sharing excess height. Measure in one pass
        // so the previous frame's gap cannot feed back into the next frame.
        val sleeve = (bounds.maxWidth - 2 * SonoraGutter.roundToPx()).coerceAtLeast(0)
        val volumeSpace = if (volumeVisible) 0 else (SonoraVolumeHeight + SonoraVolumeGap).roundToPx()
        val base = 20.dp.roundToPx() + volumeSpace
        val half = ((free - topReserve.roundToPx() - sleeve - base) / 2).coerceIn(0, 24.dp.roundToPx())
        val run = (base + 2 * half).coerceAtMost(free)
        val above = if (volumeVisible) 8.dp.roundToPx() + half else run / 2 - 4.5.dp.roundToPx()
        val gap = above.coerceIn(0, run)
        // Use only spare space above transport. Keep the keys and lower controls anchored.
        val shift = if (fullBleed) (gap - 8.dp.roundToPx()).coerceIn(0, 10.dp.roundToPx()) else 0
        layout(bounds.maxWidth, info.height + keys.height + run) {
            info.placeRelative(0, shift)
            keys.placeRelative(0, info.height + gap)
        }
    }
}
