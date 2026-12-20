package moe.susil.sonora.ui.startup

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.drawable.Animatable
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.splashscreen.SplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import moe.susil.sonora.R
import moe.susil.sonora.data.settings.AppSettings

/**
 * Uses AndroidX's single native starting window on every supported API level.
 * No keep-on-screen condition, artificial timer, second Activity or Compose overlay:
 * the system calls the exit listener when the app is ready to draw.
 */
internal object SonoraSplash {
    private const val EXIT_DURATION_MS = 300L

    fun install(activity: AppCompatActivity, splashScreen: SplashScreen, isRecreation: Boolean) {
        splashScreen.setOnExitAnimationListener { provider ->
            val animate = shouldAnimateSplash(
                reduceMotion = AppSettings.reduceAnimation.value,
                systemAnimatorsEnabled = ValueAnimator.areAnimatorsEnabled(),
                isRecreation = isRecreation,
            )
            if (!animate || activity.isFinishing || activity.isDestroyed ||
                !provider.view.isAttachedToWindow
            ) {
                provider.remove()
            } else {
                animateExit(activity, provider)
            }
        }
    }

    private fun animateExit(activity: AppCompatActivity, provider: SplashScreenViewProvider) {
        // Some Android launchers/OS versions expose a non-ImageView icon. In that
        // case keep the native icon intact and use the same safe fade-only exit.
        val iconMotion = (provider.iconView as? ImageView)?.let { image ->
            runCatching {
                val animated = AppCompatResources.getDrawable(activity, R.drawable.avd_splash_orbit)
                if (animated is Animatable) {
                    image.setImageDrawable(animated)
                    animated
                } else null
            }.getOrNull()
        }

        val fade = ObjectAnimator.ofFloat(provider.view, View.ALPHA, 1f, 0f).apply {
            duration = EXIT_DURATION_MS
            interpolator = AccelerateInterpolator(1.25f)
        }
        var removed = false
        var lifecycleObserver: DefaultLifecycleObserver? = null

        fun removeOnce() {
            if (removed) return
            removed = true
            runCatching { iconMotion?.stop() }
            lifecycleObserver?.let { activity.lifecycle.removeObserver(it) }
            provider.remove()
        }

        fade.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) = removeOnce()
            override fun onAnimationCancel(animation: Animator) = removeOnce()
        })

        // Don't leave a splash view or running drawable around if the user
        // backgrounds or destroys the activity during the exit transition.
        val observer = object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                fade.cancel()
                removeOnce()
            }

            override fun onDestroy(owner: LifecycleOwner) {
                fade.cancel()
                removeOnce()
            }
        }
        lifecycleObserver = observer
        activity.lifecycle.addObserver(observer)

        if (!removed) {
            // A drawable failure must never be able to hold the native splash.
            runCatching { iconMotion?.start() }
            try {
                fade.start()
            } catch (_: RuntimeException) {
                removeOnce()
            }
        }
    }
}

internal fun shouldAnimateSplash(
    reduceMotion: Boolean,
    systemAnimatorsEnabled: Boolean,
    isRecreation: Boolean,
): Boolean = !reduceMotion && systemAnimatorsEnabled && !isRecreation
