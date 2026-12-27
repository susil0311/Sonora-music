package moe.susil.sonora.data.search

/** A process-local lease shared by voice search and song identification. */
class MicrophoneCaptureGate {
    private var owner: Any? = null

    @Synchronized
    fun tryAcquire(): Lease? {
        if (owner != null) return null
        val token = Any()
        owner = token
        return Lease(this, token)
    }

    @Synchronized
    private fun release(token: Any) {
        if (owner === token) owner = null
    }

    class Lease internal constructor(
        private val gate: MicrophoneCaptureGate,
        private val token: Any,
    ) : AutoCloseable {
        override fun close() = gate.release(token)
    }

    companion object {
        val shared = MicrophoneCaptureGate()
    }
}
