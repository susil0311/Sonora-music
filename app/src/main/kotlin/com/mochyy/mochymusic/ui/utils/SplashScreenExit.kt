package com.mochyy.mochymusic.ui.utils

import android.view.View
import android.view.ViewTreeObserver

/** Post after an actual draw, including when a pre-draw was cancelled for another layout. */
internal fun View.afterFirstDraw(action: () -> Unit) {
    val observer = viewTreeObserver
    observer.addOnDrawListener(object : ViewTreeObserver.OnDrawListener {
        private var posted = false

        override fun onDraw() {
            if (posted) return
            posted = true
            // Android forbids removing a draw listener from inside onDraw.
            post {
                val current = if (observer.isAlive) observer else viewTreeObserver
                if (current.isAlive) current.removeOnDrawListener(this)
                action()
            }
        }
    })
}
