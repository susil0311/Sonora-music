package moe.susil.sonora.playback.smart

import android.content.Context
import android.os.SystemClock
import android.util.Log
import moe.susil.sonora.data.Http
import moe.susil.sonora.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest

/**
 * Automix's two ONNX models and Karaoke's stem separator, fetched once from a
 * GitHub source instead of riding in every APK.
 *
 * Automix's are 31 MB between them and Karaoke's 26 MB, and most installs never
 * turn either on, so shipping them would make every download and every update
 * far larger for features few use. Automix's are fetched the first time Automix
 * is switched on (or at launch, if it already is) into the same `filesDir` paths
 * the APK used to unpack them to — so anyone who had Automix running before keeps
 * their copies and downloads nothing. Karaoke's is fetched the first time Karaoke
 * is switched on, and only on a phone that may be able to run it
 * ([moe.susil.sonora.playback.karaoke.KaraokeDevice]).
 *
 * Until its models are on disk a feature simply finds none: Automix falls back to
 * plain crossfades, exactly as it does for any other analysis failure, and
 * Karaoke says it is getting ready.
 */
object AutomixModels {

    class Model(val fileName: String, val bytes: Long, val sha256: String)

    // These assets are excluded from the APK. Pin their source to the verified blobs.
    private const val ASSETS =
        "https://raw.githubusercontent.com/susil0311/Sonora-music/94de10423a25a3ce432f21e702b02a8f59de8616/app/src/main/assets/"
    private const val UPSTREAM = "kushagrasinghx/BitChord"
    private const val SONORA = "susil0311/Sonora-music"

    val BEAT = Model(
        BeatTracker.MODEL_ASSET,
        23_138_816,
        "7801f9c1adfd5ff193f37ececa3320bf1fda1ddee2bf7de341cea4c25ffd0acd",
    )
    val VOCALS = Model(
        VocalTracker.MODEL_ASSET,
        9_054_206,
        "a2be987b55a29bc149d3a6ae99b08175d81f85ee292a8ea21f96c3a473bc94cb",
    )
    /**
     * SCNet, as exported by demixr/scnet-executorch v0.1.2 (`scnet_cpu.onnx`), constant-folded
     * and with its LSTM weights in int8: half its time was the LSTMs, and in int8 a segment
     * runs ~30% faster on a phone with stems within ~25 dB of the float model's.
     */
    val STEMS = Model(
        "stems_scnet_q8.onnx",
        26_844_182,
        "2b7ea1b451dc18a4c51d25ffbd4e4b3d4570bd9a1798425ba421f05b29abede5",
    )
    private val AUTOMIX = listOf(BEAT, VOCALS)
    private val KARAOKE = listOf(STEMS)
    private val EVERY = AUTOMIX + KARAOKE

    private val stemsEngine: Boolean
        get() = moe.susil.sonora.playback.karaoke.KaraokeDevice.engine.value ==
            moe.susil.sonora.playback.karaoke.KaraokeDevice.Engine.Stems

    private fun karaoke(): List<Model> = listOf(if (stemsEngine) STEMS else VOCALS)

    /** Include stems only when the device can use them and Karaoke is enabled. */
    private fun wanted(): List<Model> =
        if (AppSettings.karaokeFeature.value && stemsEngine) EVERY else AUTOMIX

    /** The wanted models together, for the settings line that says what is being fetched. */
    val totalBytes: Long get() = wanted().sumOf { it.bytes }

    /** What a Download in settings would fetch now. */
    val missingBytes: Long get() = wanted().filterNot(::isPresent).sumOf { it.bytes }

    /** What the models on disk take up. */
    val presentBytes: Long get() = EVERY.filter(::isPresent).sumOf { it.bytes }

    sealed interface State {
        data object Ready : State
        /** Not on disk, and nothing fetching them: Automix is off, or has not asked yet. */
        data object Missing : State
        data class Downloading(val fraction: Float) : State
        data object Failed : State
    }

    private val _state = MutableStateFlow<State>(State.Missing)
    val state: StateFlow<State> = _state.asStateFlow()

    private const val TAG = "AutomixModels"

    /** After a failed fetch, how long an analysis pass waits before trying again on its own. */
    private const val RETRY_AFTER_MS = 2 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    @Volatile private var filesDir: File? = null
    private val pending = linkedSetOf<Model>()
    private var failedAt = 0L

    /**
     * Called once at launch. Settles whether the models are already here and,
     * whenever Automix is (or becomes) on without them, starts fetching them.
     */
    fun install(context: Context) {
        synchronized(lock) {
            if (filesDir != null) return
            filesDir = context.applicationContext.filesDir
        }
        if (wanted().all(::isPresent)) _state.value = State.Ready
        scope.launch {
            AppSettings.smartFadeEnabled.collect { on ->
                // Switching Automix on is the user asking for it now, so a
                // recent failure does not hold this attempt back.
                if (on) request(AUTOMIX, force = true)
            }
        }
    }

    /**
     * The path of [model] on disk, for a tracker about to open it.
     *
     * Throws [FileNotFoundException] while it is not there — the trackers treat
     * that like any unreadable model and produce nothing — and makes sure a
     * fetch is under way so a later pass finds it.
     */
    fun path(model: Model): String {
        val file = fileFor(model) ?: throw FileNotFoundException("AutomixModels.install was never called")
        if (isPresent(model)) return file.absolutePath
        request(if (model in KARAOKE) KARAOKE else AUTOMIX, force = false)
        throw FileNotFoundException("${model.fileName} has not been downloaded yet")
    }

    /** Settings' Download / Retry: fetch whatever is missing now, whether or not Automix is on. */
    fun download() = request(wanted(), force = true)

    /** Karaoke switched on: its model now, whatever a recent failure says. */
    fun downloadKaraoke() = request(karaoke(), force = true)

    fun isReady(model: Model): Boolean = isPresent(model)

    fun deleteStems() = deleteKaraoke()

    /**
     * Karaoke's model only, once this phone has turned out too slow for it: the space
     * goes back and nothing fetches it again. Left alone while a download is running.
     */
    fun deleteKaraoke() {
        synchronized(lock) {
            if (pending.isNotEmpty()) return
            deleteFiles(KARAOKE)
            settle()
        }
    }

    /**
     * Settings' Delete: removes every model (and any half-finished download)
     * to free the space. Refused while a download is running. The caller turns
     * Automix and Karaoke off first, or they would fetch theirs straight back.
     */
    fun delete(): Boolean {
        synchronized(lock) {
            if (pending.isNotEmpty()) return false
            deleteFiles(EVERY)
            failedAt = 0L
            _state.value = State.Missing
        }
        Log.i(TAG, "Automix and Karaoke models deleted")
        return true
    }

    private fun deleteFiles(models: List<Model>) {
        for (model in models) {
            fileFor(model)?.let { file ->
                file.delete()
                File(file.parentFile, "${model.fileName}.part").delete()
            }
        }
    }

    /** The state for what is on disk now, with nothing fetching. */
    private fun settle() {
        _state.value = if (wanted().all(::isPresent)) State.Ready else State.Missing
    }

    private fun fileFor(model: Model): File? = filesDir?.let { File(it, model.fileName) }

    /**
     * A file of exactly the published size is taken as the model. Every copy
     * this class writes is checked against its SHA-256 before it is renamed
     * into place, and the copies older versions unpacked from the APK are the
     * same bytes; a copy cut short by a crash mid-unpack is the wrong size and
     * gets fetched again.
     */
    private fun isPresent(model: Model): Boolean = fileFor(model)?.length() == model.bytes

    private fun request(models: List<Model>, force: Boolean) {
        synchronized(lock) {
            if (filesDir == null) return
            val missing = models.filterNot(::isPresent)
            if (pending.isNotEmpty()) {
                pending.addAll(missing)
                return
            }
            if (missing.isEmpty()) {
                settle()
                return
            }
            if (!force && failedAt != 0L && SystemClock.elapsedRealtime() - failedAt < RETRY_AFTER_MS) return
            pending.addAll(missing)
            _state.value = State.Downloading(0f)
            scope.launch { fetchMissing() }
        }
    }

    // Keep the active file in the set so concurrent requests only append new work.
    private fun fetchMissing() {
        var done = 0L
        var failed = false
        while (true) {
            val model = synchronized(lock) { pending.first() }
            try {
                fetch(model) { read ->
                    val total = synchronized(lock) { done + pending.sumOf { it.bytes } }
                    _state.value = State.Downloading(((done + read) / total.toFloat()).coerceIn(0f, 1f))
                }
                done += model.bytes
            } catch (e: Exception) {
                Log.w(TAG, "Download failed for ${model.fileName}", e)
                failed = true
            }
            synchronized(lock) {
                pending.remove(model)
                if (pending.isEmpty()) {
                    failedAt = if (failed) SystemClock.elapsedRealtime() else 0L
                    if (failed) _state.value = State.Failed else settle()
                    return
                }
            }
        }
    }

    // A release may contain only APKs. Look for a compatible asset on earlier releases too.
    private fun previousAsset(repo: String, model: Model): String? {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$repo/releases?per_page=30")
            .build()
        return Http.transportClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val releases = JSONArray(response.body?.string() ?: return@use null)
            for (i in 0 until releases.length()) {
                val assets = releases.getJSONObject(i).optJSONArray("assets") ?: continue
                for (j in 0 until assets.length()) {
                    val asset = assets.getJSONObject(j)
                    val name = asset.optString("name")
                    if (name != "model_${model.fileName}" && name != model.fileName) continue
                    if (asset.optLong("size") != model.bytes) continue
                    val digest = asset.optString("digest")
                    if (digest.startsWith("sha256:") && digest != "sha256:${model.sha256}") continue
                    val url = asset.optString("browser_download_url")
                    if (url.startsWith("https://github.com/$repo/releases/download/")) return@use url
                }
            }
            null
        }
    }

    private fun fetch(model: Model, progress: (Long) -> Unit) {
        val target = fileFor(model) ?: throw IOException("Missing model directory")
        val part = File(target.parentFile, "${model.fileName}.part")
        val sources = mutableListOf<() -> String?>()
        if (model !== STEMS) {
            sources.add { ASSETS + model.fileName }
            // The upstream commit contains the same two Git blobs.
            sources.add {
                "https://raw.githubusercontent.com/$UPSTREAM/e0a5b6a53e6d01e7f9a4a791ac1a107978865e3d/app/src/main/assets/" + model.fileName
            }
        }
        for (repo in listOf(UPSTREAM, SONORA)) {
            sources.add { "https://github.com/$repo/releases/latest/download/model_${model.fileName}" }
        }
        if (model === STEMS) {
            sources.add { previousAsset(UPSTREAM, model) }
            sources.add { previousAsset(SONORA, model) }
        }
        var failure: Exception? = null
        for (source in sources) {
            try {
                val url = source() ?: continue
                downloadVerified(model, url, part, progress)
                failure = null
                break
            } catch (e: Exception) {
                if (part.length() >= model.bytes) part.delete()
                failure = e
                Log.w(TAG, "Source failed for ${model.fileName}", e)
            }
        }
        failure?.let { throw it }
        if (!part.renameTo(target)) {
            part.delete()
            throw IOException("Could not move ${model.fileName} into place")
        }
        progress(model.bytes)
    }

    private fun downloadVerified(model: Model, url: String, part: File, progress: (Long) -> Unit) {
        val offset = part.length().takeIf { it in 1L until model.bytes } ?: 0L
        val request = Request.Builder().url(url).header("Accept-Encoding", "identity").apply {
            if (offset > 0) header("Range", "bytes=$offset-")
        }.build()
        Log.i(TAG, "Fetching $url")
        Http.transportClient.newCall(request).execute().use { response ->
            if (response.code == 416 && offset > 0 && part.delete()) {
                response.close()
                return downloadVerified(model, url, part, progress)
            }
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for ${model.fileName}")
            val body = response.body ?: throw IOException("Empty body for ${model.fileName}")
            val length = body.contentLength()
            val expected = model.bytes - if (response.code == 206) offset else 0L
            if (length >= 0 && length != expected) throw IOException("Unexpected model size $length")
            val digest = MessageDigest.getInstance("SHA-256")
            val resume = response.code == 206
            if (resume && response.header("Content-Range") != "bytes $offset-${model.bytes - 1}/${model.bytes}") {
                throw IOException("Unexpected model range")
            }
            var read = if (resume) offset else 0L
            if (read > 0) {
                part.inputStream().use { previous ->
                    val chunk = ByteArray(64 * 1024)
                    while (true) {
                        val n = previous.read(chunk)
                        if (n < 0) break
                        digest.update(chunk, 0, n)
                    }
                }
                progress(read)
            }
            body.byteStream().use { input ->
                java.io.FileOutputStream(part, resume).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var lastReport = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        read += n
                        if (read > model.bytes) throw IOException("${model.fileName} is larger than expected")
                        if (read - lastReport >= 256 * 1024) {
                            lastReport = read
                            progress(read)
                        }
                    }
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (read < model.bytes) throw IOException("Interrupted transfer at $read bytes")
            if (read != model.bytes || hash != model.sha256) {
                part.delete()
                throw IOException("${model.fileName} failed verification ($read bytes, sha256 $hash)")
            }
        }
    }
}
