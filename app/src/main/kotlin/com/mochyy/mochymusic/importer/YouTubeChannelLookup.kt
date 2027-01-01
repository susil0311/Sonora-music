package com.mochyy.mochymusic.importer

import com.mochyy.mochymusic.module.catalog.CatalogAccount
import com.mochyy.mochymusic.module.catalog.parseCookieString
import com.mochyy.mochymusic.utils.await
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber

internal object YouTubeChannelLookup {
    private const val VERSION = "1.20250101.01.00"
    private const val MUSIC = "https://music.youtube.com"
    private const val WEB = "https://www.youtube.com"
    private val client by lazy {
        OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .callTimeout(8, TimeUnit.SECONDS).build()
    }

    suspend fun fetch(
        web: Boolean, cookie: String, auth: String, page: String?, visitor: String?,
    ): List<CatalogAccount> {
        val origin = if (web) WEB else MUSIC
        val jar = parseCookieString(cookie)
        val secret = listOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID")
            .firstNotNullOfOrNull { jar[it]?.takeIf(String::isNotBlank) } ?: return emptyList()
        val now = System.currentTimeMillis() / 1000
        val digest = MessageDigest.getInstance("SHA-1")
            .digest("$now $secret $origin".toByteArray())
            .joinToString("") { "%02x".format(Locale.ROOT, it) }
        val route = if (web) "switcher" else "accounts_list"
        return try {
            val request = Request.Builder()
                .url(if (web) "$WEB/getAccountSwitcherEndpoint" else "$MUSIC/youtubei/v1/account/accounts_list?prettyPrint=false")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36")
                .header("Origin", origin).header("X-Origin", origin).header("Referer", "$origin/")
                .header("Cookie", cookie).header("X-Goog-AuthUser", auth)
                .header("Authorization", "SAPISIDHASH ${now}_$digest")
            if (!web) {
                request.header("X-YouTube-Client-Name", "67").header("X-YouTube-Client-Version", VERSION)
                page?.let { request.header("X-Goog-PageId", it) }
                visitor?.takeIf { it.isNotBlank() }?.let { request.header("X-Goog-Visitor-Id", it) }
                val body = """{"context":{"client":{"clientName":"WEB_REMIX","clientVersion":"$VERSION"}}}"""
                request.post(body.toRequestBody("application/json".toMediaType()))
            }
            client.newCall(request.build()).await().use { response ->
                if (!response.isSuccessful) {
                    Timber.w("Channel lookup %s returned HTTP %d", route, response.code)
                    emptyList()
                } else {
                    val rows = YouTubeChannelParser.parse(response.body?.string().orEmpty(), auth, page)
                    if (rows.isEmpty()) Timber.w("No matching channels from %s", route)
                    rows
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            // Exception messages can contain response data or request headers.
            Timber.w("Channel lookup %s failed (%s)", route, failure.javaClass.simpleName)
            emptyList()
        }
    }
}
