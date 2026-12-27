package moe.susil.sonora.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import moe.susil.sonora.data.model.ArtistRef
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

internal enum class MusicLanguage(val label: String, val nativeLabel: String = label) {
    TAMIL("Tamil", "தமிழ்"), ENGLISH("English"), HINDI("Hindi", "हिन्दी"),
    MALAYALAM("Malayalam", "മലയാളം"), TELUGU("Telugu", "తెలుగు"),
    KANNADA("Kannada", "ಕನ್ನಡ"), PUNJABI("Punjabi", "ਪੰਜਾਬੀ"), BENGALI("Bengali", "বাংলা"),
    KOREAN("Korean", "한국어"), JAPANESE("Japanese", "日本語"), SPANISH("Spanish", "Español"),
    MARATHI("Marathi", "मराठी"), GUJARATI("Gujarati", "ગુજરાતી"),
    ODIA("Odia", "ଓଡ଼ିଆ"), URDU("Urdu", "اردو"), FRENCH("French", "Français"),
    ARABIC("Arabic", "العربية"), PORTUGUESE("Portuguese", "Português"),
    GERMAN("German", "Deutsch"), OTHER("Other");
}

internal data class FavouriteArtist(val id: String, val name: String, val artwork: String? = null) {
    fun ref() = ArtistRef(name, id)
}

internal data class MusicTaste(
    val languages: Set<MusicLanguage> = emptySet(),
    val artists: List<FavouriteArtist> = emptyList(),
) {
    val isEmpty get() = languages.isEmpty() && artists.isEmpty()
    val canSeed get() = artists.isNotEmpty() || languages.any { it != MusicLanguage.OTHER }
    // The Top Picks cache is shared with existing listeners. Include the ordered artist
    // ids and language selections to invalidate it when taste changes.
    val cacheKey: String get() = languages.sortedBy { it.ordinal }.joinToString(",") { it.name } +
        ":" + artists.joinToString(",") { it.id }
}

internal object MusicTastePreferences {
    const val MAX_ARTISTS = 20
    private lateinit var prefs: SharedPreferences
    private val mutable = MutableStateFlow(MusicTaste())
    val state = mutable.asStateFlow()

    @Synchronized fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("music_taste", Context.MODE_PRIVATE)
        mutable.value = decode(prefs.getString("taste", null))
    }

    @Synchronized fun toggle(language: MusicLanguage) {
        val current = mutable.value
        val next = if (language in current.languages) current.languages - language else current.languages + language
        save(current.copy(languages = next))
    }

    @Synchronized fun toggle(artist: FavouriteArtist) {
        val current = mutable.value
        val next = if (current.artists.any { it.id == artist.id }) current.artists.filterNot { it.id == artist.id }
        else if (current.artists.size < MAX_ARTISTS && valid(artist)) current.artists + artist
        else return
        save(current.copy(artists = next))
    }

    @Synchronized fun clear() = save(MusicTaste())

    private fun save(taste: MusicTaste) {
        prefs.edit().putString("taste", encode(taste)).apply()
        mutable.value = taste
    }

    private val channelId = Regex("UC[A-Za-z0-9_-]{10,62}")

    internal fun valid(artist: FavouriteArtist) =
        artist.id.matches(channelId) &&
            artist.name.isNotBlank() && artist.name.length <= 180

    internal fun encode(taste: MusicTaste): String = JSONObject()
        .put("languages", JSONArray(taste.languages.sortedBy { it.ordinal }.map { it.name }))
        .put("artists", JSONArray(taste.artists.map { artist ->
            JSONObject().put("id", artist.id).put("name", artist.name)
                .put("artwork", artist.artwork?.takeIf { it.startsWith("https://") && it.length <= 2048 })
        })).toString()

    internal fun decode(raw: String?): MusicTaste {
        if (raw.isNullOrBlank() || raw.length > 100_000) return MusicTaste()
        return runCatching {
            val json = JSONObject(raw)
            val languages = json.optJSONArray("languages") ?: JSONArray()
            val artists = json.optJSONArray("artists") ?: JSONArray()
            MusicTaste(
                languages = (0 until minOf(languages.length(), MusicLanguage.entries.size))
                    .mapNotNull { i -> MusicLanguage.entries.find { it.name == languages.optString(i) } }.toSet(),
                artists = (0 until minOf(artists.length(), MAX_ARTISTS)).mapNotNull { i ->
                    val a = artists.optJSONObject(i) ?: return@mapNotNull null
                    FavouriteArtist(a.optString("id"), a.optString("name"),
                        a.optString("artwork").takeIf { it.startsWith("https://") && it.length <= 2048 })
                        .takeIf(::valid)
                }.distinctBy { it.id },
            )
        }.getOrDefault(MusicTaste())
    }

    fun affinityFor(song: moe.susil.sonora.data.model.Song): Double {
        val favourites = state.value.artists
        if (favourites.isEmpty()) return 0.0
        val ids = song.artists.mapNotNull { it.browseId } + listOfNotNull(song.artistId)
        val names = song.artists.map { it.name.lowercase(Locale.ROOT).trim() } +
            song.artist.split('•', ',', '&').map { it.lowercase(Locale.ROOT).trim() }
        return if (favourites.any { it.id in ids || it.name.lowercase(Locale.ROOT).trim() in names }) 1.5 else 0.0
    }
}
