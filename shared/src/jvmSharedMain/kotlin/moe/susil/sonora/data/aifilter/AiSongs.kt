package moe.susil.sonora.data.aifilter

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import moe.susil.sonora.data.Http
import moe.susil.sonora.data.TrackLog
import moe.susil.sonora.data.lyrics.LyricsTranslation
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * AI-generated songs: which ones they are, and keeping them out of feeds, search and radio.
 *
 * The verdict comes from AiSList (aisloplist.com, CC BY-NC 4.0), a community list of YouTube
 * channels that publish AI-generated content, kept as `@handles`. A song is checked by its
 * uploader's handle, which YouTube's oEmbed answer carries for any public video in under a
 * kilobyte and without an account. Songs published through an auto-generated "Topic"
 * channel have no handle and so are never matched.
 *
 * Both lookups are persisted on disk: the list (checked once a day via ETag) and each
 * video's uploader handle.
 */
object AiSongs {
    /** Whether AI songs are kept out of feeds, search and radio; AppSettings owns persistence. */
    val hide = MutableStateFlow(true)

    private val _flagged = MutableStateFlow<Set<String>>(emptySet())
    /** Video IDs known to be AI-generated. Grows as songs are checked; drives AI badges. */
    val flagged: StateFlow<Set<String>> = _flagged.asStateFlow()

    fun isAi(videoId: String?): Boolean = videoId != null && videoId in _flagged.value

    /**
     * [items] without AI-generated songs among them when [hide] is on.
     * Waits up to [waitMs] for unchecked songs; anything still unknown stays visible
     * and gets caught on subsequent calls once its lookup completes.
     */
    suspend fun <T> keep(items: List<T>, waitMs: Long = KEEP_WAIT_MS, videoId: (T) -> String?): List<T> {
        if (!hide.value || items.isEmpty()) return items
        val ids = items.mapNotNull(videoId)
        if (waitMs > 0) withTimeoutOrNull(waitMs) { check(ids) } else request(ids)
        val currentFlagged = _flagged.value
        return items.filter { videoId(it) !in currentFlagged }
    }

    /** Loads the blocklist ahead of the first feed or radio request. Call once at startup. */
    fun warmUp() {
        scope.launch { runCatching { load() } }
    }

    /** Looks up [videoIds] in the background for badges on rows that were not filtered. */
    fun request(videoIds: Collection<String>) {
        if (videoIds.isEmpty()) return
        scope.launch { runCatching { check(videoIds) } }
    }

    /** Looks up every video ID in [videoIds] not yet checked. */
    suspend fun check(videoIds: Collection<String>) = withContext(Dispatchers.IO) {
        load()
        val unknown = videoIds.filter { it.isNotBlank() && !uploaders.containsKey(it) }.distinct()
        if (unknown.isEmpty()) return@withContext
        val found = coroutineScope {
            val next = AtomicInteger()
            List(minOf(LOOKUP_CONCURRENCY, unknown.size)) {
                async {
                    val results = ArrayList<Pair<String, String>>()
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val index = next.getAndIncrement()
                        if (index >= unknown.size) break
                        val id = unknown[index]
                        val handle = uploaders[id] ?: lookups.withPermit { uploaders[id] ?: uploaderOf(id) }
                        if (handle != null) results += id to handle
                    }
                    results
                }
            }.awaitAll().flatten()
        }
        if (found.isNotEmpty()) {
            val changed = diskMutex.withLock {
                val fresh = found.filter { (id, handle) -> uploaders.putIfAbsent(id, handle) == null }
                if (fresh.isNotEmpty()) append(fresh)
                fresh.isNotEmpty()
            }
            if (changed) refreshFlagged()
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadMutex = Mutex()
    private val diskMutex = Mutex()
    private val lookups = Semaphore(LOOKUP_CONCURRENCY)
    private val json = Json { ignoreUnknownKeys = true }
    private val listClient by lazy {
        Http.transportClient.newBuilder()
            .callTimeout(3, TimeUnit.MINUTES)
            .build()
    }
    private val oembedClient by lazy {
        Http.transportClient.newBuilder()
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val directory: File? get() = LyricsTranslation.cacheDir?.let { File(it, DIRECTORY) }

    @Volatile
    private var blocklist: Set<String> = emptySet()

    private val uploaders = ConcurrentHashMap<String, String>()

    @Volatile
    private var loadedAt = 0L

    @Volatile
    private var blocklistSource: String? = null

    private suspend fun load() = loadMutex.withLock {
        val now = System.currentTimeMillis()
        if (loadedAt != 0L && now - loadedAt < LIST_CHECK_INTERVAL_MS) return@withLock
        if (loadedAt == 0L) readUploaders()
        val dir = directory
        val list = dir?.let { File(it, LIST_FILE) }
        val etagFile = dir?.let { File(it, ETAG_FILE) }
        val checkedAt = etagFile?.takeIf { it.exists() }?.lastModified()
        val saved = list?.takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }
        val text = if (saved != null && checkedAt != null && now - checkedAt < LIST_CHECK_INTERVAL_MS) {
            saved
        } else {
            val etag = saved?.let { etagFile?.takeIf { f -> f.exists() }?.let { f -> runCatching { f.readText() }.getOrNull() } }
            val fetched = fetchList(etag)
            when {
                fetched == null -> saved
                fetched === NOT_MODIFIED -> saved.also { etagFile?.let { f -> writeAtomic(f, etag.orEmpty()) } }
                else -> fetched.first.also { fresh ->
                    list?.let { f -> writeAtomic(f, fresh) }
                    etagFile?.let { f -> writeAtomic(f, fetched.second.orEmpty()) }
                }
            }
        }
        if (text != null && text !== blocklistSource) {
            blocklist = parseBlocklist(text)
            blocklistSource = text
        }
        loadedAt = now
        refreshFlagged()
    }

    private fun fetchList(etag: String?): Pair<String, String?>? = runCatching {
        val builder = Request.Builder().url(LIST_URL)
        if (!etag.isNullOrBlank()) builder.header("If-None-Match", etag)
        listClient.newCall(builder.build()).execute().use { response ->
            when {
                response.code == 304 -> NOT_MODIFIED
                response.isSuccessful -> response.body.string() to response.header("ETag")
                else -> null
            }
        }
    }.onFailure { TrackLog.w(TAG, "AiSList check failed: ${it.message}") }.getOrNull()

    private val NOT_MODIFIED = "" to null

    private fun writeAtomic(file: File, text: String) {
        runCatching {
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(text)
            if (!temp.renameTo(file)) {
                file.writeText(text)
                temp.delete()
            }
        }
    }

    private fun readUploaders() {
        val file = directory?.let { File(it, UPLOADERS_FILE) }?.takeIf { it.exists() } ?: return
        runCatching {
            file.forEachLine { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) uploaders[line.substring(0, tab)] = line.substring(tab + 1)
            }
        }
    }

    private fun append(found: List<Pair<String, String>>) {
        val dir = directory ?: return
        runCatching {
            dir.mkdirs()
            File(dir, UPLOADERS_FILE).appendText(
                buildString {
                    found.forEach { (id, handle) -> append(id).append('\t').append(handle).append('\n') }
                },
            )
        }
    }

    private fun refreshFlagged() {
        val list = blocklist
        if (list.isEmpty()) return
        _flagged.value = uploaders.entries
            .filter { it.value.isNotEmpty() && it.value in list }
            .map { it.key }
            .toSet()
    }

    private fun uploaderOf(videoId: String): String? = runCatching {
        val request = Request.Builder()
            .url("https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/watch?v=$videoId")
            .build()
        oembedClient.newCall(request).execute().use { response ->
            when {
                response.isSuccessful -> handleOf(
                    json.parseToJsonElement(response.body.string()).jsonObject["author_url"]?.jsonPrimitive?.contentOrNull,
                )
                response.code in setOf(400, 401, 403, 404) -> ""
                else -> null
            }
        }
    }.getOrNull()

    /** The lowercased handle in an oEmbed `author_url`, or "" for a channel-id URL (a Topic channel). */
    internal fun handleOf(authorUrl: String?): String =
        authorUrl?.substringAfter("/@", "")?.substringBefore('/')?.let(::percentDecode)?.lowercase().orEmpty()

    /** AiSList's text: one `@handle` per line, `!` starting a comment. */
    internal fun parseBlocklist(text: String): Set<String> =
        text.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("@") }
            .map { it.removePrefix("@").lowercase() }
            .toHashSet()

    private fun percentDecode(text: String): String {
        if ('%' !in text) return text
        val bytes = ArrayList<Byte>(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '%' && i + 2 <= text.lastIndex) {
                val value = text.substring(i + 1, i + 3).toIntOrNull(16)
                if (value != null) {
                    bytes += value.toByte()
                    i += 3
                    continue
                }
            }
            c.toString().encodeToByteArray().forEach { bytes += it }
            i++
        }
        return bytes.toByteArray().decodeToString()
    }

    private const val TAG = "AiSongs"
    private const val LIST_URL = "https://raw.githubusercontent.com/Override92/AiSList/main/AiSList/aislist_blocklist.txt"
    private const val DIRECTORY = "ai_filter"
    private const val LIST_FILE = "aislist_blocklist.txt"
    private const val UPLOADERS_FILE = "uploaders.tsv"
    private const val ETAG_FILE = "aislist_blocklist.etag"
    private const val LIST_CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000
    private const val LOOKUP_CONCURRENCY = 8
    private const val KEEP_WAIT_MS = 4_000L
}
