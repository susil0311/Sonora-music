package moe.susil.sonora.data.search

/** Speech results are plain search text; never dispatch interim transcripts. */
object VoiceSearchPolicy {
    const val MAX_QUERY_LENGTH = 256
    val languages = listOf(
        "en-IN" to "English (India)", "ta-IN" to "தமிழ்", "hi-IN" to "हिन्दी",
        "te-IN" to "తెలుగు", "ml-IN" to "മലയാളം", "kn-IN" to "ಕನ್ನಡ",
        "bn-IN" to "বাংলা", "mr-IN" to "मराठी", "gu-IN" to "ગુજરાતી",
        "pa-IN" to "ਪੰਜਾਬੀ", "ur-IN" to "اردو", "en-US" to "English (US)",
        "en-GB" to "English (UK)", "es-ES" to "Español", "fr-FR" to "Français",
        "de-DE" to "Deutsch", "ar-SA" to "العربية", "ja-JP" to "日本語",
        "ko-KR" to "한국어", "zh-CN" to "中文", "id-ID" to "Bahasa Indonesia",
    )

    private val tagPattern = Regex("[A-Za-z]{2,3}(?:-[A-Za-z0-9]{2,8}){0,3}")
    private val spaces = Regex("\\s+")

    fun validLanguage(tag: String?): String? =
        languages.firstOrNull { it.first.equals(tag, ignoreCase = true) }?.first

    fun primaryLanguage(explicit: String?, deviceTag: String): String =
        validLanguage(explicit) ?: deviceTag.takeIf { tagPattern.matches(it) } ?: "en-IN"

    // Android 14+ may switch languages if the installed recognition service
    // and downloaded models support it. Earlier services get the primary tag.
    fun candidates(explicit: String?, deviceTag: String): List<String> {
        validLanguage(explicit)?.let { return listOf(it) }
        return (listOf(primaryLanguage(null, deviceTag), "en-IN", "ta-IN", "hi-IN",
            "te-IN", "ml-IN", "kn-IN")).distinctBy { it.lowercase() }.take(7)
    }

    fun query(raw: String?): String? =
        raw?.trim()?.replace(spaces, " ")?.take(MAX_QUERY_LENGTH)?.trimEnd()
            ?.takeIf { it.isNotBlank() }
}
