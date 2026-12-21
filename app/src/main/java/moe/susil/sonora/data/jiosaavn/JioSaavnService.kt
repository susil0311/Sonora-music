package moe.susil.sonora.data.jiosaavn

import android.util.Base64
import moe.susil.sonora.data.Http
import moe.susil.sonora.data.TrackLog
import moe.susil.sonora.data.innertube.SharedStreamResolve
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import moe.susil.sonora.data.sources.StreamRequest
import kotlinx.serialization.json.JsonObject
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

@Serializable
data class RawArtistMapItem(
    val id: String = "",
    val name: String = "",
)

@Serializable
data class RawArtistMap(
    @SerialName("primary_artists") val primaryArtists: List<RawArtistMapItem> = emptyList(),
    // The optional all-artist payload varies by endpoint. Never let an
    // unexpected shape prevent the primary credits from decoding.
    val artists: JsonElement? = null,
) {
    fun creditNames(): List<String> = primaryArtists.map { it.name }.filter { it.isNotBlank() }
        .ifEmpty {
            (artists as? JsonArray).orEmpty().mapNotNull {
                ((it as? JsonObject)?.get("name") as? JsonPrimitive)?.content?.takeIf(String::isNotBlank)
            }
        }.distinct()
}

@Serializable
data class RawMoreInfo(
    val album_id: String = "",
    val album: String = "",
    @SerialName("encrypted_media_url") val encryptedMediaUrl: String = "",
    val duration: String = "",
    /**
     * Whether a 320kbps rendition exists, as `"true"`/`"false"`.
     *
     * The catalogue states this per track and it is frequently false. Asking
     * the CDN for `_320` anyway does not produce one.
     */
    @SerialName("320kbps") val has320: String = "",
    val artistMap: RawArtistMap = RawArtistMap(),
) {
    val supports320: Boolean get() = has320 == "1" || has320.equals("true", ignoreCase = true)
}

/** A decoded CDN URL and its nominal rendition bitrate. */
data class SaavnStream(val url: String, val kbps: Int?, val durationSec: Int? = null)

/**
 * Select the highest JioSaavn CDN rendition without losing URL parameters.
 *
 * The encrypted URL normally names the 96 kbps file and the catalogue states
 * whether the parallel 320 kbps object exists. CDN URLs are not guaranteed to
 * end at `.mp4`: cache-busting or access query parameters may follow it. The
 * old end-anchored match missed those URLs, left `_96.mp4` in place, and still
 * reported 320 upstream. Playback and Downloads consequently displayed 320
 * while both fetched the 96 kbps object.
 */
private val saavnRendition = Regex(
    "_(48|96|160|320)\\.(mp4|aac|mp3)$",
    RegexOption.IGNORE_CASE,
)
private val saavnTiers = listOf(320, 160, 96, 48)

/** Only real catalogue tiers, never an invented _128 or _64 URL. */
internal fun saavnTierAtOrBelow(cap: Int): Int? = saavnTiers.firstOrNull { it <= cap }

/** Lossless asks for the best Saavn AAC fallback, not a nonexistent FLAC tier. */
internal fun saavnRequestedTier(request: StreamRequest, sourceLimit: Int): Int? {
    val cap = (request as? StreamRequest.Capped)?.maxKbps ?: 320
    return saavnTierAtOrBelow(minOf(sourceLimit, cap))
}

/** Nominal bitrate identified by the returned media filename, not the requested tier. */
internal fun saavnBitrateFromUrl(url: String): Int? =
    saavnRendition.find(url.substringBefore('?').substringBefore('#'))
        ?.groupValues?.get(1)?.toIntOrNull()

internal fun selectBestSaavnStream(
    decryptedUrl: String,
    supports320: Boolean,
    maxKbps: Int = 320,
): SaavnStream? {
    if (decryptedUrl.isBlank()) return null
    val cap = saavnTierAtOrBelow(maxKbps) ?: return null
    val path = decryptedUrl.substringBefore('?').substringBefore('#')
    val rendition = saavnRendition.find(path)
        // Unknown URLs remain unknown. Never infer a bitrate from a query
        // parameter, or label a URL 320 solely from the catalogue flag.
        ?: return SaavnStream(decryptedUrl, null)
    val offered = rendition.groupValues[1].toInt()
    val extension = rendition.groupValues[2]
    val highestKnown = if (supports320) 320 else offered
    val targetKbps = saavnTierAtOrBelow(minOf(highestKnown, cap)) ?: return null
    if (targetKbps == offered) return SaavnStream(decryptedUrl, offered)
    return SaavnStream(
        decryptedUrl.replaceRange(rendition.range, "_$targetKbps.$extension"),
        targetKbps,
    )
}

@Serializable
data class RawSongItem(
    val id: String = "",
    val title: String = "",
    val image: String = "",
    /** JioSaavn sends this as the string `"1"` or `"0"`. */
    @SerialName("explicit_content") val explicitContent: String = "",
    @SerialName("more_info") val moreInfo: RawMoreInfo = RawMoreInfo()
) {
    val isExplicit: Boolean
        get() = explicitContent == "1" || explicitContent.equals("true", ignoreCase = true)
}

@Serializable
data class RawSearchResponse(
    val results: List<RawSongItem> = emptyList()
)

@Serializable
data class RawSongsResponse(
    val songs: List<RawSongItem> = emptyList()
)

/**
 * The service can return an id-keyed object or an array. Prefer the exact
 * requested key, and require an exact id for array entries. An unrelated
 * first object must never become a different song's audio.
 */
internal fun decodeSaavnSongDetails(root: JsonObject, songId: String, json: Json): RawSongItem? {
    fun decode(element: JsonObject?): RawSongItem? = element?.let {
        runCatching { json.decodeFromJsonElement(RawSongItem.serializer(), it) }.getOrNull()
    }
    val keyed = root[songId] as? JsonObject
        ?: ((root["songs"] as? JsonObject)?.get(songId) as? JsonObject)
    decode(keyed)?.let { song ->
        if (song.id.isBlank() || song.id == songId) return song.copy(id = songId)
    }
    val entries = (root["songs"] as? JsonArray).orEmpty()
    for (entry in entries) {
        val song = decode(entry as? JsonObject) ?: continue
        if (song.id == songId) return song
    }
    // Some responses contain a single song object rather than an envelope.
    return decode(root)?.takeIf { it.id == songId }
}

/**
 * Put uncensored catalogue rows ahead of their clean duplicates.
 *
 * Top-level so the pure ordering rule remains unit-testable without
 * initialising Android's Base64-backed service singleton on the JVM.
 */
internal fun prioritizeExplicit(songs: List<RawSongItem>): List<RawSongItem> =
    songs.sortedByDescending { it.isExplicit }

object JioSaavnService {
    private const val TAG = "Sonora"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val searches = SharedStreamResolve<String, List<RawSongItem>>(scope)
    private val streams = SharedStreamResolve<Pair<String, Int>, SaavnStream?>(scope)

    // https://www.jiosaavn.com/api.php
    private val BASE_URL = String(Base64.decode("aHR0cHM6Ly93d3cuamlvc2Fhdm4uY29tL2FwaS5waHA=", Base64.DEFAULT), Charsets.UTF_8)

    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    // Note: Sonora uses OkHttp engine for ktor
    private val client by lazy {
        HttpClient(OkHttp) {
            // Share the app's client (and therefore its proxy selector) rather
            // than opening a second, unproxied connection pool.
            engine { preconfigured = Http.transportClient }
            install(ContentNegotiation) { json(json) }
            install(HttpTimeout) {
                requestTimeoutMillis = 6_000
                connectTimeoutMillis = 4_000
                socketTimeoutMillis = 6_000
            }
            defaultRequest {
                url(BASE_URL)
                headers.append(HttpHeaders.Accept, "application/json")
                headers.append(HttpHeaders.UserAgent, "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36")
                headers.append("X-Forwarded-For", "49.36.0.1")
                headers.append("X-Real-IP", "49.36.0.1")
                headers.append("Accept-Language", "en-IN,en;q=0.9")
                headers.append(HttpHeaders.Cookie, "explicit_content=1")
            }
            expectSuccess = false
        }
    }

    private fun decryptUrl(encryptedUrl: String): String {
        if (encryptedUrl.isBlank()) return ""
        return try {
            val key = "38346591" // DES 8-byte key
            val secretKey = SecretKeySpec(key.toByteArray(Charsets.UTF_8), "DES")
            val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey)
            val decodedBytes = Base64.decode(encryptedUrl, Base64.DEFAULT)
            val decryptedBytes = cipher.doFinal(decodedBytes)
            String(decryptedBytes, Charsets.UTF_8).trim()
        } catch (e: Exception) {
            TrackLog.e(TAG, "JioSaavn URL decryption failed", e)
            ""
        }
    }

    /**
     * The best CDN URL this track really has, and the bitrate it will deliver.
     *
     * The rewrite to `_320` is conditional on [RawMoreInfo.supports320] rather
     * than applied to everything. Rewriting unconditionally is not an upgrade —
     * the CDN has no 320 rendition to serve for a track that hasn't got one —
     * and the old code did it anyway *and* then reported a flat 320 upstream.
     * A 96kbps stream advertised as 320 clears
     * [SourceResolver.worthSwapping][moe.susil.sonora.data.sources.SourceResolver]
     * against YouTube's 160kbps Opus, so the listener was swapped down to a
     * third of the bitrate on a line that claimed twice YouTube's.
     */
    private fun bestStream(encryptedUrl: String, supports320: Boolean, maxKbps: Int = 320): SaavnStream? {
        val decryptedUrl = decryptUrl(encryptedUrl)
        return selectBestSaavnStream(decryptedUrl, supports320, maxKbps)
    }

    suspend fun searchSongs(query: String): List<RawSongItem> {
        val term = query.trim()
        if (term.isBlank()) return emptyList()
        return searches.await(term) { searchUnshared(term) }
    }

    private suspend fun searchUnshared(query: String): List<RawSongItem> = runCatching {
        val response = client.get("") {
            parameter("__call", "search.getResults")
            parameter("_format", "json")
            parameter("_marker", "0")
            parameter("api_version", "4")
            parameter("ctx", "android")
            parameter("q", query)
            parameter("p", "1")
            parameter("n", "10")
        }

        if (response.status != HttpStatusCode.OK) {
            TrackLog.w(TAG, "Saavn search failed: HTTP ${response.status.value}")
            return@runCatching emptyList()
        }

        val body = json.decodeFromString<RawSearchResponse>(response.bodyAsText())
        body.results
    }.getOrElse {
        if (it is CancellationException) throw it
        TrackLog.w(TAG, "Saavn search error: ${it.message}")
        emptyList()
    }

    suspend fun getStreamUrl(saavnSongId: String, maxKbps: Int = 320): SaavnStream? {
        val cap = saavnTierAtOrBelow(maxKbps) ?: return null
        if (saavnSongId.isBlank()) return null
        return streams.await(saavnSongId to cap) { getStreamUnshared(saavnSongId, cap) }
    }

    private suspend fun getStreamUnshared(saavnSongId: String, maxKbps: Int): SaavnStream? {
        val result = runCatching {
            val response = client.get("") {
                parameter("__call", "song.getDetails")
                parameter("_format", "json")
                parameter("_marker", "0")
                parameter("api_version", "4")
                parameter("ctx", "android")
                parameter("pids", saavnSongId)
            }

            if (response.status != HttpStatusCode.OK) {
                TrackLog.w(TAG, "Saavn getDetails failed: HTTP ${response.status.value}")
                return@runCatching null
            }

            // `song.getDetails` does not answer with the `{"songs":[…]}`
            // envelope `search.getResults` uses. It answers with a map keyed by
            // the id that was asked for — `{"5xceLLNe":{…}}` — so decoding it
            // as [RawSongsResponse] found no `songs` key, produced an empty
            // list under `ignoreUnknownKeys`, and returned null without an
            // error or an exception to explain itself. Both shapes are read
            // here so neither endpoint changing its mind breaks the other.
            val root = json.parseToJsonElement(response.bodyAsText()) as? JsonObject
                ?: return@runCatching null
            val rawSong = decodeSaavnSongDetails(root, saavnSongId, json)
                ?: run {
                    TrackLog.w(TAG, "Saavn getDetails held no matching song for $saavnSongId")
                    return@runCatching null
                }

            bestStream(rawSong.moreInfo.encryptedMediaUrl, rawSong.moreInfo.supports320, maxKbps)
                ?.copy(durationSec = rawSong.moreInfo.duration.toIntOrNull()?.takeIf { it > 0 })
        }
        return result.getOrElse {
            if (it is CancellationException) throw it
            TrackLog.w(TAG, "Saavn getDetails error: ${it.message}")
            null
        }
    }
}
