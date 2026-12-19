package moe.susil.sonora

import moe.susil.sonora.data.sources.ModuleSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModuleCodecResolutionTest {
    @Test fun recognizesFlacMimeAliases() {
        assertEquals("flac", ModuleSource.codecOf("audio/x-flac", null, "https://cdn.example/opaque"))
    }

    @Test fun genericMimeDoesNotHideSignedFlacUrl() {
        assertEquals("flac", ModuleSource.codecOf("application/octet-stream", null, "https://cdn.example/song.FLAC?token=1"))
    }

    @Test fun lossyFallbackUrlOverridesLosslessTier() {
        assertEquals("mp3", ModuleSource.codecOf(null, "LOSSLESS", "https://cdn.example/song.mp3?token=1"))
    }

    @Test fun opaqueUrlAndTierDoNotProveCodec() {
        assertNull(ModuleSource.codecOf("application/octet-stream", "LOSSLESS", "https://cdn.example/opaque"))
    }

    @Test fun explicitCodecAndDolbyAreRecognized() {
        assertEquals("alac", ModuleSource.codecOf(null, "ALAC 24-bit", "https://cdn.example/opaque"))
        assertEquals("eac3-joc", ModuleSource.codecOf(null, "Dolby Atmos", "https://cdn.example/master.m3u8"))
    }
}
