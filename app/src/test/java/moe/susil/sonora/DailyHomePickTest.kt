package moe.susil.sonora

import moe.susil.sonora.data.model.Song
import moe.susil.sonora.ui.screens.chooseDailySong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyHomePickTest {
    private fun song(id: String) = Song(id, "Song $id", "Artist", null)
    private val songs = listOf(song("a"), song("b"), song("c"))

    @Test fun picksRotateByDateWithoutRandomizingOnEveryOpen() {
        assertEquals(chooseDailySong(songs, 100L, null), chooseDailySong(songs, 100L, null))
        assertNotEquals(chooseDailySong(songs, 100L, null), chooseDailySong(songs, 101L, null))
    }

    @Test fun aSavedEligiblePickSurvivesRankingChanges() {
        assertEquals(song("b"), chooseDailySong(songs.reversed(), 100L, "b"))
        assertNotEquals(song("b"), chooseDailySong(songs.filterNot { it.videoId == "b" }, 100L, "b"))
    }

    @Test fun emptyAndDuplicateHistoryAreHandled() {
        assertNull(chooseDailySong(emptyList(), 100L, "a"))
        assertEquals(song("a"), chooseDailySong(listOf(song("a"), song("a")), -1L, null))
    }
}
