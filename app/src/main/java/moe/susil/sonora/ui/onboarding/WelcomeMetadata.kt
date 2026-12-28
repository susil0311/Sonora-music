package moe.susil.sonora.ui.onboarding

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import moe.susil.sonora.data.Http
import moe.susil.sonora.data.YtMusicRepository
import moe.susil.sonora.data.model.Song
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal const val WELCOME_ART = "https://i.ytimg.com/vi/$ONBOARDING_WELCOME_VIDEO_ID/hqdefault.jpg"

// Only this fixed public recording is shared between setup and the Home dial.
internal object WelcomeMetadata {
    private val lock = Mutex()
    private var cached: Song? = null

    suspend fun resolve(): Song? = lock.withLock {
        cached?.let { return@withLock it }
        val track = withTimeoutOrNull(1_200L) {
            try {
                YtMusicRepository.trackLinks(ONBOARDING_WELCOME_VIDEO_ID).getOrNull()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }?.takeIf { it.videoId == ONBOARDING_WELCOME_VIDEO_ID }
        val alternate = if (track == null || track.title.isBlank() || track.artist.isBlank()) {
            publicDetails()
        } else null
        mergeWelcomeMetadata(track, alternate)?.also {
            if (it.artist.isNotBlank()) cached = it
        }
    }

    // Metadata only. No session headers or playback requests.
    private suspend fun publicDetails(): Song? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://www.youtube.com/oembed?format=json&url=https%3A%2F%2Fwww.youtube.com%2Fwatch%3Fv%3D$ONBOARDING_WELCOME_VIDEO_ID")
                .build()
            val call = Http.transportClient.newCall(request)
            call.timeout().timeout(1_100L, TimeUnit.MILLISECONDS)
            call.execute().use { response ->
                if (!response.isSuccessful) return@use null
                val data = JSONObject(response.body?.string() ?: return@use null)
                Song(
                    videoId = ONBOARDING_WELCOME_VIDEO_ID,
                    title = data.optString("title"),
                    artist = data.optString("author_name").removeSuffix(" - Topic"),
                    thumbnailUrl = data.optString("thumbnail_url"),
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
}

internal fun mergeWelcomeMetadata(primary: Song?, fallback: Song?): Song? {
    val track = primary?.takeIf { it.videoId == ONBOARDING_WELCOME_VIDEO_ID }
    val alternate = fallback?.takeIf { it.videoId == ONBOARDING_WELCOME_VIDEO_ID }
    val base = track ?: alternate ?: return null
    val title = base.title.ifBlank { alternate?.title.orEmpty() }
    if (title.isBlank()) return null
    return base.copy(
        title = title,
        artist = base.artist.ifBlank { alternate?.artist.orEmpty() },
        thumbnailUrl = base.thumbnailUrl?.takeIf { it.isNotBlank() }
            ?: alternate?.thumbnailUrl?.takeIf { it.isNotBlank() } ?: WELCOME_ART,
    )
}
