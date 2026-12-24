package moe.susil.sonora.ui.player

/** Indic scripts need extra vertical room for vowel signs and stacked marks. */
internal fun needsIndicLyricSpacing(text: String): Boolean =
    text.any { it.code in 0x0900..0x0DFF }

/** Preserve the chosen text size and any already generous line height. */
internal fun readableLyricLineHeight(text: String, fontSizeSp: Float, baseHeightSp: Float): Float {
    // Tamil still gets extra room for vowel marks, but a tighter rhythm
    // than other Indic scripts. Never reduce an already generous line box.
    val factor = when {
        text.any { it.code in 0x0900..0x0DFF && it.code !in 0x0B80..0x0BFF } -> 1.45f
        text.any { it.code in 0x0B80..0x0BFF } -> 1.35f
        else -> return baseHeightSp
    }
    return maxOf(baseHeightSp, fontSizeSp * factor)
}
