package moe.susil.sonora.data.preview

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull
import moe.susil.sonora.data.Http
import moe.susil.sonora.data.model.Song
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.IOException
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Entry supplied by a provider that explicitly permits this HLS playback.
 * No catalogue ID is converted into a media URL by Sonora.
 */
internal data class LicensedPreviewVideo(
    val title: String,
    val artist: String,
    val hlsUrl: String,
    val videoId: String? = null,
    val startMs: Long = 0L,
)

private const val MAX_CATALOG_BYTES = 512 * 1024L
private const val MAX_VIDEOS = 2_000

private fun approvedHttpsUrl(value: String): HttpUrl? =
    value.trim().takeIf { it.length <= 8_192 }?.toHttpUrlOrNull()?.takeIf {
        it.isHttps && it.username.isEmpty() && it.password.isEmpty() && it.fragment == null
    }

internal fun licensedPreviewCatalogHost(value: String): String? = approvedHttpsUrl(value)?.host

internal fun isLicensedPreviewCatalogUrl(value: String): Boolean = approvedHttpsUrl(value) != null

private fun JsonObject.stringField(key: String): String? =
    (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }

/**
 * Contract: {"videos":[{"title":"…","artist":"…","hlsUrl":"https://…m3u8",
 * "ageRestricted":false,"videoId":"optional","startMs":0}]}.
 * The provider supplies direct authorized manifests, never a video watch URL.
 */
internal fun parseLicensedPreviewCatalog(raw: String): List<LicensedPreviewVideo> =
    parseCatalogResponse(raw).videos

internal enum class CatalogStatus { READY, EMPTY, INVALID, TOO_LARGE, UNAVAILABLE }

internal data class CatalogResult(
    val status: CatalogStatus,
    val videos: List<LicensedPreviewVideo> = emptyList(),
)

internal fun parseCatalogResponse(raw: String): CatalogResult {
    if (raw.length > MAX_CATALOG_BYTES) return CatalogResult(CatalogStatus.TOO_LARGE)
    val root = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return CatalogResult(CatalogStatus.INVALID)
    val rows = root["videos"] as? JsonArray ?: return CatalogResult(CatalogStatus.INVALID)
    if (rows.isEmpty()) return CatalogResult(CatalogStatus.EMPTY)
    val videos = rows.asSequence().take(MAX_VIDEOS).mapNotNull { value ->
        val row = value as? JsonObject ?: return@mapNotNull null
        val title = row.stringField("title") ?: return@mapNotNull null
        val artist = row.stringField("artist") ?: return@mapNotNull null
        if (title.length > 400 || artist.length > 400) return@mapNotNull null
        val restricted = row["ageRestricted"] as? JsonPrimitive
        // A provider must explicitly mark its entry as not age restricted.
        if (restricted == null || restricted.isString || restricted.booleanOrNull != false) return@mapNotNull null
        val hls = approvedHttpsUrl(row.stringField("hlsUrl").orEmpty()) ?: return@mapNotNull null
        if (!hls.encodedPath.endsWith(".m3u8", ignoreCase = true)) return@mapNotNull null
        val videoId = row.stringField("videoId")?.takeIf { it.length <= 128 }
        val startMs = (row["startMs"] as? JsonPrimitive)?.longOrNull ?: 0L
        LicensedPreviewVideo(title, artist, hls.toString(), videoId, startMs.coerceIn(0L, 7_200_000L))
    }.toList()
    return CatalogResult(if (videos.isEmpty()) CatalogStatus.INVALID else CatalogStatus.READY, videos)
}

private val identitySeparator = Regex("""[^\p{L}\p{M}\p{N}]+""")
private fun identity(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT).replace(identitySeparator, " ").trim()

/** Exact title and full artist, with a catalogue-ID match preferred when known. */
internal fun matchLicensedPreviewVideo(
    entries: List<LicensedPreviewVideo>,
    song: Song,
    verifiedVideoId: String? = null,
): LicensedPreviewVideo? {
    val title = identity(song.title)
    val artist = identity(song.artist)
    if (title.isEmpty() || artist.isEmpty()) return null
    val preferredId = if (song.isVideo) song.videoId else verifiedVideoId
    val exact = entries.filter {
        identity(it.title) == title && identity(it.artist) == artist &&
            (preferredId == null || it.videoId == null || it.videoId == preferredId)
    }
    val idMatches = exact.filter { preferredId != null && it.videoId == preferredId }
    return idMatches.ifEmpty { exact }.distinctBy { it.hlsUrl to it.startMs }.singleOrNull()
}

/**
 * No ambient account cookies or WebDAV credentials on licensed catalogue or
 * media requests. HTTPS only, including all manifest and segment requests.
 * External HLS is streamed directly rather than put in the artwork cache.
 */
internal object LicensedPreviewVideoCatalog {
    val transport by lazy {
        Http.transportClient.newBuilder()
            .cookieJar(CookieJar.NO_COOKIES)
            .followSslRedirects(false)
            .addInterceptor { chain ->
                if (!chain.request().url.isHttps) throw IOException("Licensed preview requires HTTPS")
                chain.proceed(chain.request())
            }
            .build()
    }
    private val catalogClient by lazy {
        transport.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
    }

    private data class Snapshot(val url: HttpUrl, val loadedAt: Long, val result: CatalogResult)
    @Volatile private var recent: Snapshot? = null
    private val lock = kotlinx.coroutines.sync.Mutex()

    suspend fun load(catalogUrl: String): List<LicensedPreviewVideo> = inspect(catalogUrl).videos

    suspend fun inspect(catalogUrl: String, refresh: Boolean = false): CatalogResult = withContext(Dispatchers.IO) {
        val url = approvedHttpsUrl(catalogUrl) ?: return@withContext CatalogResult(CatalogStatus.INVALID)
        lock.lock()
        try {
            val cached = recent
            if (!refresh && cached?.url == url && System.nanoTime() - cached.loadedAt < TimeUnit.SECONDS.toNanos(30)) {
                return@withContext cached.result
            }
            recent = null
            val result = catalogClient.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
                if (!response.isSuccessful) return@use CatalogResult(CatalogStatus.UNAVAILABLE)
                val body = response.body
                if (body.contentLength() > MAX_CATALOG_BYTES) return@use CatalogResult(CatalogStatus.TOO_LARGE)
                val source = body.source()
                if (source.request(MAX_CATALOG_BYTES + 1L)) return@use CatalogResult(CatalogStatus.TOO_LARGE)
                parseCatalogResponse(source.readUtf8())
            }
            if (result.status == CatalogStatus.READY || result.status == CatalogStatus.EMPTY) {
                recent = Snapshot(url, System.nanoTime(), result)
            }
            result
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            CatalogResult(CatalogStatus.UNAVAILABLE)
        } finally {
            lock.unlock()
        }
    }
}
