package moe.susil.sonora.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.text.Normalizer
import java.util.Locale

private val marks = Regex("\\p{M}+")
private val whitespace = Regex("\\s+")

private fun folded(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFKD).replace(marks, "").lowercase(Locale.ROOT)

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
