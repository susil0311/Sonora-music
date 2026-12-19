package moe.susil.sonora.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.text.Normalizer
import java.util.Locale

private val whitespace = Regex("\\s+")

private fun folded(text: String): String {
    val normalized = Normalizer.normalize(text, Normalizer.Form.NFKD)
    return buildString {
        var latin = false
        var offset = 0
        while (offset < normalized.length) {
            val cp = normalized.codePointAt(offset)
            val type = Character.getType(cp)
            val mark = type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt()
            if (!mark) latin = Character.UnicodeScript.of(cp) == Character.UnicodeScript.LATIN
            if (!mark || !latin) appendCodePoint(cp)
            offset += Character.charCount(cp)
        }
    }.lowercase(Locale.ROOT)
}

/** One normalized copy per row for the lifetime of a nonblank search. */
class PlaylistSearchIndex<T>(private val items: List<T>, name: (T) -> String) {
    private val titles = items.map { folded(name(it)) }

    fun find(query: String): List<T> {
        val words = folded(query).split(whitespace).filter { it.isNotEmpty() }
        if (words.isEmpty()) return items
        return items.filterIndexed { index, _ -> words.all { it in titles[index] } }
    }
}

@Composable
fun <T> rememberFilteredPlaylists(items: List<T>, query: String, name: (T) -> String): List<T> {
    if (query.isBlank()) return items
    val index = remember(items, name) { PlaylistSearchIndex(items, name) }
    return remember(index, query) { index.find(query) }
}
