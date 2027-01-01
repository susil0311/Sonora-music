package com.mochyy.mochymusic.importer

import android.content.Context
import com.mochyy.mochymusic.backend.CatalogBackend
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.datastore.preferences.core.*
import com.mochyy.mochymusic.constants.*
import com.mochyy.mochymusic.importer.transfer.TransferRestore
import com.mochyy.mochymusic.module.catalog.*
import com.mochyy.mochymusic.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

internal data class SavedChannel(
    val id: String, val group: String, val email: String, val name: String,
    val handle: String, val avatar: String?, val brand: Boolean, val active: Boolean,
    private val pageId: String?, private val authUser: String,
) {
    fun matches(account: CatalogAccount): Boolean =
        pageId == extractBrandPageId(account.pageId, account.dataSyncId) &&
            authUser == account.authUser?.trim().orEmpty().ifBlank { "0" }
}

// Only public labels leave this object. The entire registry is a SecretPreferences key.
internal object YouTubeSessions {
    val key = stringPreferencesKey("sonoraYouTubeSessions")
    private const val Original = "original"
    private val switching = Mutex()
    @Volatile private var slot = Original
    @Volatile private var library = Original
    fun database(name: String): String = if (library == Original) name else name + "_" + library
    fun usingOwnLibrary(): Boolean = library == slot
    fun scoped(name: String): String = if (slot == Original) name else name + "_" + slot
    fun files(context: Context): File = if (slot == Original) context.filesDir
        else File(context.noBackupFilesDir, "youtube/" + slot).apply { mkdirs() }

    private val fields = listOf(InnerTubeCookieKey, VisitorDataKey, DataSyncIdKey, PageIdKey,
        AuthUserKey, AccountNameKey, AccountEmailKey, AccountChannelHandleKey)
    private val times = listOf(LastFullSyncKey, LastLikeSongSyncKey, LastLibSongSyncKey,
        LastAlbumSyncKey, LastArtistSyncKey, LastPlaylistSyncKey)
    private val state = listOf(SelectedYtmPlaylistsKey, YtHistoryLastSeenKey)
    private val flags = listOf(YtSyncHoldKey, YtSyncSourcesTaggedKey, YtAccountIsPremiumKey)
    private fun registry(p: Preferences) = p[key]?.let { JSONObject(it) } ?: JSONObject()
    private fun JSONObject.rows() = optJSONObject("rows") ?: JSONObject().also { put("rows", it) }
    private fun validSlot(id: String): String {
        require(id == Original || UUID.fromString(id).toString() == id)
        return id
    }
    private fun JSONObject.active() = validSlot(optString("active", Original))
    private fun JSONObject.field(k: Preferences.Key<String>) = optString(k.name, "")
    private fun JSONObject.group() = optString("group", Original)
    private fun JSONObject.page() = extractBrandPageId(field(PageIdKey).ifBlank { null }, field(DataSyncIdKey).ifBlank { null })

    private fun snapshot(p: Preferences, root: JSONObject): JSONObject {
        val row = root.rows().optJSONObject(root.active()) ?: JSONObject().put("group", root.active())
        for (k in fields + state) row.put(k.name, p[k])
        for (k in times) row.put(k.name, p[k])
        for (k in flags) {
            // A temporary hold while another library is open isn't the saved
            // preference for this channel's own library.
            if (k != YtSyncHoldKey || root.active() == library) row.put(k.name, p[k])
        }
        if (row.field(InnerTubeCookieKey).isNotBlank()) root.rows().put(root.active(), row)
        return row
    }

    fun labels(p: Preferences): List<SavedChannel> {
        val root = registry(p)
        snapshot(p, root)
        return root.rows().keys().asSequence().map { id ->
            val row = root.rows().getJSONObject(id)
            SavedChannel(id, row.group(), row.field(AccountEmailKey), row.field(AccountNameKey),
                row.field(AccountChannelHandleKey), row.optString("avatar").ifBlank { null },
                row.page() != null, id == root.active(), row.page(), row.field(AuthUserKey).ifBlank { "0" })
        }.toList()
    }

    suspend fun describe(context: Context, cookie: String, info: AccountInfo) {
        context.dataStore.edit { p ->
            if (p[InnerTubeCookieKey] != cookie || registry(p).has("pending")) return@edit
            val root = registry(p)
            p[AccountNameKey] = info.name.orEmpty()
            info.email?.takeIf { it.isNotBlank() }?.let { p[AccountEmailKey] = it }
            p[AccountChannelHandleKey] = info.channelHandle.orEmpty()
            info.isPremium?.let { p[YtAccountIsPremiumKey] = it }
            val row = snapshot(p, root)
            info.thumbnailUrl?.let { row.put("avatar", it) }
            p[key] = root.toString()
        }
    }

    private fun activate(p: MutablePreferences, root: JSONObject, id: String) {
        val row = root.rows().getJSONObject(validSlot(id))
        check(row.field(InnerTubeCookieKey).isNotBlank())
        for (k in fields + state) {
            if (row.has(k.name)) p[k] = row.getString(k.name) else p.remove(k)
        }
        for (k in times) if (row.has(k.name)) p[k] = row.getLong(k.name) else p.remove(k)
        for (k in flags) if (row.has(k.name)) p[k] = row.getBoolean(k.name) else p.remove(k)
        root.put("active", id)
        root.remove("pending")
        p[key] = root.toString()
    }

    // Room and the playback service stay bound to the open library. Only the
    // channel's session, cursors and pending sync files change on a normal tap.
    private suspend fun stage(context: Context, choose: (JSONObject, JSONObject) -> String) = switching.withLock {
        var target = slot
        val prefs = context.dataStore.edit { p ->
            val root = registry(p)
            check(!root.has("pending"))
            target = choose(root, snapshot(p, root))
            root.put("library", library)
            activate(p, root, target)
            com.mochyy.mochymusic.playback.YouTubePlayReporter.clearSentPlays()
            if (target != library) p[YtSyncHoldKey] = true
        }
        slot = target
        CatalogBackend.applyAccount(prefs)
    }

    suspend fun openOwnLibrary(context: Context) = switching.withLock {
        context.dataStore.edit { p ->
            val root = registry(p)
            check(!root.has("pending") && slot != library && root.active() == slot)
            snapshot(p, root)
            root.put("pending", slot)
            p[key] = root.toString()
        }
        withContext(Dispatchers.Main) { TransferRestore.restartToFinish(context.applicationContext) }
    }

    suspend fun select(context: Context, id: String) = stage(context) { _, _ -> id }

    suspend fun channel(context: Context, account: CatalogAccount) = stage(context) { root, current ->
        upsertChannel(root, current, account)
    }

    // Save the channel without activating it or copying the current library's sync state.
    private fun upsertChannel(root: JSONObject, current: JSONObject, account: CatalogAccount): String {
        val page = extractBrandPageId(account.pageId, account.dataSyncId)
        val auth = account.authUser?.trim()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            ?: current.field(AuthUserKey).ifBlank { "0" }
        val rows = root.rows()
        val id = rows.keys().asSequence().firstOrNull {
            val r = rows.getJSONObject(it)
            r.group() == current.group() && r.page() == page && r.field(AuthUserKey).ifBlank { "0" } == auth
        } ?: UUID.randomUUID().toString()
        val row = rows.optJSONObject(id) ?: JSONObject()
        if (row !== current) {
            row.put("group", current.group())
                .put(InnerTubeCookieKey.name, current.field(InnerTubeCookieKey))
                .put(VisitorDataKey.name, current.field(VisitorDataKey))
                .put(AuthUserKey.name, auth).put(PageIdKey.name, page)
            account.dataSyncId?.takeIf { it.isNotBlank() }?.let { row.put(DataSyncIdKey.name, it) }
        }
        account.thumbnailUrl?.takeIf { it.isNotBlank() }?.let { row.put("avatar", it) }
        account.name.takeIf { it.isNotBlank() }?.let { row.put(AccountNameKey.name, it) }
        account.handle?.takeIf { it.isNotBlank() }?.let { row.put(AccountChannelHandleKey.name, it) }
        account.email?.takeIf { it.isNotBlank() }?.let { row.put(AccountEmailKey.name, it) }
        if (row.field(AccountEmailKey).isBlank()) row.put(AccountEmailKey.name, current.field(AccountEmailKey))
        rows.put(id, row)
        return id
    }

    suspend fun discover(context: Context): List<CatalogAccount> = withContext(Dispatchers.IO) {
        val initial = context.dataStore.data.first()
        val cookie = initial[InnerTubeCookieKey]?.takeIf { it.isNotBlank() } ?: return@withContext emptyList()
        val active = registry(initial).active()
        val auth = initial[AuthUserKey]?.trim().orEmpty().ifBlank { "0" }
        val page = extractBrandPageId(initial[PageIdKey], initial[DataSyncIdKey])
        fun sameLogin(p: Preferences): Boolean =
            p[InnerTubeCookieKey] == cookie && p[AuthUserKey] == initial[AuthUserKey] &&
                p[PageIdKey] == initial[PageIdKey] && p[DataSyncIdKey] == initial[DataSyncIdKey] &&
                registry(p).active() == active && !registry(p).has("pending") &&
                CatalogBackend.cookie == cookie && (CatalogBackend.authUser ?: "0") == auth &&
                CatalogBackend.pageId == page && p[OfflineModeKey] != true

        if (kotlinx.coroutines.withTimeoutOrNull(10_000L) { CatalogBackend.isAvailable.first { it } } != true)
            return@withContext emptyList()
        val loginOwner = owner(initial[DataSyncIdKey])
        val found = linkedMapOf<Pair<String, String?>, CatalogAccount>()
        for (attempt in 0..1) {
            if (attempt > 0) kotlinx.coroutines.delay(850)
            if (!sameLogin(context.dataStore.data.first())) {
                if (attempt == 0) continue
                return@withContext emptyList()
            }
            val result = kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                CatalogBackend.accounts().getOrNull()
            }.orEmpty()
            for (candidate in result) {
                val user = candidate.authUser?.trim()?.takeIf { it.isNotBlank() } ?: auth
                if (user != auth || !user.all(Char::isDigit)) continue
                val brand = extractBrandPageId(candidate.pageId, candidate.dataSyncId)
                val candidateOwner = owner(candidate.dataSyncId)
                if (loginOwner != null && candidateOwner != null && candidateOwner != loginOwner) continue
                val identity = user to brand
                if (candidate.selected || found[identity]?.selected != true)
                    found[identity] = candidate.copy(authUser = user, pageId = brand)
            }
            if (found.keys.any { it.first == auth && it.second != null } &&
                found.containsKey(auth to null)) break
        }
        if (found.isEmpty()) return@withContext emptyList()
        var accepted = false
        context.dataStore.edit { p ->
            if (!sameLogin(p)) return@edit
            val root = registry(p)
            val current = snapshot(p, root)
            for (channel in found.values) {
                val id = upsertChannel(root, current, channel)
                if (id == active) {
                    for (field in listOf(AccountNameKey, AccountChannelHandleKey, AccountEmailKey)) {
                        current.field(field).takeIf { it.isNotBlank() }?.let { p[field] = it }
                    }
                }
            }
            p[key] = root.toString()
            accepted = true
        }
        if (accepted) found.values.toList() else emptyList()
    }

    // Only a compound sync ID establishes the owner. A page ID alone can be
    // shared by managers signed in with different Google accounts.
    private fun owner(sync: String?): String? =
        sync?.substringAfter("||", "")?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

    suspend fun add(context: Context, cookie: String, visitor: String?, sync: String?, page: String?, auth: String?) =
        stage(context) { root, _ ->
            val rows = root.rows()
            val ids = rows.keys().asSequence().toList()
            val ownerId = owner(sync)
            val existingGroup = ownerId?.let { ownerKey ->
                ids.firstOrNull { owner(rows.getJSONObject(it).field(DataSyncIdKey)) == ownerKey }
                    ?.let { rows.getJSONObject(it).group() }
            }
            val id = ids.firstOrNull {
                val r = rows.getJSONObject(it)
                r.page() == page && (
                    (existingGroup != null && r.group() == existingGroup) ||
                    (!sync.isNullOrBlank() && r.field(DataSyncIdKey) == sync && (page == null || ownerId != null)) ||
                    (r.field(InnerTubeCookieKey) == cookie && r.field(AuthUserKey).ifBlank { "0" } == (auth ?: "0"))
                )
            } ?: UUID.randomUUID().toString()
            val row = rows.optJSONObject(id) ?: JSONObject().put("group", existingGroup ?: id)
            row.put(InnerTubeCookieKey.name, cookie).put(VisitorDataKey.name, visitor)
                .put(DataSyncIdKey.name, sync).put(PageIdKey.name, page).put(AuthUserKey.name, auth)
            rows.put(id, row)
            id
        }

    suspend fun remove(context: Context, group: String) {
        context.dataStore.edit { p ->
            val root = registry(p)
            val rows = root.rows()
            check(!root.has("pending") && rows.optJSONObject(root.active())?.group() != group)
            rows.keys().asSequence().toList().filter { rows.getJSONObject(it).group() == group }.forEach { rows.remove(it) }
            p[key] = root.toString()
        }
    }

    fun signOut(p: MutablePreferences) {
        val root = registry(p)
        val rows = root.rows()
        val group = rows.optJSONObject(root.active())?.group() ?: root.active()
        rows.keys().asSequence().toList().filter { rows.getJSONObject(it).group() == group }.forEach { rows.remove(it) }
        root.remove("pending")
        p[key] = root.toString()
    }

    // Called before Hilt opens Room. A single DataStore transaction commits the identity and cursors.
    suspend fun start(context: Context) {
        val root = registry(context.dataStore.data.first())
        slot = root.active()
        library = validSlot(root.optString("library", slot))
        if (!root.has("pending")) return
        val target = validSlot(root.getString("pending"))
        context.dataStore.edit { p ->
            val data = registry(p)
            data.put("library", target)
            activate(p, data, target)
        }
        slot = target
        library = target
    }
}
