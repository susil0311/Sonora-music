package moe.susil.sonora.data.jiosaavn

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import moe.susil.sonora.data.sources.StreamLengthProbe
import moe.susil.sonora.data.sources.StreamRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaavnUpgradeTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `lossless still requests the best allowed Saavn AAC fallback`() {
        assertEquals(320, saavnRequestedTier(StreamRequest.Lossless, 320))
        assertEquals(160, saavnRequestedTier(StreamRequest.Lossless, 160))
        assertEquals(320, saavnRequestedTier(StreamRequest.Best, 320))
        assertEquals(96, saavnRequestedTier(StreamRequest.Capped(128), 320))
    }

    @Test
    fun `arbitrary ceilings use only a known bitrate tier`() {
        val url = "https://example.com/track_96.mp4?token=example"
        val standard = selectBestSaavnStream(url, supports320 = true, maxKbps = 128)!!
        assertEquals(url, standard.url)
        assertEquals(96, standard.kbps)
        val low = selectBestSaavnStream(url, supports320 = true, maxKbps = 64)!!
        assertEquals("https://example.com/track_48.mp4?token=example", low.url)
        assertEquals(48, low.kbps)
        assertNull(selectBestSaavnStream(url, supports320 = true, maxKbps = 32))
    }

    @Test
    fun `unknown quality flags do not downgrade a supplied 320 rendition`() {
        val url = "https://example.com/track_320.mp4"
        assertEquals(320, selectBestSaavnStream(url, supports320 = false)?.kbps)
        assertEquals(96, selectBestSaavnStream("https://example.com/track_96.mp4", supports320 = false)?.kbps)
        assertTrue(RawMoreInfo(has320 = "1").supports320)
    }

    @Test
    fun `only the media pathname can identify its bitrate`() {
        assertEquals(160, saavnBitrateFromUrl("https://example.com/track_160.mp4?quality=320"))
        assertNull(saavnBitrateFromUrl("https://example.com/track.mp4?other=track_320.mp4"))
    }

    @Test
    fun `details choose the exact requested song rather than the first map object`() {
        val root = json.parseToJsonElement("""{"other":{"id":"other","title":"Wrong"},"wanted":{"id":"wanted","title":"Right"}}""") as JsonObject
        assertEquals("Right", decodeSaavnSongDetails(root, "wanted", json)?.title)
        assertNull(decodeSaavnSongDetails(root, "missing", json))
        val array = json.parseToJsonElement("""{"songs":[{"id":"other"},{"id":"wanted","title":"Right"}]}""") as JsonObject
        assertEquals("Right", decodeSaavnSongDetails(array, "wanted", json)?.title)
        val inconsistent = json.parseToJsonElement("""{"wanted":{"id":"different"}}""") as JsonObject
        assertNull(decodeSaavnSongDetails(inconsistent, "wanted", json))
    }

    @Test
    fun `a size inconsistent with a claimed 320 stream cannot win an upgrade`() {
        val duration = 180
        assertFalse(StreamLengthProbe.plausibleSaavnSize(3_600_000, 320, duration)) // 160 kbps
        assertFalse(StreamLengthProbe.plausibleSaavnSize(2_160_000, 320, duration)) // 96 kbps
        assertTrue(StreamLengthProbe.plausibleSaavnSize(7_200_000, 320, duration))
        assertTrue(StreamLengthProbe.plausibleSaavnSize(6_000_000, 320, duration)) // allowance for VBR
    }
}
