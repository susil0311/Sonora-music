package moe.susil.sonora.playback

/** One main-thread binding; a late completion must never reopen it. */
internal class ControllerConnectionLifetime<T : Any>(private val publishState: (T?) -> Unit) {
    var isOpen = true
        private set

    fun publish(value: T?) {
        if (isOpen) publishState(value)
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        publishState(null)
    }
}
