package moe.susil.sonora.ui.player

/** Indic scripts need extra vertical room for vowel signs and stacked marks. */
internal fun needsIndicLyricSpacing(text: String): Boolean =
    text.any { it.code in 0x0900..0x0DFF }

/** Preserve the chosen text size and any already generous line height. */
internal fun readableLyricLineHeight(text: String, fontSizeSp: Float, baseHeightSp: Float): Float =
    if (needsIndicLyricSpacing(text)) maxOf(baseHeightSp, fontSizeSp * 1.45f) else baseHeightSp
