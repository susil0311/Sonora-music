package moe.susil.sonora.data.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.concurrent.CancellationException
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.sin

class RecognitionTest {
    @Test
    fun parsesTrackAndBuildsSongQuery() {
        val match = parseRecognitionMatch(
            """{"track":{"key":"42","title":"A Song","subtitle":"An Artist","images":{"coverart":"https://example.com/cover.jpg"}}}""",
        )
        assertNotNull(match)
        assertEquals("42", match?.id)
        assertEquals("A Song An Artist", match?.searchQuery)
        assertEquals("https://example.com/cover.jpg", match?.artworkUrl)
    }

    @Test
    fun handlesNoMatchAndRejectsInsecureArtwork() {
        assertNull(parseRecognitionMatch("""{"matches":[]}"""))
        assertNull(parseRecognitionMatch("""{"track":{"subtitle":"Artist"}}"""))
        val match = parseRecognitionMatch(
            """{"track":{"title":"Song","images":{"coverart":"http://example.com/cover.jpg"}}}""",
        )
        assertEquals("Song", match?.searchQuery)
        assertNull(match?.artworkUrl)
    }

    @Test
    fun historyIsBoundedAndMovesAnExistingTrackToFront() {
        var history = emptyList<RecognitionMatch>()
        repeat(40) { i ->
            history = recordRecognition(history, RecognitionMatch(id = i.toString(), title = "Song $i"))
        }
        assertEquals(RECOGNITION_HISTORY_LIMIT, history.size)
        assertEquals("39", history.first().id)
        history = recordRecognition(history, RecognitionMatch(id = "20", title = "Updated"))
        assertEquals("20", history.first().id)
        assertEquals("Updated", history.first().title)
        assertEquals(1, history.count { it.id == "20" })
    }

    @Test
    fun signatureHasValidHeaderAndChecksum() {
        val rate = 44_100
        // Artificial multi-tone audio, not a real song or an external network request.
        val pcm = ShortArray(rate * 2) { n ->
            (5000 * sin(2 * PI * 450 * n / rate) + 5500 * sin(2 * PI * 1200 * n / rate)).toInt().toShort()
        }
        val signature = ShazamSignature.fromPcm(pcm, rate)
        assertTrue(signature.startsWith("data:audio/vnd.shazam.sig;base64,"))
        val bytes = Base64.getDecoder().decode(signature.substringAfter(','))
        assertTrue(bytes.size >= 56)
        val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0xcafe2580.toInt(), header.getInt(0))
        assertEquals(0x94119c00.toInt(), header.getInt(12))
        assertEquals(bytes.size - 48, header.getInt(8))
        val crc = CRC32().apply { update(bytes, 8, bytes.size - 8) }
        assertEquals(crc.value.toInt(), header.getInt(4))
    }

    @Test
    fun fingerprintCanBeCancelled() {
        try {
            ShazamSignature.fromPcm(ShortArray(16_000), 16_000) { throw CancellationException("cancel") }
            fail("Expected cancellation")
        } catch (_: CancellationException) {
            // A closed dialog stops processing rather than continuing the network lookup.
        }
    }
}
