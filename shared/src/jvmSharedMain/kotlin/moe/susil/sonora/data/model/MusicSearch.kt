package moe.susil.sonora.data.model

import java.text.Normalizer
import java.util.Locale

private val separators = Regex("[^\\p{L}\\p{M}\\p{N}]+")
private val repeatedLetters = Regex("([a-z])\\1+")
private val tamilLetters = mapOf(
    'அ' to "a", 'ஆ' to "a", 'இ' to "i", 'ஈ' to "i", 'உ' to "u", 'ஊ' to "u",
    'எ' to "e", 'ஏ' to "e", 'ஐ' to "ai", 'ஒ' to "o", 'ஓ' to "o", 'ஔ' to "au",
)
private val consonants = mapOf(
    'க' to "k", 'ங' to "ng", 'ச' to "ch", 'ஞ' to "nj", 'ட' to "t", 'ண' to "n",
    'த' to "th", 'ந' to "n", 'ப' to "p", 'ம' to "m", 'ய' to "y", 'ர' to "r",
    'ல' to "l", 'வ' to "v", 'ழ' to "zh", 'ள' to "l", 'ற' to "r", 'ன' to "n",
    'ஜ' to "j", 'ஷ' to "sh", 'ஸ' to "s", 'ஹ' to "h", 'ஶ' to "sh",
)
private val marks = mapOf(
    'ா' to "a", 'ி' to "i", 'ீ' to "i", 'ு' to "u", 'ூ' to "u", 'ெ' to "e",
    'ே' to "e", 'ை' to "ai", 'ொ' to "o", 'ோ' to "o", 'ௌ' to "au", '்' to "",
)

private fun String.cleanMusicText() =
    Normalizer.normalize(this, Normalizer.Form.NFC).lowercase(Locale.ROOT).replace(separators, " ").trim()

private fun String.hasTamil() = any { it in '\u0B80'..'\u0BFF' }

// Approximate spelling is only used across scripts. Keep native title and ID comparisons exact.
private fun String.phoneticText(): String = buildString {
    var index = 0
    while (index < this@phoneticText.length) {
        val letter = this@phoneticText[index++]
        val consonant = consonants[letter]
        if (consonant == null) append(tamilLetters[letter] ?: letter.toString())
        else {
            append(consonant)
            val mark = this@phoneticText.getOrNull(index)?.let { marks[it] }
            if (mark != null) index++
            append(mark ?: "a")
        }
    }
}.replace("chch", "ch").replace("thth", "th").replace(repeatedLetters, "$1").replace("dh", "th").replace("g", "k").replace("b", "p")

class MusicSearch(query: String) {
    private val text = query.cleanMusicText()
    private val terms = text.split(' ').filter { it.isNotEmpty() }
    private val compact = text.replace(" ", "")
    private val tamil = text.hasTamil()
    private val phonetic = text.phoneticText()
    private val sounds = phonetic.split(' ')

    fun exact(title: String): Boolean {
        if (compact.isEmpty()) return false
        val candidate = title.cleanMusicText()
        return candidate.replace(" ", "") == compact ||
            (candidate.hasTamil() != tamil && candidate.phoneticText() == phonetic)
    }

    fun matches(value: String): Boolean {
        val candidate = value.cleanMusicText()
        if (terms.isEmpty()) return false
        if (terms.all { it in candidate }) return true
        if (!tamil && !candidate.hasTamil()) return false
        val folded = candidate.phoneticText()
        return sounds.all { it in folded }
    }
}
