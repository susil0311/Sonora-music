package moe.susil.sonora.data.remote

import android.content.Context
import android.net.Uri
import moe.susil.sonora.data.ExpiringLruCache
import moe.susil.sonora.data.innertube.SharedStreamResolve
import moe.susil.sonora.data.model.Song
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Lazy embedded cover extraction for remote tracks. All file and network work
 * happens off the UI thread; concurrent surfaces share one lookup per track.
 */
object RemoteArtworkStore {
    private const val MAX_DIR_BYTES = 100L * 1024 * 1024
    private val extensions = listOf("jpg", "png", "webp", "gif", "bmp", "bin")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lookups = SharedStreamResolve<String, String?>(scope)
    private val slots = Semaphore(3)
    private val memory = ExpiringLruCache<String, File>(512, 24 * 60 * 60 * 1000L)
    private val misses = ExpiringLruCache<String, Unit>(256, 90_000L)
    private val diskLock = Any()

    suspend fun resolveArt(context: Context, song: Song): String? {
        song.thumbnailUrl?.let { return it }
        val url = song.localUri?.takeIf {
            it.startsWith("http://") || it.startsWith("https://") || it.startsWith("smb://")
        } ?: return null
        val key = song.videoId
        val appContext = context.applicationContext
        return lookups.await(key) {
            slots.withPermit {
                try {
                    memory[key]?.takeIf { it.isFile && it.length() > 0 }?.let {
                        return@withPermit Uri.fromFile(it).toString()
                    }
                    memory.remove(key)
                    val stem = cacheKey(key)
                    val dir = File(appContext.cacheDir, "remote_art")
                    diskHit(dir, stem)?.let {
                        memory[key] = it
                        misses.remove(key)
                        return@withPermit Uri.fromFile(it).toString()
                    }
                    if (misses[key] != null) return@withPermit null
                    val picture = RemoteArtReader.picture(url, url.startsWith("smb://"))
                    currentCoroutineContext().ensureActive()
                    val file = picture?.let { store(dir, stem, it) }
                    if (file == null) {
                        misses[key] = Unit
                        return@withPermit null
                    }
                    memory[key] = file
                    misses.remove(key)
                    Uri.fromFile(file).toString()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    misses[key] = Unit
                    null
                }
            }
        }
    }

    private fun diskHit(dir: File, stem: String): File? = extensions.asSequence()
        .map { File(dir, "$stem.$it") }
        .filter { it.isFile && it.length() > 0 }
        .maxByOrNull { it.lastModified() }

    private fun store(dir: File, stem: String, picture: EmbeddedArt.Picture): File? {
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) return null
        if (picture.bytes.isEmpty() || picture.bytes.size.toLong() > MAX_DIR_BYTES) return null
        val dest = File(dir, "$stem.${extensionFor(picture.mime)}")
        val temp = File.createTempFile("cover-", ".tmp", dir)
        try {
            temp.writeBytes(picture.bytes)
            synchronized(diskLock) {
                if (!temp.renameTo(dest)) return null
                evict(dir, dest)
            }
            return dest
        } finally {
            temp.delete()
        }
    }

    private fun extensionFor(mime: String): String = when (mime.lowercase()) {
        "image/jpeg" -> "jpg"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        "image/bmp" -> "bmp"
        else -> "bin"
    }

    private fun cacheKey(videoId: String): String =
        MessageDigest.getInstance("SHA-1").digest(videoId.toByteArray(Charsets.UTF_8))
            .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    private fun evict(dir: File, keep: File) {
        val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_DIR_BYTES) return
        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= MAX_DIR_BYTES) break
            if (file == keep) continue
            val size = file.length()
            if (file.delete()) {
                total -= size
                memory.removeMatching { it == file }
            }
        }
    }
}
