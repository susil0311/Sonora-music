package moe.susil.sonora.data.sources

import moe.susil.sonora.data.model.Song
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrackMatcherAccentsTest {
    private fun song(title: String, artist: String) =
        Song(videoId = "x", title = title, artist = artist, thumbnailUrl = null)

    @Test
    fun aTurkishTitleMatchesItsUnaccentedUpload() {
        assertTrue(TrackMatcher.matches(song("Simarik", "Tarkan"), "Şımarık", "Tarkan"))
        assertTrue(TrackMatcher.matches(song("Şımarık", "Tarkan"), "Simarik", "Tarkan"))
    }

    @Test
    fun anAccentedArtistMatchesItsUnaccentedSpelling() {
        assertTrue(TrackMatcher.matches(song("Nilüfer", "Muslum Gurses"), "Nilüfer", "Müslüm Gürses"))
    }

    @Test
    fun aDifferentTitleStillDoesNotMatch() {
        assertFalse(TrackMatcher.matches(song("Kuzu Kuzu", "Tarkan"), "Şımarık", "Tarkan"))
    }

    @Test
    fun otherScriptsKeepTheirMarks() {
        // Hindi vowel signs are combining marks; they tell these two words apart.
        assertTrue(TrackMatcher.foldLatin("दिल") != TrackMatcher.foldLatin("दल"))
    }

    @Test
    fun aCjkTitlesAccentedRomanizationStillFilesTheUpload() {
        // The bracketed romaji is compared with the other title's (folded) core.
        val cjk = TrackMatcher.parseTitle("東京 (Tōkyō)")
        val latin = TrackMatcher.parseTitle("Tōkyō")
        assertTrue(TrackMatcher.isTranslationMatch(cjk, latin))
        assertTrue(TrackMatcher.isTranslationMatch(latin, cjk))
    }

    @Test
    fun indicCombiningMarksSurviveQueriesAndMatching() {
        assertTrue(TrackMatcher.queries(TrackMatcher.Target("दिल", "अरिजीत")).contains("दिल"))
        assertTrue(TrackMatcher.queries(TrackMatcher.Target("காதல்", "அனிருத்")).contains("காதல்"))
        assertTrue(TrackMatcher.matches(song("दिल", "अरिजीत"), "दिल", "अरिजीत"))
        assertFalse(TrackMatcher.matches(song("दल", "अरिजीत"), "दिल", "अरिजीत"))
        assertTrue(TrackMatcher.matches(song("மின்னல்", "அனிருத்"), "மின்னல்", "அனிருத்"))
    }

    @Test
    fun singleCharacterAndInitialedArtistsShareArtistIdentity() {
        assertTrue(TrackMatcher.sharesArtist("V", "V"))
        assertTrue(TrackMatcher.sharesArtist("V", "V, Jungkook"))
        assertTrue(TrackMatcher.sharesArtist("嵐", "嵐"))
        assertTrue(TrackMatcher.sharesArtist("M.I.A.", "M.I.A."))
        assertTrue(TrackMatcher.sharesArtist("A. R. Rahman", "AR Rahman"))
        assertFalse(TrackMatcher.sharesArtist("V", "Jungkook"))
    }
}
