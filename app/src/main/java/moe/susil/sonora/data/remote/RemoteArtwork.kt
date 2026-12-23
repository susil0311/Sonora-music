package moe.susil.sonora.data.remote

import java.net.URLDecoder
import java.util.Locale

/**
 * Picks a track's cover from the pictures filed beside it. Shared by every
 * remote file library (WebDAV, SMB): `cover.*` and friends win over a stray
 * `IMG_1234.jpg`, because a folder a download manager drops is full of
 * exactly those; with nothing filed, there is no cover rather than a wrong
 * one.
 *
 * Grouping by directory is the caller's job — only it knows what a
 * "directory" is on its protocol.
 */
object RemoteArtwork {

    fun pick(siblingUrls: List<String>): String? {
        var best: String? = null
        var bestRank = Int.MAX_VALUE
        var bestStem = ""
        for (url in siblingUrls) {
            val name = stem(url)
            val rank = preferredStems.indexOfFirst { name.startsWith(it) }
                .takeIf { it >= 0 } ?: Int.MAX_VALUE
            if (best == null || rank < bestRank || (rank == bestRank && name < bestStem)) {
                best = url
                bestRank = rank
                bestStem = name
            }
        }
        return best
    }

    private val preferredStems = listOf("cover", "folder", "front", "albumart", "album", "artwork")

    private fun stem(fileUrl: String): String = runCatching {
        URLDecoder.decode(fileUrl.trimEnd('/').substringAfterLast('/'), "UTF-8")
    }.getOrDefault(fileUrl.trimEnd('/').substringAfterLast('/'))
        .substringBeforeLast('.')
        .lowercase(Locale.ROOT)
}
