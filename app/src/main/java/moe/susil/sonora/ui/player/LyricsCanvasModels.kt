package moe.susil.sonora.ui.player

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.sources.SourceRegistry
import moe.susil.sonora.ui.canvas.PlaylistColorMode
import moe.susil.sonora.ui.canvas.PlaylistPosterConfig
import moe.susil.sonora.ui.canvas.PlaylistPosterStyle
import moe.susil.sonora.ui.canvas.PosterExportFormat

@Serializable
enum class LyricsCardStyle {
    AMBIENT,
    EDITORIAL,
    LIQUID_GLASS,
    LINER_NOTES;

    fun toPosterStyle(): PlaylistPosterStyle = when (this) {
        AMBIENT -> PlaylistPosterStyle.CINEMATIC
        EDITORIAL -> PlaylistPosterStyle.MINIMAL
        LIQUID_GLASS -> PlaylistPosterStyle.LIQUID_GLASS
        LINER_NOTES -> PlaylistPosterStyle.RETRO_VINYL
    }
}

@Serializable
enum class LyricsCardRatio(
    val width: Int,
    val fixedHeight: Int?,
    val label: String,
) {
    FIT(width = 1080, fixedHeight = null, label = "Fit"),
    SQUARE(width = 1080, fixedHeight = 1080, label = "1:1"),
    PORTRAIT(width = 1080, fixedHeight = 1350, label = "4:5"),
    STORY(width = 1080, fixedHeight = 1920, label = "9:16");

    val isFullFrame: Boolean
        get() = fixedHeight != null

    val aspectRatioOrNull: Float?
        get() = fixedHeight?.let { width.toFloat() / it.toFloat() }
}

@Serializable
enum class LyricsTextAlignment {
    LEFT,
    CENTERED,
}

@Serializable
data class LyricsCardVisibility(
    val showArtwork: Boolean = true,
    val showArtist: Boolean = true,
    val showAlbum: Boolean = false,
    val showTranslation: Boolean = true,
    val showQuoteMark: Boolean = false,
    val showSonoraLogo: Boolean = true,
    val showTagline: Boolean = false,
    val showQrCode: Boolean = false,
)

@Serializable
data class LyricsCardConfig(
    val style: LyricsCardStyle = LyricsCardStyle.AMBIENT,
    val ratio: LyricsCardRatio = LyricsCardRatio.STORY,
    val colorMode: PlaylistColorMode = PlaylistColorMode.ARTWORK,
    val customColorArgb: Int = PlaylistPosterConfig.DEFAULT_CUSTOM_COLOR_ARGB,
    val alignment: LyricsTextAlignment = LyricsTextAlignment.LEFT,
    val visibility: LyricsCardVisibility = LyricsCardVisibility(),
    val exportFormat: PosterExportFormat = PosterExportFormat.PNG,
) {
    fun validated(): LyricsCardConfig = copy(
        customColorArgb = customColorArgb or (0xFF shl 24),
    )

    fun toJson(): String = CONFIG_JSON.encodeToString(serializer(), validated())

    companion object {
        private val CONFIG_JSON = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            encodeDefaults = true
        }

        fun fromJson(raw: String?, fallbackLogoVisible: Boolean = true): LyricsCardConfig {
            if (raw.isNullOrBlank()) {
                return LyricsCardConfig(
                    visibility = LyricsCardVisibility(showSonoraLogo = fallbackLogoVisible),
                )
            }
            return runCatching {
                CONFIG_JSON.decodeFromString(serializer(), raw).validated()
            }.getOrDefault(
                LyricsCardConfig(
                    visibility = LyricsCardVisibility(showSonoraLogo = fallbackLogoVisible),
                ),
            )
        }
    }
}

object ShareableTrackLinkResolver {
    private val YOUTUBE_ID = Regex("[A-Za-z0-9_-]{11}")

    /**
     * Resolves an externally shareable YouTube Music URL for QR code embedding,
     * returning null for local files and non-catalog synthetic source keys.
     */
    fun resolve(song: Song): String? {
        val raw = song.videoId.trim()
        if (!raw.matches(YOUTUBE_ID)) return null
        if (raw.startsWith("content://", ignoreCase = true) ||
            raw.startsWith("file://", ignoreCase = true)
        ) {
            return null
        }
        if (SourceRegistry.parseTrackKey(raw) != null) return null
        return "https://music.youtube.com/watch?v=$raw"
    }
}
