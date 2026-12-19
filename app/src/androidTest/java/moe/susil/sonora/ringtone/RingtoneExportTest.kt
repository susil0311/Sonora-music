package moe.susil.sonora.ringtone

import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin

/** No network, system ringtone changes, permissions or copyrighted audio in this regression test. */
@RunWith(AndroidJUnit4::class)
class RingtoneExportTest {
    @Test fun exportsOnlySelectedSectionAsAac() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "ringtone-test-${System.nanoTime()}").apply { mkdirs() }
        try {
            val input = File(directory, "tone.wav")
            val output = File(directory, "clip.m4a")
            writeTone(input)
            withTimeout(30_000) {
                RingtoneAudio.export(
                    context,
                    PreparedRingtone(Uri.fromFile(input), 5_000, null),
                    RingtoneSelection(1_000, 3_000),
                    RingtoneQuality.STANDARD,
                    output,
                ) {}
            }
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(output.absolutePath)
                assertEquals(1, extractor.trackCount)
                val format = extractor.getTrackFormat(0)
                assertEquals("audio/mp4a-latm", format.getString(MediaFormat.KEY_MIME))
                // Allow AAC encoder padding; the original five-second input
                // must never accidentally be copied under the ringtone filename.
                assertTrue(format.getLong(MediaFormat.KEY_DURATION) in 1_800_000L..2_300_000L)
            } finally {
                extractor.release()
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun writeTone(file: File) {
        val sampleRate = 44_100
        val frames = sampleRate * 5
        val bytes = frames * 2
        val pcm = ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN)
        pcm.put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVE".toByteArray())
        pcm.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        pcm.putInt(sampleRate).putInt(sampleRate * 2).putShort(2).putShort(16)
        pcm.put("data".toByteArray()).putInt(bytes)
        repeat(frames) { frame ->
            pcm.putShort((sin(frame * 2.0 * Math.PI * 440.0 / sampleRate) * 8000).toInt().toShort())
        }
        file.writeBytes(pcm.array())
    }
}
