package moe.susil.sonora.data.listentogether

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.serialization.json.*
import moe.susil.sonora.connect.ConnectCrypto
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

internal const val NEARBY_AUDIO_PREFIX = "nearby_audio_"
internal const val MAX_NEARBY_AUDIO_BYTES = 24 * 1024 * 1024
internal const val NEARBY_AUDIO_CHUNK = 48 * 1024

internal data class NearbyAudioAsset(val track: PartyTrack, val file: File, val sha256: String)

/** Private temporary copies; paths never travel over the network. */
internal object NearbyAudio {
    private val files = ConcurrentHashMap<String, File>()
    private val idPattern = Regex("nearby_audio_[a-f0-9]{24}")
    fun isShared(id: String?) = id?.startsWith(NEARBY_AUDIO_PREFIX) == true
    fun valid(id: String) = idPattern.matches(id)
    fun file(id: String): File? = files[id]?.takeIf(File::isFile)
    private fun temp(context: Context): File = File.createTempFile("room-audio-", ".audio", context.cacheDir)
    private fun ByteArray.hex() = joinToString("") { "%02x".format(it.toInt() and 255) }
    fun remove(id: String) { files.remove(id)?.delete() }
    fun cleanInterruptedTransfers(context: Context) {
        val active = files.values.toSet()
        context.cacheDir.listFiles()?.filter { it.name.startsWith("room-audio-") && it !in active }?.forEach { it.delete() }
    }

    fun prepare(context: Context, uri: Uri): NearbyAudioAsset {
        require(uri.scheme == "content") { "Choose an audio file from the system picker." }
        val resolver = context.contentResolver
        require(resolver.getType(uri)?.startsWith("audio/") != false) { "Choose a supported audio file." }
        val file = temp(context)
        try {
            val hash = MessageDigest.getInstance("SHA-256")
            requireNotNull(resolver.openInputStream(uri)).use { input ->
                file.outputStream().buffered().use { output ->
                    val buffer = ByteArray(NEARBY_AUDIO_CHUNK)
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        require(total <= MAX_NEARBY_AUDIO_BYTES) { "Nearby audio is limited to 24 MB." }
                        output.write(buffer, 0, read); hash.update(buffer, 0, read)
                    }
                    require(total > 0) { "The audio file is empty." }
                }
            }
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }.orEmpty().substringBeforeLast('.').ifBlank { "Shared audio" }
            val metadata = MediaMetadataRetriever()
            val track = try {
                metadata.setDataSource(file.absolutePath)
                val duration = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                require(duration != null && duration in 1..3_600_000L) { "Choose a playable audio file under one hour." }
                PartyTrack(NEARBY_AUDIO_PREFIX + ConnectCrypto.randomId(),
                    metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.take(100).orEmpty().ifBlank { name.take(100) },
                    metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.take(100).orEmpty(), durationMs = duration)
            } finally { metadata.release() }
            files[track.videoId] = file
            return NearbyAudioAsset(track, file, hash.digest().hex())
        } catch (e: Exception) { file.delete(); throw e }
    }

    class Receiver(private val context: Context) : AutoCloseable {
        private var id: String? = null
        private var target: File? = null
        private var output: FileOutputStream? = null
        private var length = 0L
        private var count = 0L
        private var expected = ""
        private var hash = MessageDigest.getInstance("SHA-256")
        private var completed: String? = null
        private var active: String? = null

        @Synchronized fun handle(frame: JsonObject): Pair<String, Boolean>? {
            fun str(key: String) = (frame[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val incoming = str("id")
            if (!valid(incoming)) return null
            return try {
                when (str("type")) {
                    "audioStart" -> {
                        abort()
                        completed?.takeIf { it != active && it != incoming }?.let(::remove)
                        val size = str("size").toLongOrNull() ?: error("Invalid size")
                        val checksum = str("sha256")
                        require(size in 1..MAX_NEARBY_AUDIO_BYTES.toLong() && checksum.matches(Regex("[0-9a-f]{64}")))
                        target = temp(context)
                        output = requireNotNull(target).outputStream()
                        id = incoming; length = size; expected = checksum; count = 0
                        hash = MessageDigest.getInstance("SHA-256")
                        null
                    }
                    "audioChunk" -> {
                        require(id == incoming && str("offset").toLongOrNull() == count)
                        val encoded = str("data")
                        require(encoded.length <= NEARBY_AUDIO_CHUNK * 2)
                        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
                        require(bytes.size in 1..NEARBY_AUDIO_CHUNK && count + bytes.size <= length)
                        requireNotNull(output).write(bytes); hash.update(bytes); count += bytes.size
                        null
                    }
                    "audioEnd" -> {
                        require(id == incoming && count == length && hash.digest().hex() == expected)
                        output?.close(); output = null
                        val file = requireNotNull(target)
                        if (completed != incoming && completed != active) completed?.let(::remove)
                        files.put(incoming, file)?.takeIf { it != file }?.delete()
                        completed = incoming; target = null; id = null
                        incoming to true
                    }
                    "audioCommit" -> {
                        active?.takeIf { it != incoming }?.let(::remove)
                        active = incoming
                        null
                    }
                    "audioAbort" -> {
                        if (incoming != active) { remove(incoming); if (completed == incoming) completed = null }
                        if (id == incoming) abort()
                        null
                    }
                    else -> null
                }
            } catch (_: Exception) { abort(); incoming to false }
        }
        @Synchronized fun abort() {
            runCatching { output?.close() }; output = null
            target?.delete(); target = null; id = null
        }
        @Synchronized override fun close() { abort(); completed?.let(::remove); active?.let(::remove); completed = null; active = null }
    }
}
