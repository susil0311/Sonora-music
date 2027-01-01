package com.mochyy.mochymusic.importer

import com.mochyy.mochymusic.module.catalog.CatalogAccount
import kotlinx.serialization.json.*

internal object YouTubeChannelParser {
    private fun JsonElement?.value(): String? =
        (this as? JsonPrimitive)?.contentOrNull?.trim()?.takeUnless { it.isBlank() || it == "null" }

    private fun JsonObject.label(key: String): String? {
        val label = this[key] as? JsonObject ?: return null
        return label["simpleText"].value() ?: (label["runs"] as? JsonArray)
            ?.joinToString("") { ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull.orEmpty() }
            ?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun JsonElement.find(key: String): String? = when (this) {
        is JsonObject -> get(key).value() ?: values.firstNotNullOfOrNull { it.find(key) }
        is JsonArray -> firstNotNullOfOrNull { it.find(key) }
        else -> null
    }

    // A switcher can include several Google sign-ins. Never combine their sections.
    fun parse(body: String, auth: String, currentPage: String?): List<CatalogAccount> {
        val root = Json.parseToJsonElement(body.trimStart().removePrefix(")]}'").trimStart())
        val sections = mutableListOf<MutableList<CatalogAccount>>()
        val flat = mutableListOf<CatalogAccount>()
        fun visit(node: JsonElement, group: MutableList<CatalogAccount>, depth: Int) {
            if (depth > 48) return
            when (node) {
                is JsonArray -> node.forEach { visit(it, group, depth + 1) }
                is JsonObject -> node.entries.forEach { (key, child) ->
                    when {
                        key == "accountItemSectionRenderer" -> {
                            val section = mutableListOf<CatalogAccount>()
                            sections.add(section)
                            visit(child, section, depth + 1)
                        }
                        key == "accountItem" && child is JsonObject ->
                            channel(child, auth)?.let { group.add(it) }
                        else -> visit(child, group, depth + 1)
                    }
                }
                else -> Unit
            }
        }
        visit(root, flat, 0)
        if (flat.isNotEmpty()) sections.add(flat)
        val groups = sections.filter { it.isNotEmpty() }
        val chosen = groups.singleOrNull { rows -> rows.any { it.selected && it.pageId == currentPage } }
            ?: groups.singleOrNull()?.takeIf { rows -> rows.none { it.selected } }
            ?: return emptyList()
        if (chosen.count { it.pageId == null } > 1) return emptyList()
        return chosen.sortedByDescending { it.selected }.distinctBy { it.pageId }
    }

    private fun channel(item: JsonObject, auth: String): CatalogAccount? {
        val name = item.label("accountName") ?: return null
        val user = item.find("authUser") ?: item.find("sessionIndex")
        if (user != null && user != auth) return null
        val page = item.find("pageId")
        val raw = item.find("datasyncIdToken")
        if (page == null && raw == null) return null
        // A switcher token is not the login's DATASYNC_ID. Only an explicit
        // pageId identifies a delegated channel in this response.
        val sync = if (page != null) raw else raw?.let { token ->
            token.substringAfter("||").ifBlank { token.substringBefore("||") }.trim().takeIf { it.isNotEmpty() }
        }
        if (page == null && (sync == null || "||" in sync)) return null
        val photos = (item["accountPhoto"] as? JsonObject)?.get("thumbnails") as? JsonArray
        val avatar = photos?.filterIsInstance<JsonObject>()?.lastOrNull()?.get("url").value()
        return CatalogAccount(
            name = name, handle = item.label("channelHandle") ?: item.label("accountByline")?.takeIf { it.startsWith("@") },
            thumbnailUrl = avatar?.takeIf { it.startsWith("https://") },
            selected = item["isSelected"].value() == "true",
            authUser = auth, pageId = page, dataSyncId = sync,
        )
    }
}

// Only a compound sync ID establishes the owner. A page ID alone can be
// shared by managers signed in with different Google accounts.
internal fun channelOwner(sync: String?): String? =
    sync?.substringAfter("||", "")?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

internal suspend fun discoverChannels(
    auth: String,
    loginOwner: String?,
    provider: suspend () -> List<CatalogAccount>,
    fallback: suspend (web: Boolean) -> List<CatalogAccount>,
): List<CatalogAccount> {
    val found = linkedMapOf<String?, CatalogAccount>()
    fun merge(rows: List<CatalogAccount>) {
        for (row in rows) {
            val user = row.authUser?.trim()?.takeIf { it.isNotEmpty() } ?: auth
            if (user != auth || !user.all(Char::isDigit)) continue
            val owner = channelOwner(row.dataSyncId)
            if (loginOwner != null && owner != null && loginOwner != owner) continue
            val page = com.mochyy.mochymusic.module.catalog.extractBrandPageId(row.pageId, row.dataSyncId)
            if (page !in found || (row.selected && found[page]?.selected != true)) {
                found[page] = row.copy(authUser = user, pageId = page)
            }
        }
    }
    merge(provider())
    for (web in listOf(false, true)) {
        if (null in found && found.size > 1) break
        merge(fallback(web))
    }
    return found.values.toList()
}
