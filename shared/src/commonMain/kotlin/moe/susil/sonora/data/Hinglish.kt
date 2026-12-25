package moe.susil.sonora.data

/**
 * Transliterates Devanagari Hindi text to search-friendly Hinglish:
 * e.g. "तू मिल जाए" -> "tu mil jaye", "धड़कन" -> "dhadkan".
 * Non-Devanagari text passes through untouched.
 */
object Hinglish {
    private val consonants = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh",
        'ष' to "sh", 'स' to "s", 'ह' to "h",
        '\u0958' to "q", '\u0959' to "kh", '\u095A' to "gh", '\u095B' to "z",
        '\u095C' to "d", '\u095D' to "dh", '\u095E' to "f", '\u095F' to "y",
    )

    private val nukta = mapOf(
        'क' to "q", 'ख' to "kh", 'ग' to "gh", 'ज' to "z", 'ड' to "d", 'ढ' to "dh", 'फ' to "f",
    )

    private val vowels = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u",
        'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o",
    )

    private val signs = mapOf(
        'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'ृ' to "ri",
        'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॅ' to "e", 'ॉ' to "o",
    )

    private const val VIRAMA = '्'
    private const val NUKTA = '\u093C'

    private class Syllable(val onset: String, var vowel: String, val inherent: Boolean, var coda: String = "")

    fun of(text: String): String {
        if (text.none { it in 'ऀ'..'ॿ' }) return text
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            if (text[i] !in 'ऀ'..'ॿ') {
                out.append(text[i++])
                continue
            }
            val start = i
            while (i < text.length && text[i] in 'ऀ'..'ॿ') i++
            out.append(word(text.substring(start, i)))
        }
        return out.toString()
    }

    private fun word(word: String): String {
        val syllables = mutableListOf<Syllable>()
        val passthrough = StringBuilder()
        var i = 0
        fun consonant(): String? {
            val c = word.getOrNull(i) ?: return null
            val base = consonants[c] ?: return null
            i++
            if (word.getOrNull(i) == NUKTA) {
                i++
                return nukta[c] ?: base
            }
            return base
        }
        while (i < word.length) {
            val c = word[i]
            when {
                c in consonants -> {
                    var onset = consonant()!!
                    while (word.getOrNull(i) == VIRAMA && word.getOrNull(i + 1)?.let { it in consonants } == true) {
                        i++
                        onset += consonant()!!
                    }
                    val sign = word.getOrNull(i)
                    when {
                        sign == VIRAMA -> { i++; syllables += Syllable(onset, "", inherent = false) }
                        sign != null && sign in signs -> { i++; syllables += Syllable(onset, signs.getValue(sign), inherent = false) }
                        else -> syllables += Syllable(onset, "a", inherent = true)
                    }
                }
                c in vowels -> {
                    i++
                    val glide = c == 'ए' && syllables.lastOrNull()?.vowel?.isNotEmpty() == true
                    syllables += Syllable(
                        if (glide) "y" else "",
                        vowels.getValue(c).let { if (glide) "e" else it },
                        inherent = false,
                    )
                }
                c == 'ं' || c == 'ँ' -> { i++; syllables.lastOrNull()?.let { it.coda += "\u0000" } }
                c == 'ः' -> { i++; syllables.lastOrNull()?.let { it.coda += "h" } }
                c in '०'..'९' -> { i++; syllables += Syllable("", "", inherent = false, coda = ('0' + (c - '०')).toString()) }
                else -> { i++; passthrough.append(if (c == '।' || c == '॥') "." else "") }
            }
        }

        val last = syllables.lastIndex
        var k = last
        while (k >= 0) {
            val s = syllables[k]
            val drop = s.inherent && s.coda.isEmpty() && when (k) {
                last -> k > 0
                0 -> false
                else -> syllables[k + 1].vowel.isNotEmpty() && syllables[k - 1].coda.isEmpty()
            }
            if (drop) {
                s.vowel = ""
                k -= 2
            } else {
                k--
            }
        }

        return buildString {
            syllables.forEachIndexed { index, s ->
                append(s.onset).append(s.vowel)
                val next = syllables.getOrNull(index + 1)?.onset?.firstOrNull()
                append(s.coda.replace("\u0000", if (next == 'p' || next == 'b' || next == 'm') "m" else "n"))
            }
            append(passthrough)
        }
    }
}
