package moe.susil.sonora.playback

import androidx.media3.common.util.UnstableApi
import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketException
import java.net.SocketTimeoutException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@UnstableApi
class RangeReadRecoveryTest {
    @Test
    fun `wrapped socket timeouts and resets are resumable`() {
        assertTrue(isRetryableRangeReadFailure(IOException(SocketTimeoutException())))
        assertTrue(isRetryableRangeReadFailure(SocketException()))
        assertTrue(isRetryableRangeReadFailure(EOFException()))
    }

    @Test
    fun `interruption and unrelated errors are left to the player`() {
        assertFalse(isRetryableRangeReadFailure(InterruptedIOException()))
        assertFalse(isRetryableRangeReadFailure(IOException("unrelated error")))
    }
}
