package moe.susil.sonora

import moe.susil.sonora.ui.components.PlaylistSearchIndex
import org.junit.Assert.assertEquals
import org.junit.Test

/** Add to playlist's Find a playlist box. */
class PlaylistFilterTest {
    private val names = listOf("Nepali Rock", "Road Trip", "rock classics", "Beyoncé mix")
    private val index = PlaylistSearchIndex(names) { it }
    private fun find(query: String) = index.find(query)

    @Test
    fun repeatedQueriesReuseNamesAndPreserveDuplicateRows() {
        var reads = 0
        val rows = listOf("Singing", "Rock", "Singing")
        val search = PlaylistSearchIndex(rows) { reads++; it }
        assertEquals(listOf("Singing", "Singing"), search.find("s"))
        assertEquals(listOf("Singing", "Singing"), search.find("sing"))
        assertEquals(rows.size, reads)
    }

    @Test
    fun everyPlaylistForABlankSearch() = assertEquals(names, find("  "))

    @Test
    fun everyWordInAnyOrderAndCase() {
        assertEquals(listOf("Nepali Rock", "rock classics"), find("ROCK"))
        assertEquals(listOf("Nepali Rock"), find("rock nep"))
        assertEquals(emptyList<String>(), find("jazz"))
    }

    @Test
    fun accentsDoNotMatter() = assertEquals(listOf("Beyoncé mix"), find("beyonce"))

    @Test
    fun tamilAndHindiVowelMarksStayDistinct() {
        val search = PlaylistSearchIndex(listOf("கால்", "கில்", "गीत", "गत", "Beyoncé")) { it }
        assertEquals(listOf("கால்"), search.find("கா"))
        assertEquals(listOf("கில்"), search.find("கி"))
        assertEquals(listOf("गीत"), search.find("गी"))
        assertEquals(listOf("गत"), search.find("गत"))
        assertEquals(listOf("Beyoncé"), search.find("beyonce"))
    }
}
