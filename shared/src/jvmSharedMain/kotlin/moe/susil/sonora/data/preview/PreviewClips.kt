package moe.susil.sonora.data.preview

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.susil.sonora.data.DebugLog as Log
import moe.susil.sonora.data.Http
import moe.susil.sonora.data.canvas.CanvasArtwork
import moe.susil.sonora.data.lyrics.LyricsTranslation
import okhttp3.Request
import java.io.File

/**
 * Pre-fetches Preview's upcoming Canvas MP4s and iTunes 30s audio clips to disk
 * so opening or swiping Preview starts instantaneously.
 */
object PreviewClips {
    private const val TAG = "PreviewClips"
    private const val LIMIT_BYTES = 60L * 1024 * 1024

    private val dir: File? get() = LyricsTranslation.cacheDir?.let { File(it, "preview") }

    suspend fun prepare(key: String, video: CanvasArtwork): CanvasArtwork? = withContext(Dispatchers.IO) {
        val root = dir ?: return@withContext null
        // Direct MP4 clips (Spotify Canvas, Apple motion, etc.) cache straight to disk.
        if (video.url.contains(".m3u8", ignoreCase = true) || video.url.startsWith("file:")) return@withContext video
        // A provider or rendition change must not reuse a different clip
        // cached under the same song ID.
        val rendition = java.security.MessageDigest.getInstance("SHA-256")
            .digest(video.url.toByteArray(Charsets.UTF_8))
            .take(8).joinToString("") { "%02x".format(it) }
        val file = File(root, "${safeKey(key)}-${video.source.name.lowercase()}-$rendition.mp4")
        runCatching {
            if (!file.exists()) {
                val bytes = download(video.url) ?: return@runCatching null
                root.mkdirs()
                val part = File(root, "${file.name}.part")
                part.writeBytes(bytes)
                if (!part.renameTo(file)) {
                    file.writeBytes(bytes)
                    part.delete()
                }
                trim(root)
            } else {
                file.setLastModified(System.currentTimeMillis())
            }
            video.copy(url = "file://${file.absolutePath}", fallbackUrl = video.url)
        }.onFailure { Log.w(TAG, "couldn't prefetch video $key: ${it.message}") }.getOrNull()
    }

    suspend fun prepareAudio(key: String, url: String): String? = withContext(Dispatchers.IO) {
        val root = dir ?: return@withContext null
        if (url.startsWith("file:")) return@withContext url
        val file = File(root, "${safeKey(key)}.m4a")
        runCatching {
            if (!file.exists()) {
                val bytes = download(url) ?: return@runCatching null
                root.mkdirs()
                val part = File(root, "${file.name}.part")
                part.writeBytes(bytes)
                if (!part.renameTo(file)) {
                    file.writeBytes(bytes)
                    part.delete()
                }
                trim(root)
            } else {
                file.setLastModified(System.currentTimeMillis())
            }
            "file://${file.absolutePath}"
        }.onFailure { Log.w(TAG, "couldn't prefetch audio $key: ${it.message}") }.getOrNull()
    }

    fun clear() {
        dir?.let { runCatching { it.deleteRecursively() } }
    }

    private fun download(url: String): ByteArray? = runCatching {
        Http.transportClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) return@use null
            response.body.bytes().takeIf { it.isNotEmpty() }
        }
    }.getOrNull()

    private fun safeKey(raw: String): String =
        raw.map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }.joinToString("")

    private fun trim(root: File) {
        val files = root.listFiles { f -> f.isFile && (f.name.endsWith(".mp4") || f.name.endsWith(".m4a")) }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        var kept = 0L
        files.forEach { file ->
            kept += file.length()
            if (kept > LIMIT_BYTES) runCatching { file.delete() }
        }
    }
}
