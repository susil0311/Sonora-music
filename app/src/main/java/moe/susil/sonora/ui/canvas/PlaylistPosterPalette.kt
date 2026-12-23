package moe.susil.sonora.ui.canvas

import android.graphics.Bitmap
import android.util.LruCache
import androidx.palette.graphics.Palette
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ExtractedArtworkColors(
    val dominant: Int,
    val vibrant: Int,
    val muted: Int,
    val darkMuted: Int,
    val lightVibrant: Int,
    val isLightArtwork: Boolean,
) {
    val displaySwatches: List<Int>
        get() = listOf(dominant, vibrant, muted, lightVibrant, darkMuted).distinct()
}

data class PlaylistPosterPalette(
    val dominant: Int,
    val vibrant: Int,
    val muted: Int,
    val ambientTop: Int,
    val ambientMid: Int,
    val ambientBottom: Int,
    val radialGlow: Int,
    val surface: Int,
    val surfaceElevated: Int,
    val border: Int,
    val accent: Int,
    val onAccent: Int,
    val primaryText: Int,
    val secondaryText: Int,
    val mutedText: Int,
    val divider: Int,
    val isDarkBackground: Boolean,
    val useLightLogo: Boolean,
    val vinylLabel: Int,
)

private val DEFAULT_ARTWORK_COLORS = ExtractedArtworkColors(
    dominant = 0xFF282038.toInt(),
    vibrant = 0xFFFA2D48.toInt(),
    muted = 0xFF5D536B.toInt(),
    darkMuted = 0xFF171320.toInt(),
    lightVibrant = 0xFFFF8A9B.toInt(),
    isLightArtwork = false,
)

private object PosterPaletteCache {
    private val cache = LruCache<String, ExtractedArtworkColors>(64)

    fun get(key: String): ExtractedArtworkColors? = cache.get(key)
    fun put(key: String, value: ExtractedArtworkColors) {
        cache.put(key, value)
    }
}

/**
 * Extracts deterministic tonal swatches from [bitmap] using AndroidX [Palette],
 * cached by [cacheKey] so repeated style/ratio edits avoid re-quantizing.
 */
fun extractArtworkColors(bitmap: Bitmap?, cacheKey: String? = null): ExtractedArtworkColors {
    if (bitmap == null) return DEFAULT_ARTWORK_COLORS
    val effectiveKey = cacheKey?.takeIf { it.isNotBlank() }
        ?: "bmp_${bitmap.width}x${bitmap.height}_${sampleSignature(bitmap)}"
    PosterPaletteCache.get(effectiveKey)?.let { return it }

    val palette = runCatching {
        Palette.from(bitmap).maximumColorCount(24).generate()
    }.getOrNull() ?: return DEFAULT_ARTWORK_COLORS

    val swatches = palette.swatches.sortedByDescending { it.population }
    if (swatches.isEmpty()) return DEFAULT_ARTWORK_COLORS

    val dominant = palette.dominantSwatch?.rgb ?: swatches.first().rgb
    val vibrant = palette.vibrantSwatch?.rgb
        ?: swatches.maxByOrNull { swatch ->
            val hsl = argbToHsl(swatch.rgb)
            hsl[1] * sqrt(swatch.population.toFloat())
        }?.rgb
        ?: dominant
    val muted = palette.mutedSwatch?.rgb ?: tuneHsl(dominant, satFactor = 0.65f, minL = 0.30f, maxL = 0.56f)
    val darkMuted = palette.darkMutedSwatch?.rgb ?: tuneHsl(dominant, satFactor = 0.72f, minL = 0.08f, maxL = 0.22f)
    val lightVibrant = palette.lightVibrantSwatch?.rgb ?: tuneHsl(vibrant, satFactor = 0.90f, minL = 0.58f, maxL = 0.78f)
    val averageLuminance = estimateAverageLuminance(bitmap)

    val extracted = ExtractedArtworkColors(
        dominant = normalizeChroma(dominant),
        vibrant = normalizeChroma(vibrant, minSat = 0.28f),
        muted = normalizeChroma(muted, maxSat = 0.65f),
        darkMuted = tuneHsl(darkMuted, satFactor = 0.80f, minL = 0.08f, maxL = 0.20f),
        lightVibrant = tuneHsl(lightVibrant, satFactor = 0.95f, minL = 0.56f, maxL = 0.80f),
        isLightArtwork = averageLuminance > 0.42,
    )
    PosterPaletteCache.put(effectiveKey, extracted)
    return extracted
}

/**
 * Pure Kotlin palette synthesis supporting all 6 color modes across all 4 poster styles.
 * Deterministic and directly testable without Android framework dependencies.
 */
fun buildPosterPalette(
    extracted: ExtractedArtworkColors,
    style: PlaylistPosterStyle,
    colorMode: PlaylistColorMode,
    appDarkTheme: Boolean,
    customColorArgb: Int = PlaylistPosterConfig.DEFAULT_CUSTOM_COLOR_ARGB,
): PlaylistPosterPalette {
    val isDark = when (colorMode) {
        PlaylistColorMode.DARK -> true
        PlaylistColorMode.LIGHT -> false
        PlaylistColorMode.SONORA_THEME -> appDarkTheme
        PlaylistColorMode.MONOCHROME -> when (style) {
            PlaylistPosterStyle.MINIMAL -> !extracted.isLightArtwork
            else -> true
        }
        PlaylistColorMode.CUSTOM -> relativeLuminance(customColorArgb) < 0.50
        PlaylistColorMode.ARTWORK -> when (style) {
            PlaylistPosterStyle.MINIMAL -> !extracted.isLightArtwork
            PlaylistPosterStyle.RETRO_VINYL -> false
            PlaylistPosterStyle.CINEMATIC, PlaylistPosterStyle.LIQUID_GLASS -> true
        }
    }

    val baseHue = when (colorMode) {
        PlaylistColorMode.ARTWORK -> extracted.dominant
        PlaylistColorMode.SONORA_THEME -> if (appDarkTheme) 0xFF141418.toInt() else 0xFFF5F4F8.toInt()
        PlaylistColorMode.DARK -> blendArgb(0xFF101015.toInt(), extracted.dominant, 0.20f)
        PlaylistColorMode.LIGHT -> blendArgb(0xFFF6F4F0.toInt(), extracted.muted, 0.10f)
        PlaylistColorMode.MONOCHROME -> if (isDark) 0xFF141416.toInt() else 0xFFF2F2F4.toInt()
        PlaylistColorMode.CUSTOM -> customColorArgb
    }

    val rawAccent = when (colorMode) {
        PlaylistColorMode.ARTWORK -> extracted.vibrant
        PlaylistColorMode.SONORA_THEME -> PlaylistPosterConfig.DEFAULT_CUSTOM_COLOR_ARGB
        PlaylistColorMode.DARK -> extracted.lightVibrant
        PlaylistColorMode.LIGHT -> tuneHsl(extracted.vibrant, satFactor = 0.95f, minL = 0.34f, maxL = 0.50f)
        PlaylistColorMode.MONOCHROME -> if (isDark) 0xFFEAEAEB.toInt() else 0xFF1C1C1E.toInt()
        PlaylistColorMode.CUSTOM -> tuneHsl(customColorArgb, satFactor = 1.05f, minL = if (isDark) 0.56f else 0.34f, maxL = if (isDark) 0.78f else 0.50f)
    }

    val ambientTop: Int
    val ambientMid: Int
    val ambientBottom: Int
    val radialGlow: Int
    val surface: Int
    val surfaceElevated: Int

    when (colorMode) {
        PlaylistColorMode.MONOCHROME -> {
            if (isDark) {
                ambientTop = 0xFF232327.toInt()
                ambientMid = 0xFF151518.toInt()
                ambientBottom = 0xFF0D0D10.toInt()
                radialGlow = 0xFF3A3A40.toInt()
                surface = withAlpha(0xFFFFFFFF.toInt(), 18)
                surfaceElevated = withAlpha(0xFFFFFFFF.toInt(), 28)
            } else {
                ambientTop = 0xFFF8F8FA.toInt()
                ambientMid = 0xFFF1F1F4.toInt()
                ambientBottom = 0xFFE6E6EA.toInt()
                radialGlow = 0xFFFFFFFF.toInt()
                surface = withAlpha(0xFF000000.toInt(), 12)
                surfaceElevated = withAlpha(0xFFFFFFFF.toInt(), 196)
            }
        }
        PlaylistColorMode.SONORA_THEME -> {
            if (isDark) {
                ambientTop = 0xFF1A151D.toInt()
                ambientMid = 0xFF111116.toInt()
                ambientBottom = 0xFF0B0B0E.toInt()
                radialGlow = 0xFF4A1826.toInt()
                surface = withAlpha(0xFFFFFFFF.toInt(), 16)
                surfaceElevated = withAlpha(0xFFFFFFFF.toInt(), 26)
            } else {
                ambientTop = 0xFFF9F7FA.toInt()
                ambientMid = 0xFFF2F0F5.toInt()
                ambientBottom = 0xFFE8E5EC.toInt()
                radialGlow = 0xFFFFE5EA.toInt()
                surface = withAlpha(0xFF1A161F.toInt(), 12)
                surfaceElevated = withAlpha(0xFFFFFFFF.toInt(), 210)
            }
        }
        else -> {
            if (isDark) {
                val darkSeed = when (colorMode) {
                    PlaylistColorMode.CUSTOM -> tuneHsl(customColorArgb, satFactor = 0.72f, minL = 0.14f, maxL = 0.24f)
                    else -> tuneHsl(baseHue, satFactor = 0.72f, minL = 0.16f, maxL = 0.28f)
                }
                val deepTone = tuneHsl(darkSeed, satFactor = 0.55f, minL = 0.08f, maxL = 0.14f)
                val richGlow = when (colorMode) {
                    PlaylistColorMode.CUSTOM -> tuneHsl(customColorArgb, satFactor = 0.85f, minL = 0.34f, maxL = 0.50f)
                    else -> tuneHsl(extracted.vibrant, satFactor = 0.75f, minL = 0.28f, maxL = 0.46f)
                }
                ambientTop = blendArgb(darkSeed, richGlow, 0.24f)
                ambientMid = blendArgb(darkSeed, deepTone, 0.58f)
                ambientBottom = blendArgb(deepTone, 0xFF0A0A0E.toInt(), 0.34f)
                radialGlow = richGlow
                surface = withAlpha(blendArgb(darkSeed, 0xFFFFFFFF.toInt(), 0.20f), 135)
                surfaceElevated = withAlpha(blendArgb(richGlow, 0xFFFFFFFF.toInt(), 0.32f), 115)
            } else {
                val warmPaper = if (style == PlaylistPosterStyle.RETRO_VINYL) {
                    blendArgb(0xFFF3ECE1.toInt(), baseHue, 0.08f)
                } else {
                    blendArgb(0xFFF6F5F8.toInt(), baseHue, 0.10f)
                }
                val softShade = if (style == PlaylistPosterStyle.RETRO_VINYL) {
                    blendArgb(0xFFE7DDD0.toInt(), baseHue, 0.12f)
                } else {
                    blendArgb(0xFFE9E7EE.toInt(), baseHue, 0.14f)
                }
                ambientTop = blendArgb(warmPaper, 0xFFFFFFFF.toInt(), 0.35f)
                ambientMid = warmPaper
                ambientBottom = softShade
                radialGlow = blendArgb(rawAccent, 0xFFFFFFFF.toInt(), 0.72f)
                surface = withAlpha(0xFFFFFFFF.toInt(), 180)
                surfaceElevated = withAlpha(0xFFFFFFFF.toInt(), 218)
            }
        }
    }

    val referenceBg = blendArgb(ambientMid, ambientBottom, 0.45f)
    val inkTarget = if (isDark) 0xFFF7F7FA.toInt() else 0xFF141418.toInt()
    val secondaryRaw = if (isDark) 0xFFD0CED6.toInt() else 0xFF474650.toInt()
    val mutedRaw = if (isDark) 0xFFA7A4B0.toInt() else 0xFF6A6874.toInt()

    val primaryText = ensureContrast(inkTarget, referenceBg, minRatio = 7.0)
    val secondaryText = ensureContrast(secondaryRaw, referenceBg, minRatio = 4.6)
    val mutedText = ensureContrast(mutedRaw, referenceBg, minRatio = 4.5)
    val accent = ensureContrast(rawAccent, referenceBg, minRatio = 3.6)
    val onAccent = if (relativeLuminance(accent) > 0.44) 0xFF111114.toInt() else 0xFFFFFFFF.toInt()

    val divider = if (isDark) withAlpha(primaryText, 38) else withAlpha(primaryText, 32)
    val border = if (isDark) withAlpha(0xFFFFFFFF.toInt(), 52) else withAlpha(0xFF000000.toInt(), 28)
    val vinylLabel = if (colorMode == PlaylistColorMode.MONOCHROME) {
        0xFFD8D8DD.toInt()
    } else {
        tuneHsl(rawAccent, satFactor = 0.85f, minL = 0.42f, maxL = 0.56f)
    }

    return PlaylistPosterPalette(
        dominant = extracted.dominant,
        vibrant = extracted.vibrant,
        muted = extracted.muted,
        ambientTop = ambientTop,
        ambientMid = ambientMid,
        ambientBottom = ambientBottom,
        radialGlow = radialGlow,
        surface = surface,
        surfaceElevated = surfaceElevated,
        border = border,
        accent = accent,
        onAccent = onAccent,
        primaryText = primaryText,
        secondaryText = secondaryText,
        mutedText = mutedText,
        divider = divider,
        isDarkBackground = isDark,
        useLightLogo = relativeLuminance(ambientBottom) < 0.45,
        vinylLabel = vinylLabel,
    )
}

fun relativeLuminance(argb: Int): Double {
    fun linear(channel: Int): Double {
        val srgb = (channel and 0xFF) / 255.0
        return if (srgb <= 0.04045) srgb / 12.92 else ((srgb + 0.055) / 1.055).pow(2.4)
    }
    val r = linear((argb ushr 16) and 0xFF)
    val g = linear((argb ushr 8) and 0xFF)
    val b = linear(argb and 0xFF)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

fun contrastRatio(fgArgb: Int, bgArgb: Int): Double {
    val l1 = relativeLuminance(fgArgb)
    val l2 = relativeLuminance(bgArgb)
    val bright = max(l1, l2)
    val dark = min(l1, l2)
    return (bright + 0.05) / (dark + 0.05)
}

fun ensureContrast(foreground: Int, background: Int, minRatio: Double = 4.5): Int {
    if (contrastRatio(foreground, background) >= minRatio) return foreground
    val target = if (relativeLuminance(background) < 0.45) 0xFFFFFFFF.toInt() else 0xFF101014.toInt()
    var step = 0.08f
    while (step <= 1.0f) {
        val candidate = blendArgb(foreground, target, step)
        if (contrastRatio(candidate, background) >= minRatio) return candidate
        step += 0.08f
    }
    return target
}

fun blendArgb(from: Int, to: Int, ratio: Float): Int {
    val t = ratio.coerceIn(0f, 1f)
    val inv = 1f - t
    val a = (((from ushr 24) and 0xFF) * inv + ((to ushr 24) and 0xFF) * t).roundToInt()
    val r = (((from ushr 16) and 0xFF) * inv + ((to ushr 16) and 0xFF) * t).roundToInt()
    val g = (((from ushr 8) and 0xFF) * inv + ((to ushr 8) and 0xFF) * t).roundToInt()
    val b = ((from and 0xFF) * inv + (to and 0xFF) * t).roundToInt()
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

fun withAlpha(argb: Int, alpha: Int): Int =
    (argb and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

fun argbToHsl(argb: Int): FloatArray {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val cMax = max(r, max(g, b))
    val cMin = min(r, min(g, b))
    val delta = cMax - cMin
    val l = (cMax + cMin) / 2f
    val s = if (delta == 0f) 0f else delta / (1f - abs(2f * l - 1f))
    val h = when {
        delta == 0f -> 0f
        cMax == r -> 60f * (((g - b) / delta) % 6f)
        cMax == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    return floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

fun hslToArgb(h: Float, s: Float, l: Float): Int {
    val hue = ((h % 360f) + 360f) % 360f
    val sat = s.coerceIn(0f, 1f)
    val lit = l.coerceIn(0f, 1f)
    val c = (1f - abs(2f * lit - 1f)) * sat
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = lit - c / 2f
    val (r1, g1, b1) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
    val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
    val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

private fun normalizeChroma(argb: Int, minSat: Float = 0.08f, maxSat: Float = 0.86f): Int {
    val hsl = argbToHsl(argb)
    hsl[1] = if (hsl[1] < 0.04f) hsl[1] else hsl[1].coerceIn(minSat, maxSat)
    hsl[2] = hsl[2].coerceIn(0.10f, 0.85f)
    return hslToArgb(hsl[0], hsl[1], hsl[2])
}

private fun tuneHsl(argb: Int, satFactor: Float, minL: Float, maxL: Float): Int {
    val hsl = argbToHsl(argb)
    hsl[1] = (hsl[1] * satFactor).coerceIn(0f, 0.88f)
    hsl[2] = hsl[2].coerceIn(minL, maxL)
    return hslToArgb(hsl[0], hsl[1], hsl[2])
}

private fun estimateAverageLuminance(bitmap: Bitmap): Double {
    val stepX = max(1, bitmap.width / 16)
    val stepY = max(1, bitmap.height / 16)
    var total = 0.0
    var count = 0
    var y = 0
    while (y < bitmap.height) {
        var x = 0
        while (x < bitmap.width) {
            total += relativeLuminance(bitmap.getPixel(x, y))
            count++
            x += stepX
        }
        y += stepY
    }
    return if (count == 0) 0.2 else total / count
}

internal fun sampleSignature(bitmap: Bitmap): Long {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return 0L
    val pts = listOf(
        0 to 0,
        w - 1 to 0,
        w / 2 to h / 2,
        0 to h - 1,
        w - 1 to h - 1,
    )
    var hash = 17L
    for ((px, py) in pts) {
        hash = hash * 31L + bitmap.getPixel(px.coerceIn(0, w - 1), py.coerceIn(0, h - 1)).toLong()
    }
    return hash
}
