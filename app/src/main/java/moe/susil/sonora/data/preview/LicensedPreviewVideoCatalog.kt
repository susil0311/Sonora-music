package moe.susil.sonora.data.preview

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    parseValidatedCatalog(raw).orEmpty()

private fun parseValidatedCatalog(raw: String): List<LicensedPreviewVideo>? {
    if (raw.length > MAX_CATALOG_BYTES) return null
    val root = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
    val rows = root["videos"] as? JsonArray ?: return null
    val entries = rows.asSequence().take(MAX_VIDEOS).mapNotNull { value ->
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
    return entries.takeUnless { rows.isNotEmpty() && it.isEmpty() }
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

    enum class Status { LOADING, READY, EMPTY, INVALID, TOO_LARGE, HTTP_ERROR, NETWORK_ERROR }
    data class Feedback(val catalogUrl: String, val status: Status, val count: Int = 0)
    private data class Cached(val url: String, val status: Status, val videos: List<LicensedPreviewVideo>, val at: Long)
    private val mutex = Mutex()
    private var cached: Cached? = null
    private val _feedback = MutableStateFlow<Feedback?>(null)
    val feedback = _feedback.asStateFlow()

    suspend fun load(catalogUrl: String, force: Boolean = false): List<LicensedPreviewVideo> = mutex.withLock {
        val key = catalogUrl.trim()
        val now = android.os.SystemClock.elapsedRealtime()
        cached?.takeIf {
            val ttl = if (it.status == Status.READY || it.status == Status.EMPTY) 120_000L else 20_000L
            !force && it.url == key && now - it.at in 0L until ttl
        }?.let { return@withLock it.videos }
        val url = approvedHttpsUrl(key)
        if (url == null) {
            cached = null
            _feedback.value = if (key.isEmpty()) null else Feedback(key, Status.INVALID)
            return@withLock emptyList()
        }
        _feedback.value = Feedback(key, Status.LOADING)
        val (status, entries) = try {
            withContext(Dispatchers.IO) {
                catalogClient.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
                    if (!response.isSuccessful) return@use Status.HTTP_ERROR to emptyList<LicensedPreviewVideo>()
                    val body = response.body
                    if (body.contentLength() > MAX_CATALOG_BYTES) return@use Status.TOO_LARGE to emptyList<LicensedPreviewVideo>()
                    val source = body.source()
                    if (source.request(MAX_CATALOG_BYTES + 1L)) return@use Status.TOO_LARGE to emptyList<LicensedPreviewVideo>()
                    val result = parseValidatedCatalog(source.readUtf8())
                        ?: return@use Status.INVALID to emptyList<LicensedPreviewVideo>()
                    (if (result.isEmpty()) Status.EMPTY else Status.READY) to result
                }
            }
        } catch (e: CancellationException) {
            // Don't leave a cancelled foreground request labelled as loading.
            if (_feedback.value?.catalogUrl == key) _feedback.value = null
            throw e
        } catch (_: Exception) {
            Status.NETWORK_ERROR to emptyList()
        }
        currentCoroutineContext().ensureActive()
        cached = Cached(key, status, entries, android.os.SystemClock.elapsedRealtime())
        _feedback.value = Feedback(key, status, entries.size)
        entries
    }
}
