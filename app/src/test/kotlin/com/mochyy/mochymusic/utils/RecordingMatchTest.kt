package com.mochyy.mochymusic.utils

import org.junit.Assert.*
import org.junit.Test

class RecordingMatchTest {
    @Test fun alternateVersionsMustAgreeInBothDirections() {
        for (kind in listOf("Karaoke", "Instrumental", "Live", "Acoustic", "Remix", "Slowed", "Remastered", "Clean")) {
            assertFalse(SongVersions.sameRecording("Signal", "Signal ($kind)", null))
            assertFalse(SongVersions.sameRecording("Signal ($kind)", "Signal", null))
            assertFalse(SongVersions.sameRecording("Signal", "Signal", "$kind Edition"))
            assertTrue(SongVersions.sameRecording("Signal ($kind)", "Signal ($kind)", null))
        }
    }
}
