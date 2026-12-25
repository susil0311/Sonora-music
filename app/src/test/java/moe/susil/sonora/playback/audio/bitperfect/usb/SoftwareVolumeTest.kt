package moe.susil.sonora.playback.audio.bitperfect.usb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SoftwareVolumeTest {

    @Test
    fun unityGainPassesOriginalBufferUntouched() {
        val soft = SoftwareVolume(containerBytes = 2, validBits = 16, channels = 2, startDb = 0.0)
        val input = ByteBuffer.allocateDirect(16).order(ByteOrder.LITTLE_ENDIAN)
        input.putShort(1000).putShort(-1000).putShort(2000).putShort(-2000).flip()
        val output = soft.process(input, input.remaining())
        assertSame(input, output)
    }

    @Test
    fun gainOfBoundsMinAndMaxCorrectly() {
        assertEquals(0.0, SoftwareVolume.gainOf(SoftwareVolume.MIN_DB), 0.0)
        assertEquals(1.0, SoftwareVolume.gainOf(SoftwareVolume.MAX_DB), 0.0)
        assertEquals(0.501187, SoftwareVolume.gainOf(-6.0), 0.001)
    }
}
