package moe.susil.sonora.data.lyrics

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * The lyrics provider picked by hand in the player's lyrics drawer, per track,
 * persisted across restarts in its own compact TSV file (`videoId\tSOURCE`).
 */
object LyricsPicks {
    private const val MAX_PICKS = 2_000
    private val lock = Any()
    private val picks = LinkedHashMap<String, LyricsSource>()
    private var file: File? = null
    private val writes = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Bumped on every pick so outside observers (lock screen, downloads) stay in sync. */
    val version = MutableStateFlow(0)

    /** Reads saved picks from [path] and persists every subsequent pick there. */
    fun install(path: File) {
        val saved = runCatching { if (path.exists()) path.readText() else "" }.getOrDefault("")
        synchronized(lock) {
            file = path
            val sources = LyricsSource.entries.associateBy { it.name }
            saved.lineSequence().forEach { line ->
                val id = line.substringBefore('\t')
                val source = sources[line.substringAfter('\t', "")]
                if (id.isNotEmpty() && source != null && id !in picks) picks[id] = source
            }
        }
    }

    operator fun get(videoId: String): LyricsSource? = synchronized(lock) { picks[videoId] }

    operator fun set(videoId: String, source: LyricsSource) {
        synchronized(lock) {
            picks.remove(videoId)
            picks[videoId] = source
            while (picks.size > MAX_PICKS) picks.remove(picks.keys.first())
        }
        version.update { it + 1 }
        val target = synchronized(lock) { file } ?: return
        writes.launch {
            val snapshot = synchronized(lock) {
                picks.entries.joinToString("\n") { "${it.key}\t${it.value.name}" }
            }
            runCatching {
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile, "${target.name}.tmp")
                tmp.writeText(snapshot)
                if (!tmp.renameTo(target)) {
                    target.writeText(snapshot)
                    tmp.delete()
                }
            }
        }
    }
}
