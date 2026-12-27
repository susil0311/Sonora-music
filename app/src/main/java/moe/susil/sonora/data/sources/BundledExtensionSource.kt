package moe.susil.sonora.data.sources

import android.content.res.AssetManager
import java.util.Base64
import kotlinx.coroutines.CancellationException
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.jiosaavn.saavnBitrateFromUrl
import moe.susil.sonora.data.jiosaavn.saavnRequestedTier
import moe.susil.sonora.data.sources.module.BundledAudioExtension
import moe.susil.sonora.data.sources.module.ModuleSandboxPolicy
import moe.susil.sonora.data.sources.module.SandboxDns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal class BundledExtensionSource(
    override val config: SourceConfig,
    assets: AssetManager,
) : MusicSource, SourceRegistry.ConfigBacked {
    override val configId get() = config.id
    override val kind get() = config.kind
    override val displayName get() = config.displayName

    private val mornye = kind == SourceKind.MORNYE_JIOSAAVN
    private val qobuz = kind == SourceKind.QOBUZ_EXTENSION
    private val extension = BundledAudioExtension(
        assets,
        filename = when (kind) {
            SourceKind.QOBUZ_EXTENSION -> "qobuz.zip"
            SourceKind.LOSSLESS_FLAC_EXTENSION -> "lossless-flac.zip"
            SourceKind.MORNYE_JIOSAAVN -> "mornye-jiosaavn.sflx"
            else -> error("No bundled audio extension for $kind")
        },
        mornye = mornye,
    )

    private fun extensionSettings(): Map<String, String> {
        val quality = config.activeQuality?.value ?: return emptyMap()
        return when (kind) {
            SourceKind.QOBUZ_EXTENSION -> mapOf("quality" to quality, "dlQuality" to quality)
            SourceKind.LOSSLESS_FLAC_EXTENSION -> mapOf("preferred_quality" to quality)
            else -> emptyMap()
        }
    }

    private fun isLossyCapSelected(): Boolean = when (kind) {
        SourceKind.QOBUZ_EXTENSION -> config.activeQuality?.value?.contains("(5)") == true
        SourceKind.LOSSLESS_FLAC_EXTENSION -> config.activeQuality?.value == "HIGH"
        else -> false
    }

    override suspend fun health(): SourceHealth = try {
        if (extension.call("probe", JSONArray()) == "true") SourceHealth.Ok()
        else SourceHealth.Rejected("The audio hook is missing")
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        SourceHealth.Rejected("The bundled extension could not start")
    }

    override suspend fun search(
        query: String,
        limit: Int,
        waitForAll: Boolean,
        request: StreamRequest?,
        target: TrackMatcher.Target?,
    ): List<Song> {
        if (query.isBlank() || limit <= 0) return emptyList()
        if (mornye) {
            if (request != null && saavnRate(request) == null) return emptyList()
            val rows = JSONArray(extension.call("searchTracks", JSONArray().put(query).put(limit.coerceAtMost(30))))
            return (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.toSaavnSong() }.take(limit)
        }
        if (qobuz) {
            if (request is StreamRequest.Capped && request.maxKbps < QOBUZ_MP3_KBPS) return emptyList()
            val raw = extension.call(
                "searchTracks",
                JSONArray().put(query).put(limit.coerceAtMost(25)),
                extensionSettings(),
            )
            if (raw == "null" || raw == "undefined" || !raw.trimStart().startsWith("[")) return emptyList()
            val rows = JSONArray(raw)
            val mp3Selected = isLossyCapSelected()
            return (0 until rows.length()).mapNotNull { index ->
                rows.optJSONObject(index)?.let { item ->
                    parseQobuzSearchRow(
                        item = item,
                        configId = configId,
                        mp3Selected = mp3Selected,
                        targetDurationSec = target?.durationSec,
                    )
                }
            }.take(limit)
        }

        // MySpoti provides a recording lookup hook, not a free-text catalogue.
        val track = target ?: return emptyList()
        if (track.title.isBlank() || track.artist.isBlank()) return emptyList()
        val metadata = JSONObject().put("title", track.title).put("artist", track.artist)
            .put("artists", JSONArray().put(track.artist)).put("album", track.album.orEmpty())
            .put("durationMs", track.durationSec?.times(1_000L) ?: 0L).put("ahead", false)
        track.durationSec?.let { metadata.put("targetDurationSec", it) }
        TrackMatcher.normalizedIsrc(track.isrc)?.let { metadata.put("isrc", it) }
        val reference = Base64.getUrlEncoder().withoutPadding().encodeToString(metadata.toString().encodeToByteArray())
        return listOf(
            Song(
                videoId = SourceRegistry.trackKey(configId, reference),
                title = track.title,
                artist = track.artist,
                thumbnailUrl = null,
                albumName = track.album,
                durationText = track.durationSec?.toDurationText(),
                isExplicit = track.isExplicit,
            ),
        )
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? = withContext(Dispatchers.IO) {
        val rate = if (mornye) saavnRate(request) ?: return@withContext null else null
        var targetDurationSec: Int? = null
        var expectedQobuzId: String? = null
        val args = if (rate != null) {
            JSONArray().put(trackId).put("AAC_$rate")
        } else {
            if (trackId.length > 12_000) return@withContext null
            val decoded = runCatching {
                JSONObject(Base64.getUrlDecoder().decode(trackId).decodeToString())
            }.getOrNull()
            val metadata = if (decoded != null) {
                targetDurationSec = decoded.optInt("targetDurationSec").takeIf { it > 0 }
                decoded.put("id", trackId).put("uri", "")
            } else {
                JSONObject().put("id", trackId).put("qobuzId", trackId).put("uri", "")
            }
            if (qobuz) expectedQobuzId = metadata.optString("qobuzId").takeIf { it.isNotBlank() }
            JSONArray().put(metadata)
        }
        val raw = extension.call(
            if (mornye) "getDownloadUrl" else "audio-source",
            args,
            extensionSettings(),
        )
        if (raw == "null" || raw == "undefined") return@withContext null
        val result = JSONObject(raw)
        if (mornye && !result.optBoolean("success")) return@withContext null
        if (qobuz) {
            val returnedId = result.optString("trackId").takeIf { it.isNotBlank() }
            if (expectedQobuzId != null && returnedId != null && returnedId != expectedQobuzId) {
                return@withContext null
            }
        }
        if (mornye) {
            val returnedId = result.optJSONObject("track")?.optString("id").orEmpty()
            if (returnedId.isNotBlank() && returnedId != trackId) return@withContext null
        }
        if (result.has("outcome") || result.has("transform") || result.has("manifest")) return@withContext null
        val url = result.optString("url").toHttpUrlOrNull() ?: return@withContext null
        if (url.scheme != "https" || url.username.isNotEmpty() || url.password.isNotEmpty() ||
            !ModuleSandboxPolicy.allowsDestination(url.toString(), "https://example.com")
        ) return@withContext null
        SandboxDns(allowPrivate = false).lookup(url.host)

        val codec = if (mornye) "aac" else ModuleSource.codecOf(
            result.optString("mimeType").takeIf { it.isNotBlank() },
            result.optString("codec").takeIf { it.isNotBlank() },
            url.encodedPath,
        )
        // Mornye's "quality" field repeats the requested tier, so it is
        // not independent evidence of what its returned URL points at.
        val actualSaavnRate = if (mornye) {
            val fromPath = saavnBitrateFromUrl(url.encodedPath)
            val reported = result.optInt("bitrateKbps").takeIf { it in 1..320 }
            val observed = listOfNotNull(fromPath, reported).minOrNull() ?: return@withContext null
            if (observed > (rate ?: return@withContext null)) return@withContext null
            observed
        } else null
        val format = StreamFormat(
            codec = codec,
            kbps = actualSaavnRate ?: result.optInt("bitrateKbps").takeIf { it > 0 }
                ?: if (qobuz && codec == "mp3") QOBUZ_MP3_KBPS else null,
            bitDepth = result.optInt("bitDepth").takeIf { it in 8..32 },
            sampleRateHz = normalizeSampleRateHz(result),
        )
        when (request) {
            StreamRequest.Lossless -> if (!mornye && !isLossyCapSelected() && format.isLossless != true &&
                !(qobuz && format.isLossless == false)
            ) return@withContext null
            is StreamRequest.Capped -> {
                val kbps = format.kbps ?: return@withContext null
                if (format.isLossless == true || kbps > request.maxKbps) return@withContext null
            }
            StreamRequest.Best -> Unit
        }
        val durationMs = result.optLong("durationMs").takeIf { it > 0 }
            ?: result.optJSONObject("track")?.optLong("duration_ms")?.takeIf { it > 0 }
        val durationSec = durationMs?.div(1_000)?.toInt()?.takeIf { it > 0 }
        val expectedDurationSec = targetDurationSec
        if (expectedDurationSec != null && durationSec != null &&
            abs(durationSec - expectedDurationSec) > maxOf(SourceResolver.upgradeSlackSec(), MAX_DURATION_DRIFT_SEC)
        ) return@withContext null
        SourceStream(
            url = url.toString(),
            format = format,
            durationSec = durationSec,
            belowRequest = mornye && request is StreamRequest.Lossless,
            headers = streamHeaders(result.optJSONObject("headers")),
        )
    }

    private fun JSONObject.toSaavnSong(): Song? {
        val id = optString("id").takeIf { it.isNotBlank() } ?: return null
        val title = optString("name").ifBlank { optString("title") }.takeIf { it.isNotBlank() } ?: return null
        return Song(
            videoId = SourceRegistry.trackKey(configId, id),
            title = title,
            artist = optString("artists"),
            albumName = optString("album_name").ifBlank { null },
            thumbnailUrl = optString("cover_url").ifBlank { null },
            durationText = optLong("duration_ms").div(1_000).toInt().takeIf { it > 0 }?.toDurationText(),
        )
    }

    private fun saavnRate(request: StreamRequest): Int? {
        val sourceLimit = config.activeQuality?.value?.toIntOrNull() ?: 320
        return saavnRequestedTier(request, sourceLimit)
    }

    private fun streamHeaders(headers: JSONObject?): Map<String, String> = buildMap {
        if (headers == null) return@buildMap
        for (key in headers.keys()) {
            val value = headers.optString(key)
            if (key.lowercase() in ALLOWED_MEDIA_HEADERS && value.length <= 2_000 &&
                value.none { it == '\r' || it == '\n' }
            ) put(key, value)
        }
    }

    internal companion object {
        private val ALLOWED_MEDIA_HEADERS = setOf("user-agent", "referer", "origin", "accept")
        private const val QOBUZ_MP3_KBPS = 320
        private const val MAX_DURATION_DRIFT_SEC = 5

        private fun Int.toDurationText(): String = "%d:%02d".format(Locale.ROOT, this / 60, this % 60)

        /**
         * Normalizes Qobuz / extension sample rates reported in either Hz (44100)
         * or kHz (44.1, 96, 192) into whole Hz within Decoder bounds.
         */
        internal fun normalizeSampleRateHz(result: JSONObject): Int? {
            val raw = when {
                result.has("sampleRate") && !result.isNull("sampleRate") -> result.optDouble("sampleRate", -1.0)
                result.has("sampling_rate") && !result.isNull("sampling_rate") -> result.optDouble("sampling_rate", -1.0)
                else -> -1.0
            }
            return normalizeSampleRateHz(raw)
        }

        internal fun normalizeSampleRateHz(raw: Double): Int? {
            if (!raw.isFinite() || raw <= 0.0) return null
            val hz = if (raw < 1_000.0) (raw * 1_000.0).roundToInt() else raw.roundToInt()
            return hz.takeIf { it in 8_000..768_000 }
        }

        internal fun parseQobuzSearchRow(
            item: JSONObject,
            configId: String,
            mp3Selected: Boolean,
            targetDurationSec: Int? = null,
        ): Song? {
            val qobuzId = item.optString("id").takeIf { it.isNotBlank() } ?: return null
            val rawTitle = item.optString("title").takeIf { it.isNotBlank() } ?: return null
            val title = TrackMatcher.withRecordingVersion(rawTitle, item.opt("version") as? String)
            val artist = item.optString("artist").trim()
            val album = TrackMatcher.withRecordingVersion(item.optString("album"), item.opt("albumVersion") as? String)
                .takeIf { it.isNotBlank() }
            val durationMs = item.optLong("durationMs").takeIf { it > 0 } ?: 0L
            val durationSec = (durationMs / 1_000L).toInt().takeIf { it > 0 }
            val metadata = JSONObject()
                .put("qobuzId", qobuzId)
                .put("title", title)
                .put("artist", artist)
                .put("artists", JSONArray().apply { if (artist.isNotBlank()) put(artist) })
                .put("album", album.orEmpty())
                .put("durationMs", durationMs)
                .put("ahead", false)
            TrackMatcher.normalizedIsrc(item.optString("isrc"))?.let { metadata.put("isrc", it) }
            if (targetDurationSec != null && targetDurationSec > 0) {
                metadata.put("targetDurationSec", targetDurationSec)
            }
            val reference = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(metadata.toString().encodeToByteArray())
            return Song(
                videoId = SourceRegistry.trackKey(configId, reference),
                title = title,
                artist = artist,
                thumbnailUrl = item.optString("coverUrl").takeIf { it.isNotBlank() },
                albumName = album,
                durationText = durationSec?.toDurationText(),
                // An omitted explicit flag is unknown, not a clean edition.
                // Treating it as false discarded valid Qobuz matches for
                // explicit YouTube rows before the endpoint was even opened.
                isExplicit = when (val explicit = item.opt("explicit")) {
                    is Boolean -> explicit
                    is String -> explicit.toBooleanStrictOrNull()
                    else -> null
                },
                isrc = TrackMatcher.normalizedIsrc(item.optString("isrc")),
                sourceQuality = if (mp3Selected) "HIGH" else ModuleSource.LOSSLESS,
                sourceHiRes = !mp3Selected && item.optBoolean("isHiRes"),
            )
        }
    }
}
