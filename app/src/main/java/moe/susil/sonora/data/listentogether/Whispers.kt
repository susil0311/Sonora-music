package moe.susil.sonora.data.listentogether

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

@Serializable
data class Whisper(
    val id: String,
    val kind: String,
    val by: String = "",
    val name: String = "",
    val text: String = "",
    val target: String = "",
    val trackId: String = "",
    val title: String = "",
    val artist: String = "",
    val position: Long = -1,
    val burst: Boolean = false,
)

data class WhisperLog(
    val entries: List<Whisper> = emptyList(),
    val unreadIds: Set<String> = emptySet(),
) {
    val unread: Int get() = unreadIds.size
}

// One instance per membership. Reactions and typing never invalidate the player state.
class WhisperRoom {
    private val log = MutableStateFlow(WhisperLog())
    val history = log.asStateFlow()
    private val live = MutableSharedFlow<Whisper>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events = live.asSharedFlow()

    internal fun restore(entries: List<Whisper>) {
        log.update { old ->
            val recent = entries.takeLast(40)
            WhisperLog(recent, old.unreadIds.intersect(recent.map { it.id }.toSet()))
        }
    }

    internal fun receive(event: Whisper, me: String?) {
        when (event.kind) {
            "delete" -> log.update { old ->
                val kept = old.entries.filterNot { it.id == event.target }
                WhisperLog(kept, old.unreadIds - event.target)
            }
            "message", "lyric", "request" -> log.update { old ->
                if (old.entries.any { it.id == event.id }) return@update old
                val retained = if (old.entries.size == 40) old.unreadIds - old.entries.first().id else old.unreadIds
                WhisperLog((old.entries + event).takeLast(40), if (event.by == me) retained else retained + event.id)
            }
        }
        live.tryEmit(event)
    }

    fun markRead() = log.update { it.copy(unreadIds = emptySet()) }
}
