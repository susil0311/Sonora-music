package com.mochyy.mochymusic.importer

import android.content.Context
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
)

// Only public labels leave this object. The entire registry is a SecretPreferences key.
internal object YouTubeSessions {
    val key = stringPreferencesKey("sonoraYouTubeSessions")
    private const val Original = "original"
    @Volatile private var slot = Original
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
        for (k in flags) row.put(k.name, p[k])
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
                row.page() != null, id == root.active())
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

    // Stage only the target. Old requests and database writes finish under the old identity.
    private suspend fun stage(context: Context, choose: (JSONObject, JSONObject) -> String) {
        context.dataStore.edit { p ->
            val root = registry(p)
            check(!root.has("pending"))
            val current = snapshot(p, root)
            val id = choose(root, current)
            check(root.rows().getJSONObject(id).field(InnerTubeCookieKey).isNotBlank())
            root.put("pending", id)
            p[key] = root.toString()
        }
        withContext(Dispatchers.Main) { TransferRestore.restartToFinish(context.applicationContext) }
    }

    suspend fun select(context: Context, id: String) = stage(context) { _, _ -> id }

    suspend fun channel(context: Context, account: CatalogAccount) = stage(context) { root, current ->
        val page = extractBrandPageId(account.pageId, account.dataSyncId)
        val auth = account.authUser?.trim()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) } ?: "0"
        val rows = root.rows()
        val id = rows.keys().asSequence().firstOrNull {
            val r = rows.getJSONObject(it)
            r.group() == current.group() && r.page() == page && r.field(AuthUserKey).ifBlank { "0" } == auth
        } ?: UUID.randomUUID().toString()
        val row = rows.optJSONObject(id) ?: JSONObject()
        row.put("group", current.group()).put("avatar", account.thumbnailUrl)
            .put(InnerTubeCookieKey.name, current.field(InnerTubeCookieKey))
            .put(VisitorDataKey.name, current.field(VisitorDataKey))
            .put(AuthUserKey.name, auth).put(PageIdKey.name, page).put(DataSyncIdKey.name, account.dataSyncId)
            .put(AccountNameKey.name, account.name).put(AccountEmailKey.name, account.email ?: current.field(AccountEmailKey))
            .put(AccountChannelHandleKey.name, account.handle)
        rows.put(id, row)
        id
    }

    suspend fun add(context: Context, cookie: String, visitor: String?, sync: String?, page: String?, auth: String?) =
        stage(context) { root, _ ->
            val rows = root.rows()
            val id = rows.keys().asSequence().firstOrNull {
                val r = rows.getJSONObject(it)
                !sync.isNullOrBlank() && r.field(DataSyncIdKey) == sync && r.page() == page
            } ?: UUID.randomUUID().toString()
            val row = rows.optJSONObject(id) ?: JSONObject().put("group", id)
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
        if (!root.has("pending")) return
        context.dataStore.edit { p ->
            val data = registry(p)
            val id = validSlot(data.getString("pending"))
            val row = data.rows().getJSONObject(id)
            for (k in fields + state) {
                if (row.has(k.name)) p[k] = row.getString(k.name) else p.remove(k)
            }
            for (k in times) if (row.has(k.name)) p[k] = row.getLong(k.name) else p.remove(k)
            for (k in flags) if (row.has(k.name)) p[k] = row.getBoolean(k.name) else p.remove(k)
            data.put("active", id)
            data.remove("pending")
            p[key] = data.toString()
        }
        slot = root.getString("pending")
    }
}
