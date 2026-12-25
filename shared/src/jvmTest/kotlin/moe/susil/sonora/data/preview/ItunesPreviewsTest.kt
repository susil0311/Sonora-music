package moe.susil.sonora.data.preview

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItunesPreviewsTest {

    @Test
    fun matchesExactAndDecoratedTitlesWithCreditedArtist() {
        assertTrue(ItunesPreviews.matches("Tum Hi Ho (From \"Aashiqui 2\")", "Arijit Singh", "Tum Hi Ho", "Arijit Singh"))
        assertTrue(ItunesPreviews.matches("Starboy - Remix", "The Weeknd, Daft Punk", "Starboy", "The Weeknd"))
    }

    @Test
    fun rejectsWrongSongOrUnrelatedArtist() {
        assertFalse(ItunesPreviews.matches("Starboy", "The Weeknd", "Blinding Lights", "The Weeknd"))
        assertFalse(ItunesPreviews.matches("Hello", "Adele", "Hello", "Lionel Richie"))
    }
}
