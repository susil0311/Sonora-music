package moe.susil.sonora.playback

/** Index only requested cache families in one pass, including nested '#' bases. */
internal fun cacheKeysByBase(
    keys: Iterable<String>,
    bases: Set<String>,
): Map<String, List<String>> {
    if (bases.isEmpty()) return emptyMap()
    val result = HashMap<String, MutableList<String>>()
    for (key in keys) {
        if (key in bases) result.getOrPut(key) { ArrayList() }.add(key)
        var separator = key.indexOf('#')
        while (separator >= 0) {
            val base = key.substring(0, separator)
            if (base in bases) result.getOrPut(base) { ArrayList() }.add(key)
            separator = key.indexOf('#', separator + 1)
        }
    }
    return result
}
