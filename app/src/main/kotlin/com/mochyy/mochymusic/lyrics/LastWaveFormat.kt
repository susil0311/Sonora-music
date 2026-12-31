package com.mochyy.mochymusic.lyrics

import kotlinx.serialization.json.*

// Sonora's standard parser accepts an LRC line followed by <word:startSeconds:endSeconds|...>.
internal object LastWaveFormat {
    private fun JsonObject.ms(key: String) = (get(key) as? JsonPrimitive)?.longOrNull?.takeIf { it in 0L..5_999_999L }
    private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.takeIf { it.isString }
        ?.content?.replace('\n', ' ')?.replace('\r', ' ')?.trim().orEmpty()

    fun decode(payload: String, duration: Int): String {
        val root = Json.parseToJsonElement(payload) as? JsonObject ?: return ""
        val length = (root["durationMs"] as? JsonPrimitive)?.longOrNull ?: 0L
        if (length > 0 && duration > 0 && kotlin.math.abs(length - duration * 1000L) > 5000L) return ""
        val lines = root["lines"] as? JsonArray ?: return ""
        return buildString {
            for (index in lines.indices) {
                val line = lines[index] as? JsonObject ?: continue
                val start = line.ms("start") ?: continue
                val text = line.text("text")
                if (text.isBlank() || (duration > 0 && start > duration * 1000L + 5000L)) continue
                if (isNotEmpty()) append('\n')
                append('[').append((start / 60000).toString().padStart(2, '0')).append(':')
                append((start / 1000 % 60).toString().padStart(2, '0')).append('.')
                append((start % 1000).toString().padStart(3, '0')).append(']')
                val voice = line.text("vocalist")
                if (voice == "v1" || voice == "v2") append("{agent:").append(voice).append('}')
                if ((line["isBg"] as? JsonPrimitive)?.booleanOrNull == true) append("{bg}")
                append(text)
                val next = (lines.getOrNull(index + 1) as? JsonObject)?.ms("start")
                val end = line.ms("end") ?: next ?: length.takeIf { it > start }
                val timing = words(line["words"] as? JsonArray ?: continue, end)
                if (timing != null) append("\n<").append(timing).append('>')
            }
        }
    }

    // Drop just the word layer if delimiters or invalid timing would corrupt the line.
    private fun words(parts: JsonArray, lineEnd: Long?): String? {
        if (parts.isEmpty()) return null
        var previous = -1L
        val result = StringBuilder()
        for (i in parts.indices) {
            val word = parts[i] as? JsonObject ?: return null
            val token = word.text("text")
            if (token.isBlank()) continue
            if (token.any { it == '|' || it == ':' || it == '<' || it == '>' }) return null
            val start = word.ms("start") ?: return null
            val end = word.ms("end") ?: (parts.getOrNull(i + 1) as? JsonObject)?.ms("start") ?: lineEnd ?: return null
            if (start < previous || end <= start || end > 6_000_000L) return null
            if (result.isNotEmpty()) result.append('|')
            result.append(token).append(':').append(start / 1000.0).append(':').append(end / 1000.0)
            previous = start
        }
        return result.toString().ifEmpty { null }
    }
}
