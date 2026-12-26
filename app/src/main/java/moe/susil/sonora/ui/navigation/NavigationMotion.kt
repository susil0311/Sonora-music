package moe.susil.sonora.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

internal enum class NavigationMotion { TAB, FORWARD, BACK }

internal fun navigationMotion(
    initial: AppDestination,
    target: AppDestination,
    livePageKeys: List<String>,
    libraryTab: Int,
): NavigationMotion {
    val library = AppDestination.Tab(libraryTab)
    fun AppDestination.isShowAll() =
        (this as? AppDestination.Route)?.entry?.route is AppRoute.LibraryShowAll

    return when {
        initial is AppDestination.Tab && target is AppDestination.Tab -> NavigationMotion.TAB
        (initial.isShowAll() && target == library) ||
            (target.isShowAll() && initial == library) -> NavigationMotion.TAB
        initial is AppDestination.Tab -> NavigationMotion.FORWARD
        target is AppDestination.Tab || initial.key !in livePageKeys -> NavigationMotion.BACK
        else -> NavigationMotion.FORWARD
    }
}

/**
 * Keep motion close to the content: the shared player and navigation chrome
 * stay in place. Pages are transparent, so avoid fading both through zero.
 */
internal fun AnimatedContentTransitionScope<AppDestination>.navigationTransition(
    livePageKeys: List<String>,
    libraryTab: Int,
    direction: Int,
    reducedMotion: Boolean,
    lightweightMotion: Boolean = false,
    snappy: Boolean = false,
): ContentTransform {
    if (reducedMotion) return EnterTransition.None togetherWith ExitTransition.None

    val motion = navigationMotion(initialState, targetState, livePageKeys, libraryTab)
    val tabMs = if (snappy) 90 else 160
    val backMs = if (snappy) 110 else 180
    val forwardMs = if (snappy) 120 else 210
    val exitMs = if (snappy) 75 else 115
    if (lightweightMotion) {
        // Avoid two overlapping full-screen compositions and alpha layers;
        // keep a quick directional entrance with no outgoing-page animation.
        val enter = when (motion) {
            NavigationMotion.TAB -> slideInVertically(tween(if (snappy) 90 else 130, easing = FastOutSlowInEasing)) { it / 120 }
            NavigationMotion.FORWARD, NavigationMotion.BACK -> {
                val sign = if (motion == NavigationMotion.BACK) -direction else direction
                slideInHorizontally(tween(if (snappy) 110 else 160, easing = FastOutSlowInEasing)) { sign * (it / 32) }
            }
        }
        return enter togetherWith ExitTransition.None
    }
    return when (motion) {
        NavigationMotion.TAB -> {
            // A quick entrance without a second overlapping feed or a dark crossfade.
            (fadeIn(tween(tabMs, easing = FastOutSlowInEasing), initialAlpha = .86f) +
                slideInVertically(tween(tabMs, easing = FastOutSlowInEasing)) { it / 100 }) togetherWith
                ExitTransition.None
        }
        NavigationMotion.FORWARD, NavigationMotion.BACK -> {
            val back = motion == NavigationMotion.BACK
            val sign = if (back) -direction else direction
            val duration = if (back) backMs else forwardMs
            (fadeIn(tween(duration, easing = FastOutSlowInEasing), initialAlpha = .7f) +
                slideInHorizontally(tween(duration, easing = FastOutSlowInEasing)) { sign * (it / 16) }) togetherWith
                (fadeOut(tween(exitMs, easing = FastOutSlowInEasing)) +
                    slideOutHorizontally(tween(exitMs, easing = FastOutSlowInEasing)) { -sign * (it / 36) })
        }
    }
}
