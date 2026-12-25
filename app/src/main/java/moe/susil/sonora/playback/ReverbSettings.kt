package moe.susil.sonora.playback

enum class ReverbPreset(val decayMs: Int, val preDelayMs: Int, val dampingHz: Int) {
    ROOM(600, 5, 6000), HALL(2200, 20, 4500), PLATE(1500, 0, 9000), CATHEDRAL(4000, 30, 3000)
}

data class ReverbSettings(
    val decayMs: Int = 2200,
    val preDelayMs: Int = 20,
    val dampingHz: Int = 4500,
    val mix: Float = 0.35f,
    val width: Float = 1f,
) {
    fun clamped() = copy(
        decayMs = decayMs.coerceIn(200, 6000),
        preDelayMs = preDelayMs.coerceIn(0, 200),
        dampingHz = dampingHz.coerceIn(1000, 16000),
        mix = if (mix.isFinite()) mix.coerceIn(0f, 1f) else 0.35f,
        width = if (width.isFinite()) width.coerceIn(0f, 1f) else 1f,
    )
    fun withPreset(preset: ReverbPreset) = copy(
        decayMs = preset.decayMs, preDelayMs = preset.preDelayMs, dampingHz = preset.dampingHz,
    )
    val preset get() = ReverbPreset.entries.firstOrNull {
        it.decayMs == decayMs && it.preDelayMs == preDelayMs && it.dampingHz == dampingHz
    }
    fun encode() = "$decayMs,$preDelayMs,$dampingHz,$mix,$width"

    companion object {
        val DEFAULT = ReverbSettings()
        fun decode(value: String?): ReverbSettings {
            val parts = value.orEmpty().split(',')
            return ReverbSettings(
                parts.getOrNull(0)?.toIntOrNull() ?: DEFAULT.decayMs,
                parts.getOrNull(1)?.toIntOrNull() ?: DEFAULT.preDelayMs,
                parts.getOrNull(2)?.toIntOrNull() ?: DEFAULT.dampingHz,
                parts.getOrNull(3)?.toFloatOrNull() ?: DEFAULT.mix,
                parts.getOrNull(4)?.toFloatOrNull() ?: DEFAULT.width,
            ).clamped()
        }
    }
}
