package moe.susil.sonora.playback

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackQueueRequestsTest {
    private fun request(position: Long) =
        PlaybackQueueRequestStore.Request(emptyList(), emptyList(), 0, position)

    @Test fun aLaterSelectionWinsEvenWhenItsQueueBuildFinishesFirst() {
        val store = PlaybackQueueRequestStore()
        val old = store.begin()
        val latest = store.begin()
        val selected = request(200)
        assertTrue(store.submit(latest, selected))
        assertFalse(store.submit(old, request(100)))
        store.discard(old)
        assertNull(store.take(old))
        assertSame(selected, store.take(latest))
        assertNull(store.take(latest))
    }

    @Test fun pausingDiscardsAQueueStillBeingBuiltOrWaitingAtTheService() {
        val store = PlaybackQueueRequestStore()
        val building = store.begin()
        store.cancelPending()
        assertFalse(store.submit(building, request(0)))
        val queued = store.begin()
        assertTrue(store.submit(queued, request(0)))
        store.cancelPending()
        assertNull(store.take(queued))
    }

    @Test fun aNewTapInvalidatesAnAlreadySubmittedOldRequest() {
        val store = PlaybackQueueRequestStore()
        val old = store.begin()
        assertTrue(store.submit(old, request(0)))
        val newer = store.begin()
        assertNull(store.take(old))
        assertTrue(store.submit(newer, request(1)))
        assertEquals(1L, store.take(newer)?.positionMs)
    }

    @Test fun aBufferingStartShowsPauseButAStoppedOrEndedTrackShowsPlay() {
        assertTrue(playbackRequested(true, Player.STATE_BUFFERING))
        assertTrue(playbackRequested(true, Player.STATE_READY))
        assertFalse(playbackRequested(false, Player.STATE_BUFFERING))
        assertFalse(playbackRequested(false, Player.STATE_READY))
        assertFalse(playbackRequested(true, Player.STATE_IDLE))
        assertFalse(playbackRequested(true, Player.STATE_ENDED))
    }
}
