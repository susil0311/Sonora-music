package moe.susil.sonora.ui

import moe.susil.sonora.data.model.SearchResult
import moe.susil.sonora.data.model.MusicSearch

private val variants = Regex("""(?i)(?<![\p{L}\d])(lo[ -]?fi|8d|16d|remix(?:es)?|dj|edits?|covers?|slowed|reverb|mashup|bhajans?|live|sped up)(?![\p{L}\d])""")

private fun keywords(text: String) = variants.findAll(text).map {
    it.value.lowercase().replace("-", "").replace(" ", "").replace("remixes", "remix").removeSuffix("s")
}.toSet()

internal fun wantsVideos(query: String) = variants.containsMatchIn(query)

internal fun discoveryRows(query: String, rows: List<SearchResult>, extra: List<SearchResult>): List<SearchResult> {
    val ids = mutableSetOf<String>()
    val intent = keywords(query)
    fun track(row: SearchResult) = when (row) {
        is SearchResult.Track -> row.song
        is SearchResult.TopTrack -> row.song
        is SearchResult.Browse -> null
    }
    val base = rows.filter { row -> track(row)?.let { ids.add(it.videoId) } ?: true }
    val additions = extra.filterIsInstance<SearchResult.Track>().filter { it.song.isVideo && ids.add(it.song.videoId) }.take(8)
    if (intent.isEmpty()) {
        val match = MusicSearch(query)
        val all = base + additions
        val exact = all.firstOrNull { row -> track(row)?.let { match.exact(it.title) } == true }
        if (exact is SearchResult.Track && base.none { it is SearchResult.TopTrack }) {
            return listOf(exact) + all.filterNot { it === exact }
        }
        return all
    }
    // Preserve the provider's order within each tier and the promoted card at the head.
    val head = if (base.firstOrNull() is SearchResult.TopTrack) 1 else 0
    val (matches, rest) = (base.drop(head) + additions).partition { row ->
        track(row)?.let { song -> keywords(song.title).any { it in intent } } == true
    }
    return base.take(head) + matches + rest
}
