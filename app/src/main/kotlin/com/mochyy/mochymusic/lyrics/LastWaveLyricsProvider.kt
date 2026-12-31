package com.mochyy.mochymusic.lyrics

import android.content.Context
import com.mochyy.mochymusic.utils.AppProxy
import com.mochyy.mochymusic.utils.OfflineMode
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal object LastWaveLyricsProvider : LyricsProvider {
    override val name = "LastWave"
    override fun isEnabled(context: Context) = LyricsProviderRegistry.lastWaveEnabled && !OfflineMode.isOn

    private val client by lazy {
        AppProxy.sharedClient.newBuilder()
            .callTimeout(6, TimeUnit.SECONDS)
            .connectTimeout(3, TimeUnit.SECONDS)
            .followRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
    }

    override suspend fun getLyrics(
        id: String, title: String, artist: String, duration: Int, album: String?,
    ): Result<String> = try {
        val result = withContext(Dispatchers.IO) {
            if (!LyricsProviderRegistry.lastWaveEnabled || OfflineMode.isOn ||
                title.isBlank() || artist.isBlank()) return@withContext ""
            val url = okhttp3.HttpUrl.Builder().scheme("https").host("clashgram.org")
                .addPathSegments("v1/lyrics").apply {
                    addQueryParameter("title", title.trim())
                    addQueryParameter("artist", artist.trim())
                    if (duration > 0) addQueryParameter("duration", duration.toString())
                }.build()
            val request = okhttp3.Request.Builder().url(url)
                .header("Accept", "application/json").header("User-Agent", "SonoraMusic/Android").build()
            val json = fetch(request) ?: return@withContext ""
            LastWaveFormat.decode(json, duration)
        }
        Result.success(result)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        Result.failure(error)
    }

    override suspend fun getAllLyrics(
        id: String, title: String, artist: String, duration: Int, album: String?, callback: (String) -> Unit,
    ) {
        getLyrics(id, title, artist, duration, album).getOrNull()?.takeIf { it.isNotBlank() }?.let(callback)
    }

    private suspend fun fetch(request: okhttp3.Request): String? = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                cont.resumeWithException(e)
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                val payload = try {
                    response.use {
                        if (it.code == 404 || it.code == 204) return@use null
                        if (!it.isSuccessful) throw IOException("LastWave HTTP " + it.code)
                        val source = it.body?.source() ?: return@use null
                        if (source.request(2_097_153L)) throw IOException("LastWave response too large")
                        source.readUtf8()
                    }
                } catch (error: Exception) {
                    cont.resumeWithException(error)
                    return
                }
                cont.resume(payload)
            }
        })
    }
}
