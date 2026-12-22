package moe.susil.sonora

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import moe.susil.sonora.data.RecommendationPreferences
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.sources.addon.AddonClient
import moe.susil.sonora.data.sources.addon.AddonStream
import moe.susil.sonora.data.sources.module.SharedCalls
import moe.susil.sonora.playback.LosslessPreloading
import org.junit.Assert.*
import org.junit.Test

class LosslessReliabilityTest {
    @Test
    fun expiryFormatsAndSafetyMargin() {
        val now = 1_800_000_000_000L
        val stream = AddonStream(url = "https://cdn.example/audio", expiresAt = JsonPrimitive(1_800_000_060L))
        assertEquals(now + 60_000L, stream.expiresAtMillis!!)
        assertTrue(stream.usableAt(now))
        assertFalse(stream.usableAt(now + 50_000L))
        assertEquals(now + 60_000L, stream.copy(expiresAt = JsonPrimitive(now + 60_000L)).expiresAtMillis!!)
        assertEquals(now + 60_000L, stream.copy(expiresAt = JsonPrimitive(java.time.Instant.ofEpochMilli(now + 60_000L).toString())).expiresAtMillis!!)
        assertFalse(stream.copy(url = "").usableAt(now))
    }

    @Test
    fun addonQualityAndManifest() {
        assertEquals("UHD", AddonClient.preferredLosslessOption(listOf("AAC", "HD", "UHD")))
        assertEquals("HD", AddonClient.preferredLosslessOption(listOf("AAC", "HD")))
        assertEquals("https://addon.example/token/manifest.json?key=x%2Fy",
            AddonClient.manifestUrl("https://addon.example/token/manifest.json?key=x%2Fy#section"))
    }

    @Test
    fun staleCompletedStreamIsFetchedAgain() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            var now = 0L
            var calls = 0
            val cache = SharedCalls<Long>(60_000, scope, now = { now }, isFresh = { it > now })
            suspend fun fetch() = cache.get("track", { "" }) { calls++; Result.success(now + 1000L) }
            assertEquals(1000L, fetch().getOrThrow())
            assertEquals(1000L, fetch().getOrThrow())
            now = 1001L
            assertEquals(2001L, fetch().getOrThrow())
            assertEquals(2, calls)
        } finally { scope.cancel() }
    }

    @Test
    fun recommendationExclusionsMatchCreditsNotSubstrings() {
        val rules = RecommendationPreferences.Rules(mapOf("hidden" to "Hidden"), setOf("Artist One"))
        assertFalse(rules.allows(Song("hidden", "Hidden", "Other", null)))
        assertFalse(rules.allows(Song("other", "Other", "Artist One, Artist Two", null)))
        assertTrue(rules.allows(Song("different", "Different", "Artist One Plus", null)))
    }

    @Test
    fun preloadByteBudgetIsBounded() {
        assertTrue(LosslessPreloading.bytesFor(12, 1400) > 2_000_000)
        assertEquals(16L * 1024 * 1024, LosslessPreloading.bytesFor(30, Int.MAX_VALUE))
    }
}
