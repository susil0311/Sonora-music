package moe.susil.sonora.playback

import androidx.media3.common.Player
import moe.susil.sonora.data.model.QueueTier
import moe.susil.sonora.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackQueueRequestsTest {
    private fun request(position: Long) =
        PlaybackQueueRequestStore.Request(emptyList(), emptyList(), 0, position)

    @Test fun onlyFreshOutputForTheRequestedSongCompletesTheHandoff() {
        val store = PlaybackQueueRequestStore()
        val since = System.nanoTime()
        assertFalse(store.outputStartedSince("welcome", since))
        store.noteAudioOutput("other")
        assertFalse(store.outputStartedSince("welcome", since))
        store.noteAudioOutput("welcome")
        assertTrue(store.outputStartedSince("welcome", since))
        assertFalse(store.outputStartedSince("welcome", Long.MAX_VALUE))
    }

    @Test fun onlyExplicitTransfersPrepareWithoutPlaying() {
        val store = PlaybackQueueRequestStore()
        val token = store.begin()
        assertFalse(request(0).prepareOnly)
        assertTrue(store.submit(token, request(1200).copy(prepareOnly = true)))
        assertTrue(store.take(token)?.prepareOnly == true)
    }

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

    @Test fun pendingStartIsVisibleBeforeQueueItemsExistAndClearsOnConsumption() {
        val store = PlaybackQueueRequestStore()
        assertFalse(store.hasPending.value)
        val first = store.begin()
        assertTrue(store.hasPending.value)
        assertTrue(store.isCurrent(first))
        val second = store.begin()
        assertFalse(store.isCurrent(first))
        assertTrue(store.isCurrent(second))
        store.discard(first)
        assertTrue(store.hasPending.value)
        assertNull(store.take(first))
        assertTrue(store.submit(second, request(0)))
        assertTrue(store.hasPending.value)
        assertEquals(0L, store.take(second)?.positionMs)
        assertFalse(store.hasPending.value)
    }

    @Test fun cancellingWhileBuildingClearsPendingTransportImmediately() {
        val store = PlaybackQueueRequestStore()
        val token = store.begin()
        store.cancelPending()
        assertFalse(store.hasPending.value)
        assertFalse(store.isCurrent(token))
        assertFalse(store.submit(token, request(0)))
    }

    @Test fun shufflePlanningKeepsDuplicatesAndDoesNotChangeLiveOrder() {
        fun song(id: String, tier: QueueTier = QueueTier.CONTEXT) =
            Song(videoId = id, title = id, artist = "Artist", thumbnailUrl = null, queueTier = tier)
        val same = song("same")
        val songs = listOf(same, song("queued", QueueTier.USER_QUEUE), same, song("auto", QueueTier.AUTOPLAY))
        val before = QueueShuffle.originalOrder
        val order = QueueShuffle.planStartingIndices(songs, 2)
        assertEquals(listOf(2, 1, 0, 3), order)
        assertEquals(before, QueueShuffle.originalOrder)
    }
}
