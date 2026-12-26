package moe.susil.sonora.data.sources

import moe.susil.sonora.data.Http
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * How big a stream's file is, without reading any of it — for catching an
 * addon that answers a full-length row with a short clip.
 *
 * The case this exists for: an addon that cannot serve a track in full hands
 * back its 30-second preview instead, under the same row, which still claims
 * the full runtime. Nothing in the catalogue answer can tell those apart. The
 * file's size can, because a file has to be big enough to hold the audio it
 * claims to.
 *
 * Only Direct Source Stream asks — see [SourceResolver.directStream]. Every
 * other path that puts an addon's copy under the listener auditions it first,
 * and the audition reads the decoded runtime, which is the better evidence and
 * makes this unnecessary there.
 */
internal object StreamLengthProbe {

    /**
     * The file's total size in bytes, or null when the server will not say.
     *
     * One ranged GET for a single byte, which every server that streams audio
     * has to support for seeking, and which answers the total in
     * `Content-Range`. A server that ignores the range answers 200 with the
     * whole file's `Content-Length`; the body is closed unread.
     */
    private data class Probe(
        val rejected: Boolean,
        val bytes: Long? = null,
        val contentType: String? = null,
    )

    suspend fun bytesOf(stream: SourceStream): Long? = probe(stream).bytes

    /**
     * A bare, extensionless URL is common in add-ons. If a row advertised a
     * lossless rendition but the stream response does not identify the codec,
     * ask for its explicit MIME type before rejecting it as unmeasurable.
     * The playback audition still verifies the decoder format and duration.
     */
    suspend fun reportedLosslessCodec(stream: SourceStream): String? =
        probe(stream).takeUnless { it.rejected }?.contentType?.let(::losslessCodecFromMime)

    internal fun losslessCodecFromMime(contentType: String?): String? =
        when (contentType?.substringBefore(';')?.trim()?.lowercase(java.util.Locale.ROOT)) {
            "audio/flac", "audio/x-flac", "application/x-flac" -> "flac"
            "audio/alac", "audio/x-alac" -> "alac"
            else -> null
        }

    private suspend fun probe(stream: SourceStream): Probe {
        val request = try {
            Request.Builder()
                .url(stream.url)
                .apply { stream.headers.forEach { (name, value) -> header(name, value) } }
                .header("Range", "bytes=0-0")
                .get()
                .build()
        } catch (_: IllegalArgumentException) {
            return Probe(rejected = true)
        }
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resume(Probe(rejected = true))
                }

                override fun onResponse(call: Call, response: Response) {
                    // Always close the body, including a response that races a skip.
                    val result = try {
                        response.use {
                            val contentType = it.header("Content-Type").orEmpty().lowercase()
                            if ((it.code != 200 && it.code != 206) ||
                                contentType.startsWith("text/html") ||
                                contentType.startsWith("application/json")) {
                                Probe(rejected = true)
                            } else {
                                val bytes = when (it.code) {
                                    206 -> it.header("Content-Range")
                                        ?.substringAfterLast('/')
                                        ?.trim()
                                        ?.toLongOrNull()
                                    200 -> it.header("Content-Length")?.toLongOrNull()
                                    else -> null
                                }?.takeIf { size -> size > 0 }
                                Probe(rejected = false, bytes = bytes, contentType = contentType)
                            }
                        }
                    } catch (_: Exception) {
                        Probe(rejected = true)
                    }
                    continuation.resume(result)
                }
            })
        }
    }

    /**
     * The URL's nominal tier is not proof that a CDN returned that rendition.
     * Before a background Saavn upgrade, reject an HTTP refusal, HTML/error
     * response, or a file far too small for its advertised bitrate and length.
     * Lengthless but successful audio still gets the existing decoder audition.
     */
    suspend fun verifySaavn(stream: SourceStream, durationSec: Int?): Boolean {
        val nominal = stream.format.kbps ?: return false
        val measured = probe(stream)
        if (measured.rejected) return false
        return measured.bytes?.let { plausibleSaavnSize(it, nominal, durationSec) } ?: true
    }

    internal fun plausibleSaavnSize(bytes: Long, nominalKbps: Int, durationSec: Int?): Boolean {
        if (bytes <= 0 || nominalKbps <= 0) return false
        if (durationSec == null || durationSec <= 0) return true
        val averageKbps = bytes * 8.0 / (durationSec * 1000.0)
        // A wide allowance for variable bitrate and file overhead; a nominal
        // 320 that is really a 96/160 kbps file cannot pass this lower bound.
        return averageKbps >= nominalKbps * 0.72
    }

    /**
     * Whether [bytes] of [format] is too small to hold [expectedSec] of audio,
     * give or take [slackSec].
     *
     * Asked of the most audio the file *could* hold, not the most likely: the
     * bytes divided by the lowest bitrate this kind of stream plausibly runs
     * at. A file that falls short even then cannot be the recording. Leaning
     * this way means a real copy is never refused for an optimistic bitrate
     * claim, and container overhead or embedded artwork only ever makes a file
     * look longer than it is.
     *
     * A 30-second 128 kbps preview is 480 kB, room for at most a minute at
     * the lossy floor, against a three-minute song — refused. The same song
     * in full at 96 kbps is 2.1 MB, room for well over four — kept. A short
     * song with a high-bitrate preview can slip past; the decoded-length check
     * in playback catches it a moment later.
     */
    fun tooShort(bytes: Long, format: StreamFormat, expectedSec: Int, slackSec: Int): Boolean {
        if (bytes <= 0 || expectedSec <= 0) return false
        val floorKbps = if (format.isLossless == true) {
            LOSSLESS_FLOOR_KBPS
        } else {
            minOf(format.kbps?.takeIf { it > 0 } ?: LOSSY_FLOOR_KBPS, LOSSY_FLOOR_KBPS)
        }
        val mostSec = bytes * 8.0 / (floorKbps * 1000.0)
        return mostSec < expectedSec - slackSec
    }

    /** Below what any 16-bit stereo FLAC of music runs at; quiet or mono material sits well above it. */
    private const val LOSSLESS_FLOOR_KBPS = 200

    /** Below every lossy tier an addon offers for music, so only a file that is genuinely short falls under it. */
    private const val LOSSY_FLOOR_KBPS = 64

    /** A size question, so it gets a size question's time: it runs before the first note. */
    private val client: OkHttpClient by lazy {
        Http.transportClient.newBuilder()
            .callTimeout(PROBE_TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()
    }

    private const val PROBE_TIMEOUT_SEC = 4L
}
