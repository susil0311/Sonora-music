package moe.susil.sonora.data.listentogether

import kotlinx.serialization.Serializable

@Serializable
internal data class NearbyHistoryEntry(val endedAtMs: Long, val elapsedMs: Long, val plays: Int, val listeners: Int, val favourite: String?)

data class SessionRecap(
    val elapsedMs: Long,
    val people: List<PartyMember>,
    val tracks: List<PartyTrack>,
    val plays: Int,
    val favourite: String?,
    val playCounts: Map<String, Int> = emptyMap(),
)

// Keep only track metadata for the listening recap.
internal class SessionStats {
    private val start = System.nanoTime()
    private val people = linkedMapOf<String, PartyMember>()
    private val tracks = linkedMapOf<String, PartyTrack>()
    private val counts = linkedMapOf<String, Int>()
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

    @Synchronized fun finish(): SessionRecap? {
        if (tracks.isEmpty()) return null
        return SessionRecap((System.nanoTime() - start) / 1_000_000, people.values.toList(), tracks.values.toList(),
            plays, counts.maxByOrNull { it.value }?.let { tracks[it.key]?.title }, counts.toMap())
    }
}
