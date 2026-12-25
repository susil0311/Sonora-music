package moe.susil.sonora.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import moe.susil.sonora.data.Http
import moe.susil.sonora.playback.smart.AnalysisLog
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * On-demand downloader for verified ONNX audio models (vocals/karaoke).
 * Verifies exact byte size and SHA-256 digest before atomically moving into place.
 */
object ModelDownloads {

    class Model(val fileName: String, val bytes: Long, val sha256: String)

    val VOCALS = Model(
        fileName = "vocals_umxhq_int8.onnx",
        bytes = 9_054_206L,
        sha256 = "a2be987b55a29bc149d3a6ae99b08175d81f85ee292a8ea21f96c3a473bc94cb",
    )

    val KARAOKE = Model(
        fileName = "UVR_MDXNET_9482.onnx",
        bytes = 29_704_436L,
        sha256 = "f4f365207c56deb115bceedff3ad8fe98a751c745f9e370cecec6226b8b47184",
    )

    internal var sources = listOf(
        "https://huggingface.co/impin2rex/laya-models/resolve/v1/",
        "https://github.com/impin2rex/Laya/releases/download/models-v1/",
    )

    sealed interface State {
        data object Missing : State
        data class Downloading(val fraction: Float) : State
        data object Ready : State
        data object Failed : State
    }

    class Pack internal constructor(val models: List<Model>) {
        internal val state = MutableStateFlow<State>(State.Missing)
        val status: StateFlow<State> get() = state
        val bytes: Long get() = models.sumOf { it.bytes }
        val megabytes: Int get() = ((bytes + 500_000L) / 1_000_000L).toInt()
        internal var job: Job? = null
    }

    val vocals = Pack(listOf(VOCALS))
    val karaoke = Pack(listOf(KARAOKE))

    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var directory: File? = null

    fun install(dir: File) {
        synchronized(lock) {
            if (directory != null) return
            directory = dir
        }
        dir.mkdirs()
        refresh(vocals)
        refresh(karaoke)
    }

    fun path(model: Model): String? = fileFor(model)?.takeIf { isPresent(model) }?.absolutePath

    fun ready(pack: Pack): Boolean = pack.state.value == State.Ready

    fun download(pack: Pack) {
        synchronized(lock) {
            if (directory == null || pack.job?.isActive == true) return
            if (refresh(pack)) return
            pack.job = scope.launch { fetchMissing(pack) }
        }
    }

    fun delete(pack: Pack) {
        synchronized(lock) {
            if (pack.job?.isActive == true) return
            for (model in pack.models) {
                fileFor(model)?.let {
                    runCatching { it.delete() }
                    runCatching { partFor(it).delete() }
                }
            }
            refresh(pack)
        }
    }

    private fun refresh(pack: Pack): Boolean {
        val ok = pack.models.all(::isPresent)
        pack.state.value = if (ok) State.Ready else State.Missing
        return ok
    }

    private fun fileFor(model: Model): File? = directory?.let { File(it, model.fileName) }

    private fun partFor(file: File): File = File(file.parentFile, "${file.name}.part")

    private fun isPresent(model: Model): Boolean = fileFor(model)?.let { it.exists() && it.length() == model.bytes } == true

    private suspend fun fetchMissing(pack: Pack) {
        val missing = pack.models.filterNot(::isPresent)
        val total = missing.sumOf { it.bytes }.toFloat().coerceAtLeast(1f)
        var done = 0L
        pack.state.value = State.Downloading(0f)
        try {
            for (model in missing) {
                fetch(model) { read ->
                    pack.state.value = State.Downloading(((done + read) / total).coerceIn(0f, 1f))
                }
                done += model.bytes
            }
            refresh(pack)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            AnalysisLog.warn("Model download failed", t)
            pack.state.value = State.Failed
        }
    }

    private fun fetch(model: Model, progress: (Long) -> Unit) {
        var lastError: Throwable? = null
        for (source in sources) {
            try {
                return fetchFrom(model, source, progress)
            } catch (t: Throwable) {
                AnalysisLog.warn("${model.fileName} from $source failed", t)
                progress(0L)
                lastError = t
            }
        }
        throw lastError ?: IOException("No source available for ${model.fileName}")
    }

    private fun fetchFrom(model: Model, baseUrl: String, progress: (Long) -> Unit) {
        val target = fileFor(model) ?: return
        val part = partFor(target)
        target.parentFile?.mkdirs()
        val request = Request.Builder().url(baseUrl + model.fileName).build()
        val digest = MessageDigest.getInstance("SHA-256")
        var read = 0L
        Http.transportClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for ${model.fileName}")
            val body = response.body
            body.byteStream().use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var reported = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        if (n == 0) continue
                        digest.update(buffer, 0, n)
                        output.write(buffer, 0, n)
                        read += n
                        if (read > model.bytes) throw IOException("${model.fileName} exceeded expected size")
                        if (read - reported >= 256 * 1024) {
                            reported = read
                            progress(read)
                        }
                    }
                }
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (read != model.bytes || hash != model.sha256) {
            runCatching { part.delete() }
            throw IOException("${model.fileName} failed verification ($read bytes, sha256=$hash)")
        }
        if (!part.renameTo(target)) {
            part.copyTo(target, overwrite = true)
            part.delete()
        }
        progress(model.bytes)
    }
}
