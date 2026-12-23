package moe.susil.sonora.ui.startup

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.drawable.Animatable
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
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
                animateExit(activity, provider, AppSettings.lightweightMotion.value)
            }
        }
    }

    private fun animateExit(activity: AppCompatActivity, provider: SplashScreenViewProvider, lightweight: Boolean) {
        // Some Android launchers/OS versions expose a non-ImageView icon. In that
        // case keep the native icon intact and use the same safe fade-only exit.
        val iconMotion = (provider.iconView as? ImageView)?.takeUnless { lightweight }?.let { image ->
            runCatching {
                val animated = AppCompatResources.getDrawable(activity, R.drawable.avd_splash_orbit)
                if (animated is Animatable) {
                    image.setImageDrawable(animated)
                    animated
                } else null
            }.getOrNull()
        }

        // Draw two lightweight resonance rings inside the existing native splash window.
        // The exit duration is unchanged and never waits for a destination or data.
        val container = (provider.view as? ViewGroup)?.takeUnless { lightweight }
        val resonance = container?.let { root ->
            runCatching {
                ResonanceRings(activity, provider.iconView).also { rings ->
                    root.addView(rings, ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                    ))
                }
            }.getOrNull()
        }
        // One clock drives the pulse and the fade. The eased fade leaves the
        // opening pulse visible, then reveals the first app frame smoothly.
        val exitEase = PathInterpolator(0.40f, 0f, 0.65f, 1f)
        val fade = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (lightweight) 150L else EXIT_DURATION_MS
            interpolator = LinearInterpolator()
            addUpdateListener { animator ->
                val progress = animator.animatedFraction
                provider.view.alpha = 1f - exitEase.getInterpolation(progress)
                resonance?.progress = progress
            }
        }
        var removed = false
        var lifecycleObserver: DefaultLifecycleObserver? = null

        fun removeOnce() {
            if (removed) return
            removed = true
            runCatching { iconMotion?.stop() }
            resonance?.let { container?.removeView(it) }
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

/** Native draw-only rings; no extra splash Activity or Compose composition. */
private class ResonanceRings(context: Context, private val icon: View) : View(context) {
    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * resources.displayMetrics.density
    }
    private val here = IntArray(2)
    private val mark = IntArray(2)

    var progress = 0f
        set(value) { field = value; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (icon.width <= 0 || icon.height <= 0) return
        getLocationInWindow(here)
        icon.getLocationInWindow(mark)
        val cx = mark[0] - here[0] + icon.width * 0.5f
        val scale = minOf(icon.width, icon.height).toFloat()
        // The vector's orbit sits above its wordmark, at y=125 of the
        // 288-unit viewport in both night and day resources.
        val cy = mark[1] - here[1] + icon.height * 0.5f - scale * (19f / 288f)
        val night = (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val r = if (night) 245 else 34
        val g = if (night) 243 else 33
        val b = if (night) 239 else 37
        for (ring in 0..1) {
            val phase = (progress * 1.25f - ring * 0.22f).coerceIn(0f, 1f)
            if (phase <= 0f || phase >= 1f) continue
            val envelope = kotlin.math.sin(phase * kotlin.math.PI).toFloat()
            paint.color = Color.argb((envelope * 100f).toInt(), r, g, b)
            canvas.drawCircle(cx, cy, scale * (0.17f + phase * 0.24f), paint)
        }
    }
}
