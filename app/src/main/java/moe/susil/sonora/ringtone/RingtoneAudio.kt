package moe.susil.sonora.ringtone

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import moe.susil.sonora.data.innertube.StreamResolver
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.sources.SourceRegistry
import moe.susil.sonora.data.sources.SourceResolver
import moe.susil.sonora.data.sources.SourceStream
import moe.susil.sonora.data.sources.TrackMatcher
import moe.susil.sonora.download.DownloadStore
import moe.susil.sonora.download.Downloader
import moe.susil.sonora.download.ManifestFile
import moe.susil.sonora.ui.player.EdgeFadeAudioProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class PreparedRingtone(
    val uri: Uri,
    val durationMs: Long,
    val temporaryFile: File?,
)

@androidx.annotation.OptIn(UnstableApi::class)
internal object RingtoneAudio {
    private const val SOURCE_LOOKUP_MS = 20_000L

    /**
     * Prepare the exact file used by BOTH preview and export. Reuse Sonora's
     * download resolver, including source matching, permissions and headers;
     * do not start a queue item or write to the user's Downloads library.
     */
    suspend fun prepare(
        context: Context,
        song: Song,
        quality: RingtoneQuality,
        directory: File,
        onProgress: (Float?) -> Unit,
    ): PreparedRingtone = withContext(Dispatchers.IO) {
        val local = song.localUri ?: song.videoId.takeIf {
            it.startsWith("content://") || it.startsWith("file://")
        }
        if (local != null) {
            val uri = Uri.parse(local)
            return@withContext PreparedRingtone(uri, duration(context, uri), null)
        }

        check(directory.isDirectory || directory.mkdirs()) { "Unable to prepare audio storage" }
        var temporary: File? = null
        try {
            val request = SourceResolver.requestForDownload(quality.source)
            // Only accept sources we can actually materialise, not a manifest
            // disguised as a file. SourceResolver respects allowDownloads.
            val probes = ConcurrentHashMap<String, Downloader.Probe>()
            suspend fun keep(stream: SourceStream): SourceStream? {
                val probe = Downloader.probe(stream.url, stream.headers, stream.format.codec) ?: return null
                if (probe is Downloader.Probe.Manifest &&
                    DownloadStore.storable(stream.format.codec)?.extension !in ManifestFile.EXTENSIONS
                ) return null
                probes[stream.url] = probe
                // As in Downloads, classify an undescribed candidate from the
                // bytes before SourceResolver compares it to YouTube.
                return if (probe is Downloader.Probe.File) {
                    val codec = probe.container.codec ?: stream.format.codec ?: probe.container.extension
                    val format = stream.format.copy(codec = codec)
                    val measured = probe.totalBytes?.let { bytes ->
                        (stream.durationSec ?: TrackMatcher.targetOf(song).durationSec)
                            ?.takeIf { it > 0 }?.let { seconds -> (bytes * 8 / 1000 / seconds).toInt() }
                    }?.takeIf { it > 0 && format.kbps == null && format.isLossless != true }
                    stream.copy(format = if (measured != null) format.copy(kbps = measured, kbpsInferred = true) else format)
                } else stream
            }
            val sourceRow = SourceRegistry.parseTrackKey(song.videoId)
            val source = withTimeoutOrNull(SOURCE_LOOKUP_MS + 5_000L) {
                if (sourceRow != null) {
                    SourceResolver.forDownloadOfRow(
                        sourceRow.first, sourceRow.second, song.sourceQuality, request,
                    )?.let { keep(it) }
                } else {
                    SourceResolver.forDownload(
                        TrackMatcher.targetOf(song), request, keep = { keep(it) }, budgetMs = SOURCE_LOOKUP_MS,
                    )
                }
            }
            val transferProgress: (Long, Long) -> Unit = { written, total ->
                if (total > 0) onProgress((written.toDouble() / total).toFloat().coerceIn(0f, 1f))
            }
            fun prepared(file: File): PreparedRingtone {
                val uri = Uri.fromFile(file)
                return PreparedRingtone(uri, duration(context, uri), file)
            }
            if (source != null) {
                try {
                    val probe = checkNotNull(probes[source.url])
                    val extension = when (probe) {
                        is Downloader.Probe.File -> probe.container.extension
                        is Downloader.Probe.Manifest -> checkNotNull(DownloadStore.storable(source.format.codec)).extension
                    }
                    val file = File.createTempFile("audio-", ".$extension", directory)
                    temporary = file
                    file.outputStream().use { sink ->
                        when (probe) {
                            is Downloader.Probe.File -> Downloader.fetchDirect(source.url, source.headers, sink, transferProgress)
                            is Downloader.Probe.Manifest -> ManifestFile.write(
                                directory, source.url, source.headers, probe.dash, extension, sink, transferProgress,
                            )
                        }
                    }
                    coroutineContext.ensureActive()
                    return@withContext prepared(file)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    temporary?.delete()
                    temporary = null
                    // A picked source row has no original YouTube upload to fall back to.
                    if (sourceRow != null) throw failure
                    onProgress(null)
                }
            }
            check(sourceRow == null && song.videoId.matches(Regex("[A-Za-z0-9_-]{11}"))) {
                "This source has no downloadable audio"
            }
            val stream = StreamResolver.resolveForDownload(song.videoId, quality.source.maxKbps, requireM4a = false)
            val file = File.createTempFile("audio-", ".${stream.downloadExtension}", directory)
            temporary = file
            file.outputStream().use { sink ->
                Downloader.fetch(song.videoId, stream, quality.source.maxKbps, false, sink, transferProgress)
            }
            coroutineContext.ensureActive()
            prepared(file)
        } catch (failure: Throwable) {
            temporary?.delete()
            throw failure
        }
    }

    private fun duration(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            check(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes") {
                "This file has no audio"
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.takeIf { it > 0 } ?: error("Couldn't read the audio duration")
        } finally {
            retriever.release()
        }
    }

    fun mediaItem(input: PreparedRingtone, selection: RingtoneSelection): MediaItem {
        val range = RingtoneSelection.clamp(selection.startMs, selection.endMs, input.durationMs)
        return MediaItem.Builder().setUri(input.uri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(range.startMs)
                    .setEndPositionMs(range.endMs)
                    .build(),
            ).build()
    }

    /** A real audio-only AAC encode, including tiny fades to avoid clicks at cut boundaries. */
    suspend fun export(
        context: Context,
        input: PreparedRingtone,
        selection: RingtoneSelection,
        quality: RingtoneQuality,
        destination: File,
        softFades: Boolean = false,
        onProgress: (Float?) -> Unit,
    ) = withContext(Dispatchers.Main.immediate) {
        val range = RingtoneSelection.clamp(selection.startMs, selection.endMs, input.durationMs)
        val item = EditedMediaItem.Builder(mediaItem(input, range))
            .setRemoveVideo(true)
            // An active audio processor also forces encoding instead of an AAC
            // passthrough; the selected bitrate must be applied even to AAC input.
            .setEffects(Effects(listOf(EdgeFadeAudioProcessor(range.durationMs, if (softFades) 500L else 35L, if (softFades) 800L else 80L)), emptyList()))
            .build()
        val composition = Composition.Builder(listOf(EditedMediaItemSequence.Builder(listOf(item)).build())).build()
        var progressJob: kotlinx.coroutines.Job? = null
        try {
            suspendCancellableCoroutine<Unit> { cont ->
                val transformer = Transformer.Builder(context)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(
                        DefaultEncoderFactory.Builder(context)
                            .setRequestedAudioEncoderSettings(
                                AudioEncoderSettings.Builder().setBitrate(quality.bitrateKbps * 1000).build(),
                            )
                            .build(),
                    )
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(Unit)
                        }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            if (cont.isActive) cont.resumeWithException(exportException)
                        }
                    })
                    .build()
                destination.delete()
                cont.invokeOnCancellation {
                    Handler(Looper.getMainLooper()).post { transformer.cancel(); destination.delete() }
                }
                if (cont.isActive) {
                    transformer.start(composition, destination.path)
                    val holder = ProgressHolder()
                    progressJob = launch {
                        while (cont.isActive) {
                            if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                                onProgress(holder.progress / 100f)
                            }
                            delay(150)
                        }
                    }
                }
            }
            check(destination.length() > 0L) { "Ringtone export is empty" }
        } finally {
            progressJob?.cancel()
        }
    }

    /** Publish the clip as a real ringtone, not an ordinary library/download entry. */
    suspend fun save(context: Context, song: Song, clip: File): Uri = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val stem = song.title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(80).ifBlank { "Sonora" }
        val name = "$stem-${UUID.randomUUID().toString().take(8)}.m4a"
        var legacyFile: File? = null
        var row: Uri? = null
        try {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                put(MediaStore.Audio.Media.TITLE, song.title)
                put(MediaStore.Audio.Media.ARTIST, song.artist)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                put(MediaStore.Audio.Media.IS_RINGTONE, 1)
                put(MediaStore.Audio.Media.IS_MUSIC, 0)
                put(MediaStore.Audio.Media.IS_ALARM, 0)
                put(MediaStore.Audio.Media.IS_NOTIFICATION, 0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_RINGTONES}/Sonora")
                values.put(MediaStore.Audio.Media.IS_PENDING, 1)
            } else {
                @Suppress("DEPRECATION")
                val folder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES)
                check(folder.isDirectory || folder.mkdirs()) { "Couldn't open Ringtones folder" }
                val destination = File(folder, name)
                legacyFile = destination
                clip.copyTo(destination)
                @Suppress("DEPRECATION")
                values.put(MediaStore.Audio.Media.DATA, destination.absolutePath)
            }
            val uri = checkNotNull(resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)) {
                "Couldn't create ringtone"
            }
            row = uri
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                checkNotNull(resolver.openOutputStream(uri, "w")).use { output ->
                    clip.inputStream().use { it.copyTo(output) }
                }
                coroutineContext.ensureActive()
                check(resolver.update(uri, ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }, null, null) > 0) { "Couldn't publish ringtone" }
            } else {
                coroutineContext.ensureActive()
            }
            uri
        } catch (failure: Throwable) {
            row?.let { runCatching { resolver.delete(it, null, null) } }
            legacyFile?.delete()
            throw failure
        }
    }

    suspend fun setDefault(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, uri)
    }
}
