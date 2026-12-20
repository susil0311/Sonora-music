package moe.susil.sonora.data.listentogether

import kotlinx.serialization.Serializable

@Serializable
data class PartySocial(
    val generation: String = "",
    val privateChat: Boolean = false,
    val democracy: Boolean = false,
    val pin: String = "",
    val question: String = "",
    val options: List<String> = emptyList(),
    val ballots: Map<String, String> = emptyMap(),
    val votes: Map<String, Map<String, Boolean>> = emptyMap(),
    val presence: Map<String, String> = emptyMap(),
    val pollId: String = "",
)

@Serializable
internal data class NearbyHistoryEntry(val endedAtMs: Long, val elapsedMs: Long, val plays: Int, val listeners: Int, val favourite: String?)

data class SessionRecap(
    val elapsedMs: Long,
    val people: List<PartyMember>,
    val tracks: List<PartyTrack>,
    val plays: Int,
    val favourite: String?,
    val moments: List<String>,
    val playCounts: Map<String, Int> = emptyMap(),
)

// Keep only track metadata for the recap. No message, lyric or DM bodies.
internal class SessionStats {
    private val start = System.nanoTime()
    private val people = linkedMapOf<String, PartyMember>()
    private val tracks = linkedMapOf<String, PartyTrack>()
    private val counts = linkedMapOf<String, Int>()
    private val reactions = mutableMapOf<String, Int>()
    private val moments = linkedMapOf<String, String>()
    private var last = ""
    private var plays = 0

    @Synchronized fun observe(playback: PartyPlayback, members: List<PartyMember>) {
        members.forEach { if (people.size < 100 || it.memberId in people) people[it.memberId] = it }
        val track = playback.track ?: return
        if (!playback.isPlaying || track.videoId == last) return
        last = track.videoId
        plays++
        if (tracks.size < 500 || last in tracks) {
            tracks[last] = track
            counts[last] = (counts[last] ?: 0) + 1
        }
    }

    @Synchronized fun record(event: Whisper, history: List<Whisper>) {
        when (event.kind) {
            "reaction" -> {
                val key = history.find { it.id == event.target }?.playing ?: last
                if (key in tracks && (event.target.isBlank() || event.by in event.reactions)) {
                    reactions[key] = (reactions[key] ?: 0) + 1
                }
            }
            "message", "lyric" -> if (event.position >= 0) {
                val sec = event.position / 1000
                moments[event.id] = "${event.title} · ${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
                if (moments.size > 3) moments.remove(moments.keys.first())
            }
            "delete" -> moments.remove(event.target)
        }
    }

    @Synchronized fun finish(): SessionRecap? {
        if (tracks.isEmpty()) return null
        return SessionRecap((System.nanoTime() - start) / 1_000_000, people.values.toList(), tracks.values.toList(),
            plays, reactions.maxByOrNull { it.value }?.let { tracks[it.key]?.title }, moments.values.toList(), counts.toMap())
    }
}
