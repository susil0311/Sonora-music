package moe.susil.sonora

import moe.susil.sonora.data.model.ShelfItem
import moe.susil.sonora.ui.screens.shelfCardKeys
import org.junit.Assert.assertEquals
import org.junit.Test

/** A lazy row throws on a repeated key, so a shelf's cards each get one of their own. */
class ShelfCardKeysTest {

    private fun item(title: String, browseId: String? = null, videoId: String? = null) =
        ShelfItem(title = title, subtitle = "", thumbnailUrl = null, videoId = videoId, browseId = browseId)

    @Test
    fun `cards are keyed by browse id, then video id, then title`() {
        assertEquals(
            listOf("card:3:VL1:1", "card:3:abc:1", "card:6:Folder:1"),
            shelfCardKeys(listOf(item("Mix", browseId = "VL1"), item("Song", videoId = "abc"), item("Folder"))),
        )
    }

    @Test
    fun `a repeated card still gets a key of its own`() {
        val keys = shelfCardKeys(
            listOf(item("Mix", browseId = "VL1"), item("Mix", browseId = "VL1"), item("Hits"), item("Hits")),
        )
        assertEquals(listOf("card:3:VL1:1", "card:3:VL1:2", "card:4:Hits:1", "card:4:Hits:2"), keys)
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun `no card can take the leading or trailing card's key`() {
        assertEquals(
            listOf("card:7:leading:1", "card:8:trailing:1"),
            shelfCardKeys(listOf(item("leading"), item("trailing"))),
        )
    }
}
