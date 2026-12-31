package com.mochyy.mochymusic.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class LastWaveFormatTest {
    @Test fun preservesMillisAndVoice() {
        val payload = """{"durationMs":90000,"lines":[{"start":61007,"vocalist":"v2","isBg":true,"text":"சோதனை"}]}"""
        assertEquals("[01:01.007]{agent:v2}{bg}சோதனை", LastWaveFormat.decode(payload, 90))
        assertEquals("", LastWaveFormat.decode(payload, 100))
    }

    @Test fun usesNextStartAndLineEndWhenWordEndsAreMissing() {
        val payload = """{"lines":[{"start":500,"end":2250,"text":"A B","words":[
            {"text":"A","start":500},{"text":"B","start":1250}]}]}"""
        assertEquals("[00:00.500]A B\n<A:0.5:1.25|B:1.25:2.25>", LastWaveFormat.decode(payload, 0))
    }

    @Test fun brokenWordsKeepTheSyncedLine() {
        val payload = """{"lines":[{"start":10,"text":"X","words":[{"text":"X","start":10,"end":9}]}]}"""
        assertEquals("[00:00.010]X", LastWaveFormat.decode(payload, 1))
    }

    @Test fun ignoresEmptyOrUntimedRows() {
        assertEquals("", LastWaveFormat.decode("""{"lines":[{},{"start":0,"text":" "},null]}""", 0))
    }

    @Test fun keepsSourceOrderAndDropsOnlyTheInvalidWordLayer() {
        val payload = """{"lines":[
            {"start":200,"text":"A:B","words":[{"text":"A:B","start":200,"end":350}]},
            {"start":200,"text":"B","isBg":true},
            {"start":99999999,"text":"X"}]}"""
        assertEquals("[00:00.200]A:B\n[00:00.200]{bg}B", LastWaveFormat.decode(payload, 1))
    }
}
