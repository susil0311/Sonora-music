package moe.susil.sonora.data.recognition

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.util.UUID
import kotlin.math.abs

internal sealed interface RecognitionResult {
    data class Found(val match: RecognitionMatch) : RecognitionResult
    data object NoMatch : RecognitionResult
    data object Failed : RecognitionResult
    data object RateLimited : RecognitionResult
}

internal object SongRecognizer {
    private const val SAMPLE_RATE = 44_100
    const val RECORD_SECONDS = 12
    private const val RECORD_TIMEOUT_MS = 17_000L

    /**
     * Record only during the foreground, user-initiated recognition session. Send a
     * fingerprint, not the microphone recording, to the unofficial Shazam matching
     * endpoint. No Google session, location, profile or other Sonora identifiers.
     * Protocol inspiration: SimpMusic, Metrolist and Audile (GPL-3.0).
     */
    suspend fun recognize(onIdentifying: () -> Unit): RecognitionResult = try {
        val pcm = record()
        try {
            onIdentifying()
            val signature = withContext(Dispatchers.Default) {
                val coroutine = currentCoroutineContext()
                if (pcm.all { abs(it.toInt()) < 8 }) null
                else ShazamSignature.fromPcm(pcm, SAMPLE_RATE) { coroutine.ensureActive() }
            }
            if (signature == null) RecognitionResult.NoMatch
            else match(signature, pcm.size * 1000L / SAMPLE_RATE)
        } finally {
            pcm.fill(0)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        RecognitionResult.Failed
    }

    @SuppressLint("MissingPermission")
    private suspend fun record(): ShortArray = withContext(Dispatchers.IO) {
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
        var complete = false
        try {
            check(recorder.state == AudioRecord.STATE_INITIALIZED) { "Microphone unavailable" }
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Microphone did not start" }
            val deadline = SystemClock.elapsedRealtime() + RECORD_TIMEOUT_MS
            // Small non-blocking reads allow cancellation even when the mic stops providing frames.
            while (filled < pcm.size) {
                currentCoroutineContext().ensureActive()
                check(SystemClock.elapsedRealtime() < deadline) { "Microphone timed out" }
                val count = recorder.read(
                    pcm, filled, minOf(SAMPLE_RATE / 20, pcm.size - filled),
                    AudioRecord.READ_NON_BLOCKING,
                )
                check(count >= 0) { "Microphone read failed" }
                if (count == 0) delay(20) else filled += count
            }
            currentCoroutineContext().ensureActive()
            complete = true
            pcm
        } finally {
            if (!complete) pcm.fill(0)
            // stop() can fail after revocation or start failure; still release the microphone.
            runCatching { recorder.stop() }
            recorder.release()
        }
    }

    private suspend fun match(signature: String, sampleMs: Long): RecognitionResult {
        val client = HttpClient(OkHttp) {
            followRedirects = false
            install(HttpTimeout) {
                requestTimeoutMillis = 20_000
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 15_000
            }
        }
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
                    // Protocol placeholders only; no location permission or GPS access.
                    putJsonObject("geolocation") {
                        put("altitude", 0)
                        put("latitude", 0)
                        put("longitude", 0)
                    }
                    putJsonObject("signature") {
                        put("samplems", sampleMs)
                        put("timestamp", now)
                        put("uri", signature)
                    }
                    put("timestamp", now)
                    put("timezone", "UTC")
                }.toString())
            }
            return when {
                response.status == HttpStatusCode.NotFound -> RecognitionResult.NoMatch
                response.status == HttpStatusCode.TooManyRequests -> RecognitionResult.RateLimited
                response.status.isSuccess() ->
                    parseRecognitionMatch(response.bodyAsText())?.let { RecognitionResult.Found(it) }
                        ?: RecognitionResult.NoMatch
                else -> RecognitionResult.Failed
            }
        } finally {
            client.close()
        }
    }
}
