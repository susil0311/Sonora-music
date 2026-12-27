package moe.susil.sonora.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class CacheKeyFamilyIndexTest {
    @Test
    fun matchesExactAndRenditionKeysWithoutMatchingSimilarIds() {
        val keys = listOf("song#hifi", "song2", "song", "song#hifi#v2", "other#opus", "song2#hifi")
        val bases = setOf("song", "song#hifi", "other", "missing")
        val indexed = cacheKeysByBase(keys, bases)
        for (base in bases) {
            assertEquals(keys.filter { it == base || it.startsWith("$base#") }, indexed[base].orEmpty())
        }
    }

    @Test
    fun emptyRequestsAndEmptyCacheHaveNoMatches() {
        assertEquals(emptyMap<String, List<String>>(), cacheKeysByBase(listOf("a#b"), emptySet()))
        assertEquals(emptyMap<String, List<String>>(), cacheKeysByBase(emptyList(), setOf("a")))
    }
}
