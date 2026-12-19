package moe.susil.sonora.ui.canvas

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

internal object PlaylistPosterExportManager {

    private const val SHARE_FOLDER = "shared"
    private const val FILE_PREFIX = "sonora_canvas_"
    private const val SHARE_RETENTION_MS = 24 * 60 * 60 * 1000L

    suspend fun saveToGallery(
        context: Context,
        bitmap: Bitmap,
        playlistTitle: String,
        format: PosterExportFormat,
    ): Boolean = withContext(Dispatchers.IO) {
        val fileName = sanitizedPosterFilename(playlistTitle, format)
        val compressFormat = format.compressFormat()
        val quality = if (format == PosterExportFormat.JPEG) 95 else 100

        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Sonora")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("MediaStore insert returned null")
            try {
                resolver.openOutputStream(uri)?.use { stream ->
                    check(bitmap.compress(compressFormat, quality, stream)) {
                        "Bitmap compression failed"
                    }
                } ?: error("Could not open MediaStore output stream")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                }
            } catch (error: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw error
            }
            true
        }.onFailure { if (it is CancellationException) throw it }.getOrDefault(false)
    }

    suspend fun cacheForSharing(
        context: Context,
        bitmap: Bitmap,
        playlistTitle: String,
        format: PosterExportFormat,
    ): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val folder = File(context.cacheDir, SHARE_FOLDER).apply { mkdirs() }
            cleanupOldTempFiles(folder)
            val fileName = sanitizedPosterFilename(playlistTitle, format)
            val file = File.createTempFile(
                "$FILE_PREFIX${fileName.substringBeforeLast('.')}_",
                ".${format.extension}",
                folder,
            )
            val compressFormat = format.compressFormat()
            val quality = if (format == PosterExportFormat.JPEG) 95 else 100
            try {
                FileOutputStream(file).use { out ->
                    check(bitmap.compress(compressFormat, quality, out)) {
                        "Bitmap compression failed"
                    }
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } catch (error: Throwable) {
                file.delete()
                throw error
            }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()
    }

    fun buildShareIntent(uri: Uri, playlistTitle: String, format: PosterExportFormat): Intent =
        Intent(Intent.ACTION_SEND)
            .setType(format.mimeType)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, playlistTitle)
            .apply { clipData = ClipData.newRawUri(playlistTitle, uri) }
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    fun cleanupTempFiles(context: Context) {
        runCatching {
            val folder = File(context.cacheDir, SHARE_FOLDER)
            if (folder.exists()) cleanupOldTempFiles(folder)
        }
    }

    private fun cleanupOldTempFiles(folder: File) {
        val now = System.currentTimeMillis()
        folder.listFiles()?.forEach { file ->
            if (file.isFile && isExpiredShare(file.name, file.lastModified(), now)) {
                runCatching { file.delete() }
            }
        }
    }

    // A receiver may read the granted URI after the editor has closed.
    internal fun isExpiredShare(name: String, modifiedAt: Long, now: Long): Boolean =
        name.startsWith(FILE_PREFIX) && modifiedAt > 0L &&
            modifiedAt <= now - SHARE_RETENTION_MS

    private fun PosterExportFormat.compressFormat(): Bitmap.CompressFormat = when (this) {
        PosterExportFormat.PNG -> Bitmap.CompressFormat.PNG
        PosterExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
    }
}
