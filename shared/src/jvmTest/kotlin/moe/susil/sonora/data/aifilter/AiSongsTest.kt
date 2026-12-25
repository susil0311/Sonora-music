package moe.susil.sonora.data.aifilter

import org.junit.Assert.assertEquals
import org.junit.Test

class AiSongsTest {

    @Test
    fun parsesHandlesAndIgnoresComments() {
        val raw = """
            ! AiSList sample
            @FakeArtistOne
              @another_ai_channel
            UC1234567890
            not-a-handle
        """.trimIndent()
        assertEquals(setOf("fakeartistone", "another_ai_channel"), AiSongs.parseBlocklist(raw))
    }

    @Test
    fun extractsLowercasedDecodedHandleFromAuthorUrl() {
        assertEquals("mychannel", AiSongs.handleOf("https://www.youtube.com/@MyChannel"))
        assertEquals("café", AiSongs.handleOf("https://www.youtube.com/@Caf%C3%A9/videos"))
        assertEquals("", AiSongs.handleOf("https://www.youtube.com/channel/UC1234567890"))
        assertEquals("", AiSongs.handleOf(null))
    }
}
