package moe.susil.sonora.playback

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DirectLookupPolicyTest {
    @Test fun policyChangeReleasesWaitingCallerWithoutCancellingSharedLookup() = runBlocking {
        val active = MutableStateFlow(true)
        val work = CompletableDeferred<String?>()
        val waiting = async {
            awaitDirectLookupResult(work, active.map { Unit }, { active.value }, { true })
        }
        yield()
        active.value = false
        assertNull(withTimeout(2_000L) { waiting.await() })
        assertFalse(work.isCompleted)
        work.complete("late")
        Unit
    }

    @Test fun sourceDisabledWhileWaitingCannotWin() = runBlocking {
        val active = MutableStateFlow(true)
        val eligible = MutableStateFlow(true)
        val work = CompletableDeferred<String?>()
        val waiting = async {
            awaitDirectLookupResult(work, active.map { Unit }, { active.value }, { eligible.value })
        }
        yield()
        eligible.value = false
        work.complete("stale")
        assertNull(withTimeout(2_000L) { waiting.await() })
    }

    @Test fun eligibleCompletedSourceIsAccepted() = runBlocking {
        val active = MutableStateFlow(true)
        val work = CompletableDeferred<String?>("preferred")
        assertEquals("preferred", withTimeout(2_000L) {
            awaitDirectLookupResult(work, active.map { Unit }, { active.value }, { true })
        })
    }

    @Test fun inactiveGateReturnsWithoutWaiting() = runBlocking {
        val active = MutableStateFlow(false)
        val work = CompletableDeferred<String?>()
        assertNull(withTimeout(2_000L) {
            awaitDirectLookupResult(work, active.map { Unit }, { active.value }, { true })
        })
        assertFalse(work.isCompleted)
        Unit
    }
}
