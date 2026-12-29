package moe.susil.sonora.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

private val PageArrival = CubicBezierEasing(.2f, .8f, .2f, 1f)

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
): ContentTransform {
    if (reducedMotion) return EnterTransition.None togetherWith ExitTransition.None

    val motion = navigationMotion(initialState, targetState, livePageKeys, libraryTab)
    if (lightweightMotion) {
        // Avoid two overlapping full-screen compositions and alpha layers;
        // keep a quick directional entrance with no outgoing-page animation.
        val enter = when (motion) {
            NavigationMotion.TAB -> slideInVertically(tween(130, easing = FastOutSlowInEasing)) { it / 120 }
            NavigationMotion.FORWARD, NavigationMotion.BACK -> {
                val sign = if (motion == NavigationMotion.BACK) -direction else direction
                slideInHorizontally(tween(160, easing = FastOutSlowInEasing)) { sign * (it / 32) }
            }
        }
        return enter togetherWith ExitTransition.None
    }
    return when (motion) {
        NavigationMotion.TAB -> {
            // A quick entrance without a second overlapping feed or a dark crossfade.
            (fadeIn(tween(145, easing = PageArrival), initialAlpha = .76f) +
                slideInVertically(tween(210, easing = PageArrival)) { it / 60 }) togetherWith
                ExitTransition.None
        }
        NavigationMotion.FORWARD, NavigationMotion.BACK -> {
            val back = motion == NavigationMotion.BACK
            val sign = if (back) -direction else direction
            val duration = if (back) 215 else 260
            (fadeIn(tween(duration, easing = PageArrival), initialAlpha = .7f) +
                slideInHorizontally(tween(duration, easing = PageArrival)) { sign * (it / (if (back) 18 else 10)) }) togetherWith
                (fadeOut(tween(115, easing = FastOutSlowInEasing)) +
                    slideOutHorizontally(tween(115, easing = FastOutSlowInEasing)) { -sign * (it / (if (back) 12 else 30)) })
        }
    }
}
