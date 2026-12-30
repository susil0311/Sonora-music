package com.mochyy.mochymusic.ui.screens.artist

import com.mochyy.mochymusic.utils.SecretVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

// Adapted from Sonora's ArtistSignatures.kt. Keep credential-bearing paths out of logs.
data class ArtistSignature(
    val imageUrl: String,
    val aspect: Float,
    /** Lowercased asset format (`svg`, `png`, …); "" when unknown. */
    val format: String = "",
)

internal object ArtistSignatures {
    private const val Domain = "artist_signature"
    private data class Result(val at: Long, val signature: ArtistSignature?)
    private val cache = android.util.LruCache<Pair<String, String>, Result>(64)
    private val client by lazy {
        OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS)
            .followRedirects(false).build()
    }

    private fun base(raw: String) = raw.trim().trimEnd('/').toHttpUrlOrNull()?.takeIf {
        it.isHttps && it.username.isEmpty() && it.password.isEmpty() &&
            it.query == null && it.fragment == null && raw.length <= 2048
    }

    suspend fun encrypt(raw: String): String? = withContext(Dispatchers.IO) {
        val url = base(raw)?.toString() ?: return@withContext null
        SecretVault.seal(url, Domain).takeIf { it != url && SecretVault.open(it, Domain) == url }
    }

    suspend fun lookup(name: String, encrypted: String): ArtistSignature? = withContext(Dispatchers.IO) {
        if (name.isBlank() || encrypted.isBlank()) return@withContext null
        val key = encrypted to name.trim().lowercase(Locale.ROOT)
        val now = android.os.SystemClock.elapsedRealtime()
        cache.get(key)?.let { if (now - it.at < 600_000L) return@withContext it.signature }
        val raw = SecretVault.open(encrypted, Domain) ?: return@withContext null
        val url = base(raw)?.newBuilder()?.addPathSegments("v1/signatures")
            ?.addQueryParameter("artist", name.trim())?.build() ?: return@withContext null
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.peekBody(512L * 1024).string()
                parse(body).also { cache.put(key, Result(now, it)) }
            }
        } catch (_: java.io.IOException) {
            null
        }
    }

    internal fun parse(body: String): ArtistSignature? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (!root.has("signatures") && root.has("matches")) return null
        val signatures = root.optJSONArray("signatures") ?: return null
        var best: ArtistSignature? = null
        var bestScore = Int.MIN_VALUE
        var bestArea = -1L
        for (i in 0 until signatures.length()) {
            val sig = signatures.optJSONObject(i) ?: continue
            val url = extractUrl(sig)?.takeIf { it.toHttpUrlOrNull()?.isHttps == true } ?: continue
            val score = rank(sig, url)
            // Resolution only breaks ties: a larger raster of the same rank
            // upscales less on the header.
            val area = extractArea(sig)
            if (best == null || score > bestScore || (score == bestScore && area > bestArea)) {
                bestScore = score
                bestArea = area
                best = ArtistSignature(
                    imageUrl = url,
                    aspect = extractAspect(sig),
                    format = extractFormat(sig, url),
                )
            }
        }
        return best
    }

    private fun extractFormat(sig: JSONObject, url: String): String {
        sig.optJSONObject("asset")?.optString("format")?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotBlank() }?.let { return it }
        sig.optString("format").lowercase(Locale.ROOT)
            .takeIf { it.isNotBlank() }?.let { return it }
        return url.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.ROOT)
    }

    private fun rank(sig: JSONObject, url: String): Int {
        val status = sig.optJSONObject("license")?.optString("status").orEmpty().lowercase(Locale.ROOT)
        val license = when (status) {
            "known" -> 2
            "requires_review" -> 1
            else -> 0
        }
        val formatScore = when (extractFormat(sig, url)) {
            "svg" -> 2
            "png" -> 1
            else -> 0
        }
        val verification = sig.optString("verification").lowercase(Locale.ROOT)
        val verificationScore = when (verification) {
            "artist_verified" -> 3
            "verified" -> 2
            "unverified" -> 1
            else -> 0
        }
        val panoramic = if (extractAspect(sig) >= 1.4f) 1 else 0
        return license * 1000 + formatScore * 100 + verificationScore * 10 + panoramic
    }

    private fun extractUrl(sig: JSONObject): String? {
        sig.optJSONObject("asset")?.optString("url")?.takeIf { it.startsWith("http") }?.let { return it }
        // Some builds serve the mirror as a bare string asset.
        sig.optString("asset").takeIf { it.startsWith("http") }?.let { return it }
        sig.optString("url").takeIf { it.startsWith("http") }?.let { return it }
        sig.optString("original_url").takeIf { it.startsWith("http") }?.let { return it }
        sig.optString("originalUrl").takeIf { it.startsWith("http") }?.let { return it }
        return null
    }

    private fun extractAspect(sig: JSONObject): Float {
        val asset = sig.optJSONObject("asset")
        val w = sig.optInt("width").takeIf { it > 0 }
            ?: asset?.optInt("width")?.takeIf { it > 0 }
        val h = sig.optInt("height").takeIf { it > 0 }
            ?: asset?.optInt("height")?.takeIf { it > 0 }
        return if (w != null && h != null && h > 0) w.toFloat() / h else 2.5f
    }

    private fun extractArea(sig: JSONObject): Long {
        val asset = sig.optJSONObject("asset")
        val w = sig.optInt("width").takeIf { it > 0 }
            ?: asset?.optInt("width")?.takeIf { it > 0 } ?: return 0
        val h = sig.optInt("height").takeIf { it > 0 }
            ?: asset?.optInt("height")?.takeIf { it > 0 } ?: return 0
        return w.toLong() * h
    }
}
