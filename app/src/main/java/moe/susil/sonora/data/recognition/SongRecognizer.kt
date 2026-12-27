package moe.susil.sonora.data.recognition

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.abs
import kotlin.math.sqrt

@Serializable
internal data class RecognitionFingerprint(val uri: String, val sampleMs: Long)

internal sealed interface RecognitionResult {
    data class Found(val match: RecognitionMatch) : RecognitionResult
    /** Retryable failure; only this fingerprint may be queued, never the recording. */
    data class DeferredMatch(val fingerprint: RecognitionFingerprint) : RecognitionResult
    data object NoMatch : RecognitionResult
    data object Failed : RecognitionResult
    data object RateLimited : RecognitionResult
}

internal object SongRecognizer {
    private const val SAMPLE_RATE = 44_100
    internal val checkpointSeconds: List<Int> = listOf(4, 8)
    internal fun mayTryCheckpoint(previous: RecognitionResult?): Boolean =
        previous == null || previous == RecognitionResult.NoMatch
    const val RECORD_SECONDS = 12
    private const val RECORD_TIMEOUT_MS = 17_000L

    internal fun online(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * One continuous capture with a first lookup at four seconds, a second at
     * eight if the first missed quickly, and a final fingerprint at twelve.
     * Never overlap provider requests, and stop recording on the first match.
     * Raw samples are never persisted; only an explicit AudD opt-in can upload them.
     */
    suspend fun recognize(
        context: Context,
        auddToken: String?,
        onLevel: (Float, Float) -> Unit,
        onCaptureEnded: () -> Unit,
        onIdentifying: () -> Unit,
    ): RecognitionResult = coroutineScope {
        var early: Deferred<RecognitionResult>? = null
        var lastEarlyResult: RecognitionResult? = null
        var pcm: ShortArray? = null
        try {
            val captured = try {
                record(
                    onLevel = onLevel,
                    onCheckpoint = checkpoint@{ sample ->
                        // Keep at most one lookup in flight. A slow response must not
                        // queue old fingerprints or multiply requests to the provider.
                        val pending = early
                        if (pending != null) {
                            if (!pending.isCompleted) {
                                sample.fill(0)
                                return@checkpoint
                            }
                            lastEarlyResult = pending.await()
                        }
                        if (mayTryCheckpoint(lastEarlyResult) && online(context)) {
                            early = async(start = CoroutineStart.UNDISPATCHED) {
                                try {
                                    fingerprint(sample)?.let { matchFingerprint(it) } ?: RecognitionResult.NoMatch
                                } finally {
                                    sample.fill(0)
                                }
                            }
                        } else sample.fill(0)
                    },
                    earlyFound = {
                        val job = early
                        job != null && job.isCompleted && job.await() is RecognitionResult.Found
                    },
                )
            } finally {
                onCaptureEnded()
            }
            pcm = captured
            onIdentifying()
            val first = early?.let { job -> withTimeoutOrNull(1_000L) { job.await() } } ?: lastEarlyResult
            if (first is RecognitionResult.Found) return@coroutineScope first
            early?.cancelAndJoin()
            val fp = fingerprint(captured) ?: return@coroutineScope RecognitionResult.NoMatch
            val main = when {
                first == RecognitionResult.RateLimited -> RecognitionResult.RateLimited
                !online(context) -> RecognitionResult.DeferredMatch(fp)
                else -> matchFingerprint(fp)
            }
            if (main is RecognitionResult.Found || auddToken.isNullOrBlank() || !online(context)) {
                return@coroutineScope main
            }
            // A provider's failure must never silently switch to uploading raw audio:
            // auddToken is supplied only when the listener explicitly enabled it.
            val backup = matchAudD(captured, auddToken)
            if (backup is RecognitionResult.Found) backup
            else if (main is RecognitionResult.DeferredMatch || main == RecognitionResult.RateLimited) main
            else backup
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            RecognitionResult.Failed
        } finally {
            early?.cancel()
            pcm?.fill(0)
        }
    }

    private suspend fun fingerprint(pcm: ShortArray): RecognitionFingerprint? =
        withContext(Dispatchers.Default) {
            val coroutine = currentCoroutineContext()
            if (pcm.isEmpty() || pcm.all { abs(it.toInt()) < 8 }) null
            else RecognitionFingerprint(
                ShazamSignature.fromPcm(pcm, SAMPLE_RATE) { coroutine.ensureActive() },
                pcm.size * 1000L / SAMPLE_RATE,
            )
        }

    @SuppressLint("MissingPermission")
    private suspend fun record(
        onLevel: (Float, Float) -> Unit,
        onCheckpoint: suspend (ShortArray) -> Unit,
        earlyFound: suspend () -> Boolean,
    ): ShortArray = withContext(Dispatchers.IO) {
        val channel = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minimum = AudioRecord.getMinBufferSize(SAMPLE_RATE, channel, encoding)
        check(minimum > 0) { "Microphone format unavailable" }
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC, SAMPLE_RATE, channel, encoding,
            maxOf(minimum, SAMPLE_RATE / 5 * 2),
        )
        val pcm = ShortArray(SAMPLE_RATE * RECORD_SECONDS)
        var filled = 0
        var checkpointIndex = 0
        var lastMeter = 0L
        try {
            check(recorder.state == AudioRecord.STATE_INITIALIZED)
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            val deadline = SystemClock.elapsedRealtime() + RECORD_TIMEOUT_MS
            while (filled < pcm.size) {
                currentCoroutineContext().ensureActive()
                check(SystemClock.elapsedRealtime() < deadline) { "Microphone timed out" }
                if (checkpointIndex > 0 && earlyFound()) break
                val count = recorder.read(
                    pcm, filled, minOf(SAMPLE_RATE / 20, pcm.size - filled), AudioRecord.READ_NON_BLOCKING,
                )
                check(count >= 0) { "Microphone read failed" }
                if (count == 0) {
                    delay(20)
                    continue
                }
                filled += count
                val now = SystemClock.elapsedRealtime()
                if (now - lastMeter >= 80L) {
                    lastMeter = now
                    var sum = 0.0
                    for (i in filled - count until filled) {
                        val normalized = pcm[i] / 32768.0
                        sum += normalized * normalized
                    }
                    val rms = (sqrt(sum / count) * 5).toFloat().coerceIn(0f, 1f)
                    withContext(Dispatchers.Main.immediate) {
                        onLevel(rms, filled.toFloat() / pcm.size)
                    }
                }
                if (checkpointIndex < checkpointSeconds.size && filled >= SAMPLE_RATE * checkpointSeconds[checkpointIndex]) {
                    checkpointIndex++
                    onCheckpoint(pcm.copyOf(filled))
                }
            }
            currentCoroutineContext().ensureActive()
            pcm.copyOf(filled)
        } finally {
            pcm.fill(0)
            runCatching { recorder.stop() }
            recorder.release()
        }
    }

    private fun client() = HttpClient(OkHttp) {
        followRedirects = false
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 15_000
        }
    }

    /** Also used by offline retry. No location, account ID, audio or auth cookie is attached. */
    internal suspend fun matchFingerprint(fp: RecognitionFingerprint): RecognitionResult {
        val client = client()
        try {
            val response = client.post(
                "https://amp.shazam.com/discovery/v5/en/US/android/-/tag/" +
                    "${UUID.randomUUID().toString().uppercase(java.util.Locale.ROOT)}/${UUID.randomUUID()}",
            ) {
                parameter("sync", "true")
                parameter("webv3", "true")
                parameter("sampling", "true")
                parameter("connected", "")
                parameter("shazamapiversion", "v3")
                parameter("sharehub", "true")
                parameter("video", "v3")
                header("User-Agent", System.getProperty("http.agent") ?: "Sonora")
                header("Content-Language", "en_US")
                contentType(ContentType.Application.Json)
                val now = System.currentTimeMillis() / 1000
                setBody(buildJsonObject {
                    putJsonObject("geolocation") {
                        put("altitude", 0)
                        put("latitude", 0)
                        put("longitude", 0)
                    }
                    putJsonObject("signature") {
                        put("samplems", fp.sampleMs)
                        put("timestamp", now)
                        put("uri", fp.uri)
                    }
                    put("timestamp", now)
                    put("timezone", "UTC")
                }.toString())
            }
            return when {
                response.status == HttpStatusCode.NotFound -> RecognitionResult.NoMatch
                response.status == HttpStatusCode.TooManyRequests -> RecognitionResult.RateLimited
                response.status.value in 500..599 -> RecognitionResult.DeferredMatch(fp)
                response.status.isSuccess() ->
                    parseRecognitionMatch(response.bodyAsText())?.let { RecognitionResult.Found(it) }
                        ?: RecognitionResult.NoMatch
                else -> RecognitionResult.Failed
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: java.io.IOException) {
            // Includes connection errors/timeouts; the user may explicitly queue the fingerprint.
            return RecognitionResult.DeferredMatch(fp)
        } catch (_: Exception) {
            return RecognitionResult.Failed
        } finally {
            client.close()
        }
    }

    private suspend fun matchAudD(pcm: ShortArray, token: String): RecognitionResult {
        val wav = pcmToWav(pcm, SAMPLE_RATE)
        val client = client()
        try {
            val response = client.post("https://api.audd.io/") {
                setBody(MultiPartFormDataContent(formData {
                    append("api_token", token)
                    append("file", wav, Headers.build {
                        append(HttpHeaders.ContentType, "audio/wav")
                        append(HttpHeaders.ContentDisposition, "filename=\"clip.wav\"")
                    })
                    append("return", "spotify")
                }))
            }
            return when {
                response.status == HttpStatusCode.TooManyRequests -> RecognitionResult.RateLimited
                response.status.isSuccess() -> parseAudDMatch(response.bodyAsText())
                    ?.let { RecognitionResult.Found(it) } ?: RecognitionResult.NoMatch
                else -> RecognitionResult.Failed
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return RecognitionResult.Failed
        } finally {
            client.close()
            wav.fill(0)
        }
    }
}

internal fun pcmToWav(pcm: ShortArray, rate: Int): ByteArray =
    ByteBuffer.allocate(44 + pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray(Charsets.US_ASCII))
        putInt(36 + pcm.size * 2)
        put("WAVEfmt ".toByteArray(Charsets.US_ASCII))
        putInt(16)
        putShort(1) // PCM
        putShort(1) // mono
        putInt(rate)
        putInt(rate * 2)
        putShort(2)
        putShort(16)
        put("data".toByteArray(Charsets.US_ASCII))
        putInt(pcm.size * 2)
        for (sample in pcm) putShort(sample)
    }.array()
