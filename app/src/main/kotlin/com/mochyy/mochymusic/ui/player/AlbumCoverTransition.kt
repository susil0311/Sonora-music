package com.mochyy.mochymusic.ui.player

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.ui.utils.AppMotion
import com.mochyy.mochymusic.ui.utils.resize

// Scoped to one activity. A disappearing navigation entry may only release its own sleeve.
internal class AlbumCoverTransition {
    class Sleeve(val album: String, val url: String) {
        var bounds by mutableStateOf(Rect.Zero)
    }
    class Target(val album: String, val rect: () -> FloatArray)
    var sleeve by mutableStateOf<Sleeve?>(null)
    var target by mutableStateOf<Target?>(null)
    var ready by mutableStateOf<Sleeve?>(null)

    fun opacity(p: Float): Float {
        if (p <= 0f || p >= 1f || !AppMotion.enabled) return 0f
        val source = sleeve ?: return 0f
        if (source !== ready || source.album != target?.album || source.bounds.isEmpty) return 0f
        return minOf(p / 0.12f, (1f - p) / 0.25f).coerceIn(0f, 1f)
    }
}

internal val LocalAlbumTransition = staticCompositionLocalOf { AlbumCoverTransition() }

@Composable
internal fun albumSource(album: String, url: String): Modifier {
    val transition = LocalAlbumTransition.current
    val source = remember(album, url) { AlbumCoverTransition.Sleeve(album, url) }
    DisposableEffect(transition, source) {
        transition.sleeve = source
        onDispose { if (transition.sleeve === source) transition.sleeve = null }
    }
    return Modifier.onGloballyPositioned {
        val bounds = it.boundsInRoot()
        source.bounds = if (bounds.width >= it.size.width - 1f && bounds.height >= it.size.height - 1f) bounds else Rect.Zero
    }
}

@Composable
internal fun AlbumCoverFlight(progress: () -> Float) {
    val transition = LocalAlbumTransition.current
    val source = transition.sleeve ?: return
    val target = transition.target ?: return
    if (source.album != target.album || !AppMotion.enabled) return
    val origin = remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    DisposableEffect(source, target) {
        onDispose { if (transition.ready === source) transition.ready = null }
    }
    key(source, target) {
        AsyncImage(
            model = source.url.resize(544, 544), contentDescription = null,
            contentScale = ContentScale.Crop,
            onSuccess = { transition.ready = source },
            modifier = Modifier.size(240.dp)
                .onGloballyPositioned { origin.value = it.positionInRoot() }
                .graphicsLayer {
                    val p = progress()
                    alpha = transition.opacity(p)
                    if (alpha <= 0f) return@graphicsLayer
                    val from = source.bounds
                    val to = target.rect()
                    val t = p * p * (3f - 2f * p)
                    val side = androidx.compose.ui.util.lerp(from.width, maxOf(to[2], to[3]), t)
                    transformOrigin = TransformOrigin.Center
                    scaleX = side / size.width.coerceAtLeast(1f)
                    scaleY = scaleX
                    translationX = androidx.compose.ui.util.lerp(from.center.x, to[0] + to[2] / 2, t) - origin.value.x - size.width / 2
                    translationY = androidx.compose.ui.util.lerp(from.center.y, to[1] + to[3] / 2, t) - origin.value.y - size.height / 2
                    shape = androidx.compose.foundation.shape.RoundedCornerShape((16f * (1f - t) / scaleX.coerceAtLeast(0.01f)).dp)
                    clip = true
                },
        )
    }
}
