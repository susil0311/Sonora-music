package com.mochyy.mochymusic

import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Sample a blocked main thread once. Never include intent extras, accounts or preference values. */
internal object StartupWatch {
    private const val TAG = "SonoraStartup"

    @Volatile private var stage = "application"

    fun mark(name: String) {
        stage = name
        Log.i(TAG, name)
    }

    fun start() {
        val main = Looper.getMainLooper()
        val handler = Handler(main)
        CoroutineScope(Dispatchers.Default).launch {
            // Include cold service startup just after the first frame. No ongoing watchdog.
            repeat(4) {
                val ack = java.util.concurrent.atomic.AtomicBoolean()
                handler.post { ack.set(true) }
                delay(4_000L)
                if (!ack.get()) {
                    val frames = main.thread.stackTrace.take(24).joinToString("\n")
                    Log.w(TAG, "Main thread stalled during $stage\n$frames")
                    return@launch
                }
            }
        }
    }
}
