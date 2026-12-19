@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package moe.susil.sonora.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier

internal val LocalCoverOrigin = compositionLocalOf<MutableState<String?>?> { null }
private val LocalBridge = compositionLocalOf<SharedTransitionScope?> { null }
private val LocalDestination = compositionLocalOf<AnimatedVisibilityScope?> { null }

@Composable
fun BrowseArtworkHost(reduced: Boolean, content: @Composable () -> Unit) {
    if (reduced) content() else SharedTransitionLayout {
        val origin = remember { mutableStateOf<String?>(null) }
        CompositionLocalProvider(LocalBridge provides this, LocalCoverOrigin provides origin) { content() }
    }
}

@Composable
fun ArtworkDestination(scope: AnimatedVisibilityScope, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDestination provides scope) { content() }
}

@Composable
fun Modifier.browseArtwork(id: String?): Modifier {
    val bridge = LocalBridge.current ?: return this
    val page = LocalDestination.current ?: return this
    if (id.isNullOrBlank()) return this
    val start = this
    return with(bridge) {
        start.sharedElement(
            sharedContentState = rememberSharedContentState("release/$id"),
            animatedVisibilityScope = page,
            boundsTransform = { _, _ -> tween(360) },
        )
    }
}
