package moe.susil.sonora.data.recognition

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** In-process request only. MainActivity never accepts a public "record now" intent. */
internal object RecognitionLaunch {
    data class Request(val id: Long, val createdAt: Long, val autoStart: Boolean = true)
    private val _pending = MutableStateFlow<Request?>(null)
    val pending = _pending.asStateFlow()
    private var next = 0L

    fun open() = open(autoStart = true)

    fun open(autoStart: Boolean) {
        _pending.value = Request(++next, SystemClock.elapsedRealtime(), autoStart)
    }

    fun handled(request: Request) {
        if (_pending.value == request) _pending.value = null
    }
}
