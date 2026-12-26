package moe.susil.sonora.playback

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class FastStartRaceTest {
    @Test fun youtubeStartsWithoutWaitingForAddon() = runBlocking {
        val addon = CompletableDeferred<String?>()
        assertNull(chooseFastStartSubstitute(CompletableDeferred(Result.success("youtube")), addon))
        assertFalse(addon.isCompleted)
        addon.complete("lossless")
        assertEquals("lossless", addon.await())
    }

    @Test fun alreadyReadyAddonWinsTie() = runBlocking {
        assertEquals("addon", chooseFastStartSubstitute(
            CompletableDeferred(Result.success("youtube")),
            CompletableDeferred<String?>("addon"),
        ))
    }

    @Test fun fasterAddonCanStillStartPlayback() = runBlocking {
        val youtube = CompletableDeferred<Result<String>>()
        assertEquals("addon", chooseFastStartSubstitute(youtube, CompletableDeferred<String?>("addon")))
        assertFalse(youtube.isCompleted)
        youtube.complete(Result.success("youtube"))
        Unit
    }

    @Test fun youtubeFailureWaitsForAddon() = runBlocking {
        val addon = CompletableDeferred<String?>()
        val decision = async {
            chooseFastStartSubstitute(CompletableDeferred(Result.failure(IllegalStateException("unavailable"))), addon)
        }
        yield()
        assertFalse(decision.isCompleted)
        addon.complete("addon")
        assertEquals("addon", decision.await())
    }
    @Test fun cancelledStartupCancelsBothUnownedLookups() {
        val youtube = CompletableDeferred<Result<String>>()
        val addon = CompletableDeferred<String?>()
        var cleaned = false
        try {
            withStartupRaceCleanup(youtube, addon, onFailure = { cleaned = true }) {
                throw CancellationException("skipped")
            }
        } catch (_: CancellationException) {
            assertTrue(cleaned)
            assertTrue(youtube.isCancelled)
            assertTrue(addon.isCancelled)
            return
        }
        fail("Cancellation must be propagated")
    }

    @Test fun successfulFallbackKeepsAddonAvailableForUpgrade() {
        val youtube = CompletableDeferred(Result.success("youtube"))
        val addon = CompletableDeferred<String?>()
        val selected = withStartupRaceCleanup(youtube, addon) { "youtube" }
        assertEquals("youtube", selected)
        assertFalse(addon.isCompleted)
        addon.cancel()
    }
}
