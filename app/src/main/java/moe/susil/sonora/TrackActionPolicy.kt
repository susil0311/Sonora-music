package moe.susil.sonora

import moe.susil.sonora.data.model.LikeStatus

internal fun shouldSkipAfterDislike(
    previousStatus: LikeStatus,
    targetVideoId: String,
    currentVideoId: String?,
): Boolean = previousStatus != LikeStatus.DISLIKE && targetVideoId == currentVideoId

/**
 * [shown] keeps [page]'s own order: every entry is the page's, in the page's
 * sequence, though a search may have left some out. A sort breaks that, and
 * then the page snapshot can't stand in for the list on screen (#1141).
 */
internal fun inPageOrder(shown: List<String>, page: List<String>): Boolean {
    val rest = page.iterator()
    return shown.all { key -> rest.asSequence().any { it == key } }
}

/**
 * The tracks a release page's own menu can act on as they stand: all of them
 * once the page has loaded its last page, none while a continuation is still
 * to come. None makes the menu fetch the whole list itself, so Download, Play
 * Next and Add to Queue never stop at however far the page had scrolled in
 * (#1178).
 */
internal fun <T> loadedWhole(songs: List<T>, continuation: String?): List<T> =
    if (continuation == null) songs else emptyList()
