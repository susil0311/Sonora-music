@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package moe.susil.sonora.ui.screens

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import moe.susil.sonora.ui.player.PlayerDock

private data class CoverKey(val id: String, val source: String)

private class ReleaseMotion(val scope: SharedTransitionScope) {
    val selected = mutableStateOf<CoverKey?>(null)
}

private val LocalMotion = staticCompositionLocalOf<ReleaseMotion?> { null }
val LocalReleasePage = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }
val LocalAlbumDock = staticCompositionLocalOf<PlayerDock?> { null }

@Composable
fun ReleaseTransitionHost(enabled: Boolean, content: @Composable () -> Unit) {
    if (!enabled) {
        content()
        return
    }
    SharedTransitionLayout {
        val motion = remember(this) { ReleaseMotion(this) }
        CompositionLocalProvider(LocalMotion provides motion) { content() }
    }
}

@Composable
internal fun rememberCoverTap(id: String?, source: String, click: () -> Unit): () -> Unit {
    val motion = LocalMotion.current
    return if (id == null || motion == null) click else {
        {
            motion.selected.value = CoverKey(id, source)
            click()
        }
    }
}

@Composable
fun Modifier.releaseCover(id: String?, source: String? = null): Modifier {
    val motion = LocalMotion.current ?: return this
    val page = LocalReleasePage.current ?: return this
    val key = motion.selected.value ?: return this
    if (id != key.id || (source != null && source != key.source)) return this
    return with(motion.scope) {
        this@releaseCover.sharedElement(
            rememberSharedContentState(key), page,
            boundsTransform = { _, _ -> tween(300) },
        )
    }
}
