package moe.susil.sonora.data.sources

import moe.susil.sonora.data.model.Song

/**
 * Direct catalogue results, interleaved in source-priority order, followed by
 * the metadata-only candidates of the recording-lookup extension.
 *
 * The latter retain their original track keys and never claim a quality level.
 * Playback can therefore try the enabled sources and still fall back to the
 * exact originally selected track instead of treating a guessed ID as a pin.
 */
internal fun mergeAddonSearchRows(
    catalogueRows: List<List<Song>>,
    lookupRows: List<Song>,
): List<Song> = buildList {
    val longest = catalogueRows.maxOfOrNull { it.size } ?: 0
    for (index in 0 until longest) {
        catalogueRows.forEach { rows -> rows.getOrNull(index)?.let(::add) }
    }
    addAll(
        lookupRows.asSequence()
            .filter {
                !it.isVideo && it.videoId.isNotBlank() && it.title.isNotBlank() &&
                    it.artist.isNotBlank() && SourceTrackKeys.parse(it.videoId) == null
            }
            .distinctBy { it.videoId }
            .map { it.copy(sourceQuality = null, sourceHiRes = false) }
            .toList(),
    )
}
