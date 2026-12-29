package moe.susil.sonora.ui.screens

/**
 * What is typed into the field under the Settings title, and whether anything
 * on the screen has answered to it.
 *
 * A blank query matches everything, so the screen with the field untouched is
 * the screen as it was before there was a field. Rows ask [matches] as they
 * are composed; the empty state at the foot of the list reads [anyMatch] after
 * every group has had its turn, which is why this is made fresh on each pass
 * rather than remembered.
 */
internal class SettingsSearch(
    query: String,
    /** Drawing one category's page rather than the main one: its top bar names it. */
    val inPage: Boolean = false,
) {
    // Trimmed, because a trailing space is a typo rather than a search for
    // something ending in one — and on a phone keyboard it is one keystroke
    // away from every word typed.
    private val terms = query.trim().split(WORD_BREAK).filter(String::isNotEmpty)

    var anyMatch = false
        private set

    fun matches(vararg keywords: String?): Boolean {
        val hit = terms.all { term ->
            keywords.any { it?.contains(term, ignoreCase = true) == true }
        }
        if (hit) anyMatch = true
        return hit
    }
}

private val WORD_BREAK = Regex("\\s+")
