package moe.susil.sonora.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import moe.susil.sonora.auth.AuthStore
import moe.susil.sonora.data.model.HomeShelf
import moe.susil.sonora.data.model.Song
import java.util.Locale

/** Local recommendation controls. These never modify library likes or explicit queues. */
object RecommendationPreferences {
    data class Rules(val songs: Map<String, String> = emptyMap(), val artists: Set<String> = emptySet()) {
        private val names = artists.map(::normalize).toSet()
        val count: Int get() = songs.size + artists.size
        fun artistBlocked(name: String): Boolean = normalize(name) in names
        fun allows(song: Song): Boolean = song.videoId !in songs &&
            !artistBlocked(song.artist) && song.artists.none { artistBlocked(it.name) } &&
            credits(song.artist).none(::artistBlocked)
        fun filterShelves(shelves: List<HomeShelf>): List<HomeShelf> = shelves.mapNotNull { shelf ->
            val items = shelf.items.filter { item ->
                (item.videoId?.let { it !in songs } != false) && !artistBlocked(item.title) &&
                    !artistBlocked(item.subtitle) && credits(item.subtitle).none(::artistBlocked)
            }
            shelf.copy(items = items).takeIf { items.isNotEmpty() }
        }
    }

    val rules = MutableStateFlow(Rules())
    private lateinit var prefs: SharedPreferences
    private var scope = "guest"

    fun init(context: Context, auth: AuthStore) {
        prefs = context.getSharedPreferences("recommendation_exclusions", Context.MODE_PRIVATE)
        select(auth.activeAccountId, auth.activeProfileId)
    }

    @Synchronized fun select(account: String?, profile: String?) {
        if (!::prefs.isInitialized) return
        scope = android.net.Uri.encode("${account?.takeIf { it.isNotBlank() } ?: "guest"}:${profile.orEmpty()}")
        val songs = prefs.getStringSet("$scope:songs", emptySet()).orEmpty()
            .mapNotNull { entry -> entry.indexOf(SEPARATOR).takeIf { it >= 0 }
                ?.let { entry.substring(0, it) to entry.substring(it + 1) } }.toMap()
        rules.value = Rules(songs, prefs.getStringSet("$scope:artists", emptySet()).orEmpty().toSet())
    }

    fun leadArtist(song: Song): String = song.artists.firstOrNull()?.name
        ?: song.artist.substringBefore(" • ").trim()

    @Synchronized fun toggleSong(song: Song) {
        val current = rules.value
        val next = current.songs.toMutableMap()
        if (next.remove(song.videoId) == null) next[song.videoId] = song.title
        save(current.copy(songs = next.toMap()))
    }

    @Synchronized fun toggleArtist(name: String) {
        if (name.isBlank()) return
        val current = rules.value
        val existing = current.artists.firstOrNull { normalize(it) == normalize(name) }
        save(current.copy(artists = if (existing != null) current.artists - existing else current.artists + name))
    }

    @Synchronized fun removeSong(id: String) = save(rules.value.copy(songs = rules.value.songs - id))
    @Synchronized fun clear() = save(Rules())

    private fun save(next: Rules) {
        if (!::prefs.isInitialized) return
        prefs.edit()
            .putStringSet("$scope:songs", next.songs.map { (id, title) -> "$id$SEPARATOR$title" }.toSet())
            .putStringSet("$scope:artists", next.artists)
            .apply()
        rules.value = next
    }

    private const val SEPARATOR = '\u001f'
    private fun normalize(text: String) = text.trim().lowercase(Locale.ROOT)
    private fun credits(text: String) = text.split(Regex("""\s*•\s*|,\s+|\s+&\s+""")).map(String::trim)
}
