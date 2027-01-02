package com.mochyy.mochymusic.playback

/** Only player time and buffered position count as progress, not loading callbacks. */
internal class BufferProgress(position: Long, buffered: Long, now: Long) {
    private var lastPosition = position
    private var lastBuffered = buffered
    private var since = now

    fun stalled(position: Long, buffered: Long, now: Long, limit: Long): Boolean {
        if (position != lastPosition || buffered > lastBuffered) {
            since = now
            lastPosition = position
            lastBuffered = buffered
        }
        return now - since >= limit
    }
}

internal fun usableStreamUrl(expires: Long, now: Long, version: Long, active: Long): Boolean =
    version == active && expires - now > 30_000L
