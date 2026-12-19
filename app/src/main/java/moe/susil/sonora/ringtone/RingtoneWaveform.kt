package moe.susil.sonora.ringtone

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import moe.susil.sonora.R
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

internal sealed interface RingtoneWaveform {
    data object Loading : RingtoneWaveform
    data object Unavailable : RingtoneWaveform
    data class Ready(val peaks: FloatArray) : RingtoneWaveform
}

@Composable
internal fun rememberRingtoneWaveform(input: PreparedRingtone): RingtoneWaveform {
    val context = LocalContext.current.applicationContext
    val waveform by produceState<RingtoneWaveform>(RingtoneWaveform.Loading, input.uri) {
        value = RingtoneWaveform.Loading
        val peaks = withTimeoutOrNull(20_000L) {
            withContext(Dispatchers.IO) {
                try {
                    decodePeaks(context, input)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
        }
        value = if (peaks != null) RingtoneWaveform.Ready(peaks) else RingtoneWaveform.Unavailable
    }
    return waveform
}

/** Decode actual PCM from the prepared source. Never draw fabricated peaks. */
private suspend fun decodePeaks(context: Context, input: PreparedRingtone): FloatArray? {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context, input.uri, null)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: return null
        val format = extractor.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
        extractor.selectTrack(track)
        val decoder = MediaCodec.createDecoderByType(mime)
        var started = false
        try {
            decoder.configure(format, null, null, 0)
            decoder.start()
            started = true
            val peaks = FloatArray(1200)
            val durationUs = input.durationMs.toDouble() * 1000.0
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            val info = MediaCodec.BufferInfo()
            var inputEnded = false
            var outputEnded = false
            var decodedSamples = false
            while (!outputEnded) {
                coroutineContext.ensureActive()
                if (!inputEnded) {
                    val index = decoder.dequeueInputBuffer(5_000)
                    if (index >= 0) {
                        val buffer = checkNotNull(decoder.getInputBuffer(index))
                        buffer.clear()
                        val count = extractor.readSampleData(buffer, 0)
                        if (count < 0) {
                            decoder.queueInputBuffer(index, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            decoder.queueInputBuffer(index, 0, count, extractor.sampleTime.coerceAtLeast(0L), 0)
                            extractor.advance()
                        }
                    }
                }
                when (val index = decoder.dequeueOutputBuffer(info, 5_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val output = decoder.outputFormat
                        sampleRate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        encoding = if (output.containsKey(MediaFormat.KEY_PCM_ENCODING))
                            output.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                    }
                    else -> if (index >= 0) {
                        try {
                            val bytesPerSample = when (encoding) {
                                AudioFormat.ENCODING_PCM_16BIT -> 2
                                AudioFormat.ENCODING_PCM_FLOAT -> 4
                                AudioFormat.ENCODING_PCM_8BIT -> 1
                                else -> return null
                            }
                            val frameSize = channels * bytesPerSample
                            val buffer = decoder.getOutputBuffer(index)
                            if (buffer != null && info.size > 0 && frameSize > 0 && sampleRate > 0 &&
                                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                            ) {
                                buffer.order(ByteOrder.nativeOrder())
                                val frames = info.size / frameSize
                                // Sample every fourth PCM frame to keep long recordings cheap.
                                for (frame in 0 until frames step 4) {
                                    val timestamp = info.presentationTimeUs + frame * 1_000_000.0 / sampleRate
                                    val bin = (timestamp / durationUs * peaks.size).toInt().coerceIn(0, peaks.lastIndex)
                                    for (channel in 0 until channels) {
                                        val offset = info.offset + frame * frameSize + channel * bytesPerSample
                                        val magnitude = when (encoding) {
                                            AudioFormat.ENCODING_PCM_16BIT -> abs(buffer.getShort(offset).toInt()) / 32768f
                                            AudioFormat.ENCODING_PCM_FLOAT -> abs(buffer.getFloat(offset))
                                            else -> abs((buffer.get(offset).toInt() and 255) - 128) / 128f
                                        }
                                        if (magnitude.isFinite()) {
                                            peaks[bin] = maxOf(peaks[bin], magnitude.coerceIn(0f, 1f))
                                            decodedSamples = true
                                        }
                                    }
                                }
                            }
                            outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        } finally {
                            decoder.releaseOutputBuffer(index, false)
                        }
                    }
                }
            }
            if (!decodedSamples) return null
            val max = peaks.maxOrNull() ?: 0f
            if (max > 0f) for (i in peaks.indices) peaks[i] /= max
            return peaks
        } finally {
            if (started) runCatching { decoder.stop() }
            decoder.release()
        }
    } finally {
        extractor.release()
    }
}

@Composable
internal fun RingtoneWaveformView(
    waveform: RingtoneWaveform,
    durationMs: Long,
    window: RingtoneSelection,
    selection: RingtoneSelection,
    playheadMs: Long?,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column {
        Canvas(Modifier.fillMaxWidth().height(72.dp).clip(shape)
            .background(colors.surfaceVariant.copy(alpha = 0.55f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
            val visibleDuration = window.durationMs.coerceAtLeast(1L)
            fun x(ms: Long) = ((ms - window.startMs).toDouble() / visibleDuration).toFloat()
                .coerceIn(0f, 1f) * size.width
            val start = x(selection.startMs)
            val end = x(selection.endMs)
            drawRoundRect(colors.primary.copy(alpha = 0.12f), Offset(start, 0f),
                Size((end - start).coerceAtLeast(0f), size.height), CornerRadius(6.dp.toPx()))
            val peaks = (waveform as? RingtoneWaveform.Ready)?.peaks
            if (peaks != null) {
                val bars = (size.width / 4.dp.toPx()).toInt().coerceIn(1, 180)
                val step = size.width / bars
                for (i in 0 until bars) {
                    val timeStart = window.startMs + visibleDuration.toDouble() * i / bars
                    val timeEnd = window.startMs + visibleDuration.toDouble() * (i + 1) / bars
                    val first = floor(timeStart / durationMs * peaks.size).toInt().coerceIn(0, peaks.lastIndex)
                    val last = ceil(timeEnd / durationMs * peaks.size).toInt().coerceIn(first, peaks.lastIndex)
                    var peak = 0f
                    for (j in first..last) peak = maxOf(peak, peaks[j])
                    val center = step * (i + 0.5f)
                    val half = maxOf(1.dp.toPx(), size.height * 0.48f * peak)
                    drawLine(if (center in start..end) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.42f),
                        Offset(center, size.height / 2 - half), Offset(center, size.height / 2 + half),
                        strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                }
            } else {
                // A neutral track when no waveform is available.
                drawLine(colors.outline, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx())
                drawLine(colors.primary, Offset(start, size.height / 2), Offset(end, size.height / 2), 3.dp.toPx(), StrokeCap.Round)
            }
            if (playheadMs != null) {
                val position = x(playheadMs)
                drawLine(colors.onSurface, Offset(position, 0f), Offset(position, size.height), 2.dp.toPx())
            }
        }
        if (waveform !is RingtoneWaveform.Ready) {
            Text(
                stringResource(if (waveform == RingtoneWaveform.Loading) R.string.ringtone_waveform_loading
                    else R.string.ringtone_waveform_unavailable),
                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
