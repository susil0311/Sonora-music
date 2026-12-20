package moe.susil.sonora.ringtone

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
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
import moe.susil.sonora.R
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

internal sealed interface RingtoneWaveform {
    data object Loading : RingtoneWaveform
    data object Unavailable : RingtoneWaveform
    /** Negative bins have not been analyzed; zero means measured silence. */
    data class Ready(val peaks: FloatArray, val fraction: Float, val analyzing: Boolean) : RingtoneWaveform
}

private const val BIN_COUNT = 1200
private const val ANALYSIS_BUDGET_MS = 12_000L
private const val UPDATE_INTERVAL_MS = 180L

@Composable
internal fun rememberRingtoneWaveform(input: PreparedRingtone): RingtoneWaveform {
    val context = LocalContext.current.applicationContext
    val waveform by produceState<RingtoneWaveform>(RingtoneWaveform.Loading, input.uri, input.durationMs) {
        value = RingtoneWaveform.Loading
        val result = withContext(Dispatchers.IO) {
            try {
                decodePeaks(context, input) { snapshot ->
                    withContext(Dispatchers.Main.immediate) { value = snapshot }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
        // Keep the real peaks already delivered if a codec fails or the budget expires.
        value = result ?: (value as? RingtoneWaveform.Ready)?.copy(analyzing = false)
            ?: RingtoneWaveform.Unavailable
    }
    return waveform
}

/** Keep the analysis local, progressive and bounded. Preview/export use the original file. */
private suspend fun decodePeaks(
    context: Context,
    input: PreparedRingtone,
    publish: suspend (RingtoneWaveform.Ready) -> Unit,
): RingtoneWaveform.Ready? {
    val deadline = SystemClock.elapsedRealtime() + ANALYSIS_BUDGET_MS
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
            val peaks = FloatArray(BIN_COUNT) { -1f }
            val durationUs = input.durationMs.toDouble() * 1000.0
            val binsPerUs = peaks.size / durationUs
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            val info = MediaCodec.BufferInfo()
            var inputEnded = false
            var outputEnded = false
            var measured = false
            var lastAnalyzedUs = 0.0
            var lastPublish = 0L

            fun snapshot(analyzing: Boolean): RingtoneWaveform.Ready? {
                if (!measured) return null
                val normalized = RingtoneWaveformMath.normalize(peaks)
                val fraction = if (outputEnded) 1f else (lastAnalyzedUs / durationUs).toFloat().coerceIn(0f, 1f)
                return RingtoneWaveform.Ready(normalized, fraction, analyzing)
            }

            while (!outputEnded && SystemClock.elapsedRealtime() < deadline) {
                coroutineContext.ensureActive()
                // Feed available input in batches. Do not wait on a full input queue
                // before draining output (the old loop could wait twice per packet).
                var fed = false
                for (attempt in 0 until 8) {
                    if (inputEnded) break
                    val index = decoder.dequeueInputBuffer(0L)
                    if (index < 0) break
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
                    fed = true
                }
                // Drain queued PCM without a blocking round trip for each frame.
                // A short wait only when idle avoids spinning while the codec works.
                for (attempt in 0 until 8) {
                    if (outputEnded) break
                    when (val index = decoder.dequeueOutputBuffer(info, if (fed || attempt > 0) 0L else 2_000L)) {
                        MediaCodec.INFO_TRY_AGAIN_LATER -> break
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
                                    else -> return snapshot(analyzing = false)
                                }
                                val frameSize = channels * bytesPerSample
                                val buffer = decoder.getOutputBuffer(index)
                                if (buffer != null && info.size > 0 && frameSize > 0 && sampleRate > 0 &&
                                    info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                                ) {
                                    buffer.order(ByteOrder.nativeOrder())
                                    val frames = info.size / frameSize
                                    val binsPerFrame = binsPerUs * 1_000_000.0 / sampleRate
                                    val firstBin = info.presentationTimeUs * binsPerUs
                                    // Approximately 2,000 frames/sec instead of reading
                                    // every fourth frame; keep denser sampling for short clips.
                                    val stride = RingtoneWaveformMath.samplingStride(sampleRate, binsPerFrame)
                                    for (frame in 0 until frames step stride) {
                                        val bin = (firstBin + frame * binsPerFrame).toInt().coerceIn(0, peaks.lastIndex)
                                        var peak = peaks[bin]
                                        var offset = info.offset + frame * frameSize
                                        repeat(channels) {
                                            val magnitude = when (encoding) {
                                                AudioFormat.ENCODING_PCM_16BIT -> abs(buffer.getShort(offset).toInt()) / 32768f
                                                AudioFormat.ENCODING_PCM_FLOAT -> abs(buffer.getFloat(offset))
                                                else -> abs((buffer.get(offset).toInt() and 255) - 128) / 128f
                                            }
                                            if (magnitude.isFinite()) peak = maxOf(peak, magnitude)
                                            offset += bytesPerSample
                                        }
                                        if (peak >= 0f) {
                                            peaks[bin] = peak.coerceAtMost(1f)
                                            measured = true
                                        }
                                    }
                                    lastAnalyzedUs = maxOf(lastAnalyzedUs,
                                        info.presentationTimeUs + frames * 1_000_000.0 / sampleRate)
                                }
                                outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            } finally {
                                decoder.releaseOutputBuffer(index, false)
                            }
                        }
                    }
                }
                val now = SystemClock.elapsedRealtime()
                if (measured && !outputEnded && now - lastPublish >= UPDATE_INTERVAL_MS) {
                    snapshot(analyzing = true)?.let { publish(it) }
                    lastPublish = now
                }
            }
            return snapshot(analyzing = false)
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
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Canvas(modifier.fillMaxWidth().clip(shape)
        .background(colors.surfaceVariant.copy(alpha = 0.55f)).padding(horizontal = 4.dp, vertical = 8.dp)) {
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
                val last = (ceil(timeEnd / durationMs * peaks.size).toInt() - 1).coerceIn(first, peaks.lastIndex)
                var peak = -1f
                for (j in first..last) peak = maxOf(peak, peaks[j])
                val center = step * (i + 0.5f)
                if (peak < 0f) {
                    // Unmeasured audio is a faint guide, not fabricated silence/peaks.
                    drawCircle(colors.outline.copy(alpha = 0.35f), 0.9.dp.toPx(), Offset(center, size.height / 2))
                } else {
                    val half = maxOf(1.dp.toPx(), size.height * 0.48f * peak)
                    drawLine(if (center in start..end) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.42f),
                        Offset(center, size.height / 2 - half), Offset(center, size.height / 2 + half),
                        strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                }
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
}

@Composable
internal fun RingtoneWaveformStatus(waveform: RingtoneWaveform) {
    val message = when (waveform) {
        RingtoneWaveform.Loading -> stringResource(R.string.ringtone_waveform_loading)
        RingtoneWaveform.Unavailable -> stringResource(R.string.ringtone_waveform_unavailable)
        is RingtoneWaveform.Ready -> when {
            waveform.analyzing -> stringResource(R.string.ringtone_waveform_progress,
                (waveform.fraction * 100).toInt().coerceIn(0, 99))
            waveform.fraction < 0.99f -> stringResource(R.string.ringtone_waveform_partial)
            else -> null
        }
    }
    message?.let {
        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
