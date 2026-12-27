package moe.susil.sonora.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The pictures behind the artists in the "Open artist" picker.
 *
 * [moe.susil.sonora.data.model.Song.artists] carries names and channels but
 * no pictures, so the picker asks each artist's own page for its header image
 * the first time that artist is offered. The page is already the one the row
 * opens, so the face on the row is the face the page shows.
 *
 * Small and process-wide: an artist seen in one menu is not looked up again in
 * the next. A page that answers without a picture is remembered as such; a page
 * that fails is not, so a later menu can try again.
 */
object ArtistPortraits {
    private const val CACHE_SIZE = 192
    private val permits = Semaphore(4)
    private val locks = Array(64) { Mutex() }

    private val cache = object : LinkedHashMap<String, String?>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String?>): Boolean =
            size > CACHE_SIZE
    }

    /** The portrait already known for [browseId], or null for a miss. */
    fun cached(browseId: String): String? = synchronized(cache) { cache[browseId] }

    /**
     * The artist page's own header image for [browseId], looked up once.
     *
     * Returns null when the page has no image, the lookup fails, or it is
     * already known to have none. Never throws: the picker draws a placeholder
     * while this is missing.
     */
    suspend fun load(browseId: String): String? {
        if (browseId.isBlank()) return null
        // Fixed stripes bound lock storage even during long discovery sessions.
        return locks[browseId.hashCode() and 63].withLock {
            synchronized(cache) {
                if (cache.containsKey(browseId)) return@withLock cache[browseId]
            }
            val page = permits.withPermit {
                withTimeoutOrNull(4500L) { YtMusicRepository.artistLanding(browseId).getOrNull() }
            } ?: return@withLock null
            val url = page.thumbnailUrl?.takeIf { it.startsWith("https://") }
            synchronized(cache) { cache[browseId] = url }
            url
        }
    }
}
