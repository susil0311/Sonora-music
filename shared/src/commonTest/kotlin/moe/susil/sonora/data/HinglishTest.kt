package moe.susil.sonora.data

import kotlin.test.Test
import kotlin.test.assertEquals

class HinglishTest {

    @Test
    fun leavesNonDevanagariTextUntouched() {
        assertEquals("Blinding Lights", Hinglish.of("Blinding Lights"))
        assertEquals("Daft Punk 2013", Hinglish.of("Daft Punk 2013"))
    }

    @Test
    fun transliteratesCommonHindiWords() {
        assertEquals("tu mil jaye", Hinglish.of("तू मिल जाए"))
        assertEquals("dhadkan", Hinglish.of("धड़कन"))
        assertEquals("zindagi", Hinglish.of("ज़िंदगी"))
    }

    @Test
    fun handlesMixedScriptStrings() {
        assertEquals("tum hi ho remix", Hinglish.of("तुम ही हो remix"))
    }
}
