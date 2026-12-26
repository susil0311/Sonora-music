package moe.susil.sonora.data.preview

import moe.susil.sonora.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LicensedPreviewVideoCatalogTest {
    @Test fun distinguishEmptyFromMalformedAndIneligible() {
        assertEquals(CatalogStatus.EMPTY, parseCatalogResponse("""{"videos":[]}""").status)
        assertEquals(CatalogStatus.INVALID, parseCatalogResponse("""{"videos":[{}]}""").status)
        assertEquals(CatalogStatus.INVALID, parseCatalogResponse("broken").status)
        assertEquals(CatalogStatus.TOO_LARGE, parseCatalogResponse("x".repeat(524289)).status)
    }

    @Test fun acceptsOnlyHttpsCatalogUrlsWithoutUserInfo() {
        assertTrue(isLicensedPreviewCatalogUrl("https://catalog.example.invalid/videos.json"))
        assertFalse(isLicensedPreviewCatalogUrl("http://catalog.example.invalid/videos.json"))
        assertFalse(isLicensedPreviewCatalogUrl("https://user:password@catalog.example.invalid/videos.json"))
        assertFalse(isLicensedPreviewCatalogUrl("file:///catalog.json"))
    }

    @Test fun providerMustSupplyDirectEligibleHls() {
        val entries = parseLicensedPreviewCatalog("""
            {"videos":[
              {"title":"Track","artist":"Artist","hlsUrl":"https://media.example.invalid/clip.m3u8?token=demo","ageRestricted":false,"startMs":12000},
              {"title":"Track","artist":"Artist","hlsUrl":"https://media.example.invalid/clip2.m3u8","ageRestricted":true},
              {"title":"Track","artist":"Artist","hlsUrl":"https://media.example.invalid/watch","ageRestricted":false},
              {"title":"Track","artist":"Artist","hlsUrl":"http://media.example.invalid/clip.m3u8","ageRestricted":false},
              {"title":"Track","artist":"Artist","hlsUrl":"https://media.example.invalid/unknown.m3u8"}
            ]}
        """.trimIndent())
        assertEquals(1, entries.size)
        assertEquals(12_000L, entries.single().startMs)
    }

    @Test fun usesExactMetadataAndNeverGuessesOnAmbiguity() {
        val song = Song("audio", "Track", "Artist", null)
        val video = LicensedPreviewVideo("Track", "Artist", "https://media.example.invalid/clip.m3u8")
        assertEquals(video, matchLicensedPreviewVideo(listOf(video), song))
        assertNull(matchLicensedPreviewVideo(listOf(video.copy(title = "Track (Instrumental)")), song))
        assertNull(matchLicensedPreviewVideo(listOf(video.copy(artist = "Another Artist")), song))
        assertNull(matchLicensedPreviewVideo(listOf(video, video.copy(hlsUrl = "https://media.example.invalid/other.m3u8")), song))
        val exactId = video.copy(videoId = "video")
        assertEquals(exactId, matchLicensedPreviewVideo(listOf(video, exactId), song.copy(videoId = "video", isVideo = true)))
        assertEquals(exactId, matchLicensedPreviewVideo(listOf(video, exactId), song, verifiedVideoId = "video"))
        assertNull(matchLicensedPreviewVideo(listOf(exactId), song, verifiedVideoId = "other"))
    }
}
