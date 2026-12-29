package moe.susil.sonora.playback

import moe.susil.sonora.data.sources.StreamFormat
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
    @Test fun measuredBitrateOnlyFillsAMissingFloor() {
        assertNull(QualityUpgrade.upgradeFloor(null, -1))
        val opus = StreamFormat("opus")
        assertEquals(opus.copy(kbps = 156), QualityUpgrade.upgradeFloor(opus, 156))
        val declared = StreamFormat("aac", kbps = 320)
        assertEquals(declared, QualityUpgrade.upgradeFloor(declared, 160))
    }

    @Test fun smallerStartBufferOnlyOnKnownUnmeteredNetworks() {
        assertEquals(300, initialPlaybackBufferMs(false))
        assertEquals(500, initialPlaybackBufferMs(true))
        assertEquals(500, initialPlaybackBufferMs(null))
    }

    @Test fun playableSaavnDoesNotWaitForLosslessOrYoutube() = runBlocking {
        val youtube = CompletableDeferred<Result<String>>()
        val lossless = CompletableDeferred<String?>()
        val fast = CompletableDeferred("saavn")
        assertEquals("saavn", chooseFastStartSubstitute(youtube, lossless, fast))
        assertFalse(lossless.isCompleted)
        lossless.complete("flac")
        assertEquals("flac", awaitStartupUpgrade(lossless, fast))
        youtube.cancel()
    }

    @Test fun youtubeFailureStillAcceptsEarlySaavn() = runBlocking {
        val youtube = CompletableDeferred(Result.failure<String>(IllegalStateException()))
        val lossless = CompletableDeferred<String?>()
        val fast = CompletableDeferred<String>()
        val decision = async { chooseFastStartSubstitute(youtube, lossless, fast) }
        yield()
        fast.complete("saavn")
        assertEquals("saavn", decision.await())
        lossless.cancel()
    }

    @Test fun delayedLosslessSurvivesTheIntermediateUpgrade() = kotlinx.coroutines.test.runTest {
        val lossless = CompletableDeferred<String?>()
        assertEquals("saavn", awaitStartupUpgrade(lossless, CompletableDeferred("saavn")))
        assertFalse(lossless.isCancelled)
        lossless.complete("flac")
        assertEquals("flac", awaitStartupUpgrade(lossless, null))
    }

    @Test fun imminentLosslessSkipsAnIntermediateSwitch() = kotlinx.coroutines.test.runTest {
        val lossless = async<String?> { kotlinx.coroutines.delay(300); "flac" }
        assertEquals("flac", awaitStartupUpgrade(lossless, CompletableDeferred("saavn")))
    }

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
