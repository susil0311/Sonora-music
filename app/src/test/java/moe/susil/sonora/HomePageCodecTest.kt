package moe.susil.sonora.ui

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.ShelfItem
import org.junit.Assert.*
import org.junit.Test

class HomePageCodecTest {
    @Test fun roundTripAndRejectOtherProfilesExpiredOrPartialData() {
        val card = ShelfItem("தமிழ்", "Artist", null, "id", null, true)
        val page = listOf(HomeShelf("Home", listOf(card)))
        val out = ByteArrayOutputStream()
        HomePageCodec.write(DataOutputStream(out), "a", page, 100L)
        val bytes = out.toByteArray()
        fun read(owner: String, now: Long, data: ByteArray = bytes) =
            HomePageCodec.read(DataInputStream(data.inputStream()), owner, now)
        assertEquals(page, read("a", 101L))
        assertTrue(runCatching { read("b", 101L) }.isFailure)
        assertTrue(runCatching { read("a", 604800101L) }.isFailure)
        assertTrue(runCatching { read("a", 101L, bytes.copyOf(bytes.size - 1)) }.isFailure)
    }
}
