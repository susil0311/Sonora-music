package moe.susil.sonora.playback

/** Metadata only: occurrences are never removed, even when their media IDs match. */
internal data class ShuffleIdentity(val trackId: String, val artist: String?)

/**
 * Start from a random permutation, then prefer less-recent tracks and avoid
 * consecutive artists where the next few candidates permit it. Bounded
 * lookahead keeps the work linear even for very large playlists.
 */
internal fun spreadShuffle(
    randomized: List<Int>,
    identities: List<ShuffleIdentity>,
    preceding: List<ShuffleIdentity> = emptyList(),
): List<Int> {
    val result = randomized.toMutableList()
    val recent = ArrayDeque<ShuffleIdentity>(4)
    preceding.takeLast(3).forEach(recent::addLast)
    fun score(candidate: ShuffleIdentity): Int {
        var cost = 0
        if (candidate.trackId.isNotBlank() && recent.any { it.trackId == candidate.trackId }) cost += 4
        val lastArtist = recent.lastOrNull()?.artist
        if (!lastArtist.isNullOrBlank() && candidate.artist?.equals(lastArtist, ignoreCase = true) == true) cost += 1
        return cost
    }
    for (i in result.indices) {
        var best = i
        var bestScore = score(identities[result[i]])
        if (bestScore > 0) {
            for (j in i + 1 until minOf(i + 17, result.size)) {
                val candidateScore = score(identities[result[j]])
                if (candidateScore < bestScore) {
                    best = j
                    bestScore = candidateScore
                    if (bestScore == 0) break
                }
            }
        }
        if (best != i) {
            val old = result[i]
            result[i] = result[best]
            result[best] = old
        }
        if (recent.size == 3) recent.removeFirst()
        recent.addLast(identities[result[i]])
    }
    return result
}
