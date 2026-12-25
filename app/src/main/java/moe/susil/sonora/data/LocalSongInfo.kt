package moe.susil.sonora.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import moe.susil.sonora.data.model.Song
import java.io.File

/**
 * Song info for downloaded and local files, read via Android's MediaMetadataRetriever.
 */
internal object LocalSongInfo {

    private val NUMERIC_GENRE = Regex("\\(\\d+\\)")
    private val COMPACT_DATE = Regex("^(\\d{4})(\\d{2})(\\d{2})")

    fun install(context: Context) {
        val app = context.applicationContext
        SongInfoRepository.localFiles = { song -> read(app, song) }
    }

    private fun read(context: Context, song: Song): LocalFileInfo? {
        val uri = (song.localUri ?: song.videoId.takeIf { it.startsWith("content:") || it.startsWith("file:") })
            ?.let(Uri::parse) ?: return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            fun key(k: Int) = retriever.extractMetadata(k)?.trim()?.takeIf { it.isNotEmpty() }
            val size = runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
            }.getOrNull()?.takeIf { it > 0 }
                ?: if (uri.scheme == "file") uri.path?.let { File(it).takeIf(File::exists)?.length() } else null
            LocalFileInfo(
                album = key(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                date = date(key(MediaMetadataRetriever.METADATA_KEY_DATE)) ?: key(MediaMetadataRetriever.METADATA_KEY_YEAR),
                genre = key(MediaMetadataRetriever.METADATA_KEY_GENRE)?.takeUnless { it.matches(NUMERIC_GENRE) },
                codec = codec(key(MediaMetadataRetriever.METADATA_KEY_MIMETYPE), uri),
                bitsPerSample = if (Build.VERSION.SDK_INT >= 31) key(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.toIntOrNull() else null,
                sampleRateHz = if (Build.VERSION.SDK_INT >= 31) key(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() else null,
                bitrateKbps = key(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let { (it / 1000).toInt() },
                durationMs = key(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull(),
                sizeBytes = size,
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun date(raw: String?): String? {
        val m = COMPACT_DATE.find(raw ?: return null) ?: return null
        val (y, mo, d) = m.destructured
        return if (y == "1904" || y == "0000") null else "$y-$mo-$d"
    }

    private fun codec(mime: String?, uri: Uri): String? = when (mime?.lowercase()) {
        "audio/flac", "audio/x-flac" -> "FLAC"
        "audio/mpeg" -> "MP3"
        "audio/mp4", "audio/x-m4a", "audio/mp4a-latm", "audio/aac" -> "AAC"
        "audio/ogg", "application/ogg" -> "Ogg"
        "audio/opus" -> "Opus"
        "audio/wav", "audio/x-wav" -> "WAV"
        else -> uri.lastPathSegment?.substringAfterLast('.', "")?.takeIf { it.length in 2..4 }?.uppercase()
    }
}
