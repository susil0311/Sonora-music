package com.mochyy.mochymusic.viewmodels

import android.content.Context
import android.os.SystemClock
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.backend.completed
import com.mochyy.mochymusic.constants.AuthUserKey
import com.mochyy.mochymusic.constants.InnerTubeCookieKey
import com.mochyy.mochymusic.constants.PageIdKey
import com.mochyy.mochymusic.constants.DataSyncIdKey
import com.mochyy.mochymusic.module.catalog.extractBrandPageId
import kotlinx.coroutines.delay
import com.mochyy.mochymusic.importer.YouTubeSessions
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.utils.dataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import timber.log.Timber

// Share the completed snapshot between Home, Library and the playlist page.
// Only metadata is cached. A partial response must never evict unseen playlists.
internal object AccountPlaylistIndex {
    private val fetch = Mutex()
    private var lastKey: String? = null
    private var lastFetch = 0L

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun observe(context: Context, version: Long, refresh: Boolean = false) =
        context.dataStore.data.let { if (refresh) it.take(1) else it }
            .map { prefs ->
                Triple(
                    prefs[InnerTubeCookieKey],
                    extractBrandPageId(prefs[PageIdKey], prefs[DataSyncIdKey]),
                    prefs[AuthUserKey]?.trim()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) },
                )
            }
            .distinctUntilChanged()
            .transformLatest<Triple<String?, String?, String?>, List<PlaylistItem>> { (cookie, page, user) ->
                fun current() = version == YouTubeSessions.libraryChanges.value
                if (cookie.isNullOrBlank() || !current()) {
                    emit(emptyList())
                    return@transformLatest
                }
                fun ready() = current() && CatalogBackend.cookie == cookie &&
                    CatalogBackend.pageId == page && (CatalogBackend.authUser ?: "0") == (user ?: "0")
                val identity = listOf(cookie, page.orEmpty(), user.orEmpty()).joinToString("\u0000")
                val key = "yt_playlists_" + MessageDigest.getInstance("SHA-256")
                    .digest(identity.toByteArray()).joinToString("") { "%02x".format(it) }
                val cache = HomeFeedCache(context)
                val cached = cache.loadAccountPlaylists(key).orEmpty()
                if (current()) emit(cached)
                // Startup may publish preferences before the provider has applied them.
                for (attempt in 1..20) {
                    if (!current() || ready()) break
                    delay(100)
                }
                fetch.withLock {
                    if (!ready()) return@withLock
                    if (!refresh && lastKey == key && SystemClock.elapsedRealtime() - lastFetch < 30_000L) {
                        cache.loadAccountPlaylists(key)?.let {
                            emit(it)
                            return@withLock
                        }
                    }
                    try {
                        val first = CatalogBackend.library("FEmusic_liked_playlists")
                        val initial = first.getOrThrow()
                        if (!ready()) return@withLock
                        if (initial.continuation != null) {
                            emit((initial.items.filterIsInstance<PlaylistItem>() + cached).distinctBy { it.id })
                        }
                        if (!ready()) return@withLock
                        val result = first.completed().getOrThrow()
                        currentCoroutineContext().ensureActive()
                        if (!ready()) return@withLock
                        val items = result.items.filterIsInstance<PlaylistItem>().distinctBy { it.id }
                        if (result.continuation == null) {
                            cache.saveAccountPlaylists(key, items)
                            lastKey = key
                            lastFetch = SystemClock.elapsedRealtime()
                            emit(items)
                        } else {
                            emit((items + cached).distinctBy { it.id })
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.w(e, "Could not refresh YouTube playlist list")
                    }
                }
            }.distinctUntilChanged().flowOn(Dispatchers.IO)
}
