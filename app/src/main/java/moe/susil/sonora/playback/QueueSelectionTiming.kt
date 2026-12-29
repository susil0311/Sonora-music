package moe.susil.sonora.playback

/** One local queue request can contribute at most one first-audio sample. */
internal class QueueSelectionTiming {
    private var id: String? = null
    private var startedAt = 0L

    fun begin(mediaId: String, requestedAt: Long, now: Long, local: Boolean): Long? {
        reset()
        if (!local || requestedAt !in 1L..now) return null
        id = mediaId
        startedAt = requestedAt
        return now - requestedAt
    }

    fun retainOnly(mediaId: String?) {
        if (id != mediaId) reset()
    }

    fun firstAudio(mediaId: String, now: Long): Long? {
        if (mediaId != id) return null
        val elapsed = now - startedAt
        reset()
        return elapsed.takeIf { it >= 0L }
    }

    fun reset() {
        id = null
        startedAt = 0L
    }
}
