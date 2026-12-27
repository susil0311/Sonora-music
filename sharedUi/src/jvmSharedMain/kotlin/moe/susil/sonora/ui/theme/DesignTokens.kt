package moe.susil.sonora.ui.theme

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Visual design language selectable in Settings -> Appearance. */
enum class DesignStyle(val label: String) {
    MIDNIGHT("Midnight"),
    BRUTALIST("Brutalist"),
    MATERIAL_YOU("Material You"),
}

/**
 * Shared visual tokens for Sonora's design languages.
 *
 * [MidnightDesignTokens] preserves every dimension and color from [MidnightTokens];
 * [BrutalistDesignTokens] switches the app to sharp Industrial / TE (dark) and
 * Neo-Brutalist Paper (light) surfaces with optional glass only on floating chrome.
 */
@Immutable
data class SonoraDesignTokens(
    val style: DesignStyle,
    val artworkRadius: Dp,
    val thumbnailRadius: Dp,
    val cardRadius: Dp,
    val chromeRadius: Dp,
    val fieldRadius: Dp,
    val sheetRadius: Dp,
    val pillPercent: Int,
    val borderWidth: Dp,
    val hardShadowOffset: Dp,
    val disableBlur: Boolean,
    val accentDark: Color,
    val accentLight: Color,
    val shadowDark: Color,
    val shadowLight: Color,
    val quickMotionMs: Int,
    val standardMotionMs: Int,
    /** The dark-only industrial treatment; paper and Midnight retain their existing accents. */
    val mutedBrutalistAccents: Boolean = false,
    /** Use an ink-black backdrop specifically while the queue is on screen. */
    val pureBlackQueue: Boolean = false,
) {
    val isBrutalist: Boolean get() = style == DesignStyle.BRUTALIST
    val isMaterialYou: Boolean get() = style == DesignStyle.MATERIAL_YOU

    val artworkShape: Shape get() = RoundedCornerShape(artworkRadius)
    val thumbnailShape: Shape get() = RoundedCornerShape(thumbnailRadius)
    val cardShape: Shape get() = RoundedCornerShape(cardRadius)
    val chromeShape: Shape get() = RoundedCornerShape(chromeRadius)
    val fieldShape: Shape get() = RoundedCornerShape(fieldRadius)
    val pillShape: Shape get() = RoundedCornerShape(percent = pillPercent)

    fun brandAccent(background: Color): Color {
        val lightSurface = background.luminance() >= 0.5f
        val preferred = if (lightSurface) accentLight else accentDark
        val alternate = if (lightSurface) accentDark else accentLight
        if (midnightContrast(preferred, background) >= 4.5f) return preferred
        if (midnightContrast(alternate, background) >= 4.5f) return alternate
        return if (midnightContrast(Color.White, background) >= midnightContrast(Color.Black, background)) {
            Color.White
        } else {
            Color.Black
        }
    }

    fun shadowColor(background: Color): Color =
        if (background.luminance() >= 0.5f) shadowLight else shadowDark

    /** Rotating Dribbble Neo-Brutalist accent color for color-coded tiles, badges, and shadows. */
    fun brutalistAccentAt(index: Int, background: Color): Color {
        val palette = when {
            background.luminance() >= 0.5f -> BrutalistAccentsLight
            mutedBrutalistAccents -> BrutalistIndustrialAccents
            else -> BrutalistAccentsDark
        }
        return palette[Math.floorMod(index, palette.size)]
    }

    /** Flat Neo-Brutalist card fill: vibrant pastel on light paper, matte dark charcoal on dark mode. */
    fun brutalistCardFillAt(index: Int, background: Color): Color =
        if (background.luminance() >= 0.5f) {
            BrutalistPastelFillsLight[Math.floorMod(index, BrutalistPastelFillsLight.size)]
        } else {
            if (mutedBrutalistAccents) BrutalistIndustrialCardSurface else BrutalistDarkCardSurface
        }

    /** Paper keeps its hard ink shadow; Industrial uses a restrained colour seam. */
    fun brutalistShadowAt(index: Int, background: Color): Color = when {
        background.luminance() >= 0.5f -> shadowLight
        mutedBrutalistAccents -> brutalistAccentAt(index, background).copy(alpha = 0.16f)
        else -> brutalistAccentAt(index, background)
    }

    /** Readable ink on saturated fills, using actual contrast rather than luminance alone. */
    fun brutalistOnAccent(accent: Color): Color {
        val ink = Color(0xFF111111)
        return when {
            midnightContrast(ink, accent) >= 4.5f -> ink
            midnightContrast(Color.White, accent) >= 4.5f -> Color.White
            else -> Color.Black
        }
    }

    /** Accents stay vivid on controls, but text must remain readable on the page. */
    fun brutalistReadableAccent(accent: Color, background: Color): Color =
        if (midnightContrast(accent.compositeOver(background), background) >= 4.5f) accent
        else brutalistOnAccent(background)

    /** A visual style can disable frosting without changing the saved user preference. */
    fun reduceDynamicBlur(userPreference: Boolean): Boolean = userPreference || disableBlur

    fun reduceDynamicBlur(userPreference: Boolean, floatingChrome: Boolean): Boolean =
        if (floatingChrome && !isMaterialYou) userPreference else reduceDynamicBlur(userPreference)

    /** Floating chrome alone may opt into glass even when the style disables other blur. */
    fun floatingGlassSamplesBackdrop(glassRequested: Boolean, glassSupported: Boolean, userReduceBlur: Boolean): Boolean =
        glassRequested && glassSupported && !reduceDynamicBlur(userReduceBlur, floatingChrome = true)

    /** Folding is a layout, not a glass effect. Keep it on for the flat Brutalist chrome. */
    fun foldingNavigationEnabled(glassActive: Boolean): Boolean = !isMaterialYou && (glassActive || isBrutalist)

    /** Paper keeps its punchy colours; Industrial uses soft highlights sparingly. */
    val brutalistPink: Color
        get() = if (mutedBrutalistAccents) Color(0xFFD8A7BB) else Color(0xFFFF5CA8)
    val brutalistSky: Color
        get() = if (mutedBrutalistAccents) Color(0xFF9DC5DD) else Color(0xFF38BDF8)
    val brutalistYellow: Color
        get() = if (mutedBrutalistAccents) Color(0xFFE5D28D) else Color(0xFFFFE600)
    fun brutalistMint(background: Color): Color = when {
        background.luminance() >= 0.5f -> Color(0xFF37E58E)
        mutedBrutalistAccents -> Color(0xFFA8CBA7)
        else -> Color(0xFFB6FF3B)
    }
}

private val BrutalistDarkCardSurface = Color(0xFF151515)
private val BrutalistIndustrialCardSurface = Color(0xFF20211E)

private val BrutalistAccentsLight = listOf(
    Color(0xFFFFE600), // Canary yellow
    Color(0xFF37E58E), // Mint green
    Color(0xFFB18CFE), // Lavender violet
    Color(0xFF38BDF8), // Sky blue
    Color(0xFFFF6B35), // Coral orange
    Color(0xFFFF5CA8), // Hot pink
)

private val BrutalistPastelFillsLight = listOf(
    Color(0xFFFFF3A1), // Soft canary
    Color(0xFFBDF5D8), // Soft mint
    Color(0xFFE6D8FF), // Soft lavender
    Color(0xFFC7E9FF), // Soft sky
    Color(0xFFFFD6C2), // Soft peach
    Color(0xFFFFD1E6), // Soft pink
)

private val BrutalistAccentsDark = listOf(
    Color(0xFFF4F2EC), // Warm white
    Color(0xFFB6FF3B), // Acid lime
    Color(0xFFFFE600), // Electric yellow
    Color(0xFF38BDF8), // Cyan
    Color(0xFFFF5CA8), // Hot magenta
    Color(0xFFA78BFA), // Electric violet
)

/** Quiet but distinct accents for dark surfaces and active navigation tabs. */
private val BrutalistIndustrialAccents = listOf(
    Color(0xFFF4F2EC), // Warm white
    Color(0xFFA8CBA7), // Sage
    Color(0xFFE5D28D), // Butter
    Color(0xFF9DC5DD), // Soft sky
    Color(0xFFD8A7BB), // Dusty rose
    Color(0xFFBCB2DB), // Lavender
)

val MidnightDesignTokens = SonoraDesignTokens(
    style = DesignStyle.MIDNIGHT,
    artworkRadius = MidnightTokens.artworkRadius,
    thumbnailRadius = MidnightTokens.thumbnailRadius,
    cardRadius = MidnightTokens.cardRadius,
    chromeRadius = MidnightTokens.chromeRadius,
    fieldRadius = MidnightTokens.fieldRadius,
    sheetRadius = MidnightTokens.sheetRadius,
    pillPercent = 50,
    borderWidth = 0.75.dp,
    hardShadowOffset = 0.dp,
    disableBlur = false,
    accentDark = MidnightTokens.crimsonDark,
    accentLight = MidnightTokens.crimsonLight,
    shadowDark = Color.Transparent,
    shadowLight = Color.Transparent,
    quickMotionMs = MidnightTokens.quickMotionMs,
    standardMotionMs = MidnightTokens.standardMotionMs,
)

/**
 * The original paper treatment: cream surfaces, heavy ink outlines, pastel
 * cards, hard black shadows. Dark and AMOLED use the variant below.
 * Flat by default; only the floating navigation and mini-player can opt into live glass.
 */
val BrutalistDesignTokens = SonoraDesignTokens(
    style = DesignStyle.BRUTALIST,
    artworkRadius = 10.dp,
    thumbnailRadius = 8.dp,
    cardRadius = 12.dp,
    chromeRadius = 12.dp,
    fieldRadius = 10.dp,
    sheetRadius = 16.dp,
    pillPercent = 50,
    borderWidth = 2.dp,
    hardShadowOffset = 4.dp,
    disableBlur = true,
    // Neutral brand ink: white on dark surfaces, dark on paper.
    accentDark = Color(0xFFF4F2EC),
    accentLight = Color(0xFF111111),
    shadowDark = Color(0xFFF4F2EC),
    shadowLight = Color(0xFF111111),
    quickMotionMs = 90,
    standardMotionMs = 120,
)

/** Keep the shape language and behavior, but avoid inverting paper's heavy ink outlines. */
val BrutalistDarkDesignTokens = BrutalistDesignTokens.copy(
    borderWidth = 1.dp,
    hardShadowOffset = 2.dp,
    shadowDark = Color(0xFF050605).copy(alpha = 0.75f),
    mutedBrutalistAccents = true,
)

/** A true-black page gets its depth from charcoal surfaces, not a white drop shadow. */
val BrutalistAmoledDesignTokens = BrutalistDarkDesignTokens.copy(
    hardShadowOffset = 1.dp,
    pureBlackQueue = true,
)

/** Tonal, solid Material surfaces; wallpaper accents are supplied by the Android theme. */
val MaterialYouDesignTokens = SonoraDesignTokens(
    style = DesignStyle.MATERIAL_YOU,
    artworkRadius = 20.dp,
    thumbnailRadius = 12.dp,
    cardRadius = 24.dp,
    chromeRadius = 24.dp,
    fieldRadius = 16.dp,
    sheetRadius = 32.dp,
    pillPercent = 50,
    borderWidth = 0.75.dp,
    hardShadowOffset = 0.dp,
    disableBlur = true,
    accentDark = Color(0xFFCEBFFF),
    accentLight = Color(0xFF5B4892),
    shadowDark = Color.Transparent,
    shadowLight = Color.Transparent,
    quickMotionMs = 120,
    standardMotionMs = 220,
)

val LocalDesignTokens = compositionLocalOf { MidnightDesignTokens }

/**
 * Draws a flat, sharp offset drop shadow behind a card when [offset] > 0.dp.
 * Zero blur cost — ideal for Neo-Brutalist cards and floating bars.
 */
fun Modifier.brutalistHardShadow(
    offset: Dp,
    color: Color,
    cornerRadius: Dp = 0.dp,
): Modifier = if (offset <= 0.dp || color.alpha <= 0f) {
    this
} else {
    drawBehind {
        val px = offset.toPx()
        val r = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
        drawRoundRect(
            color = color,
            topLeft = Offset(px, px),
            size = size,
            cornerRadius = CornerRadius(r, r),
        )
    }
}

/**
 * Mechanical keycap press effect: when [pressed], collapses the hard offset
 * shadow to 0 and shifts the control down-right by [offset] so it feels
 * physically pressed into its shadow.
 */
fun Modifier.brutalistKeycap(
    offset: Dp,
    color: Color,
    cornerRadius: Dp,
    pressed: Boolean,
): Modifier = if (offset <= 0.dp || color.alpha <= 0f) {
    this
} else {
    drawBehind {
        if (!pressed) {
            val px = offset.toPx()
            val r = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
            drawRoundRect(
                color = color,
                topLeft = Offset(px, px),
                size = size,
                cornerRadius = CornerRadius(r, r),
            )
        }
    }.let { mod ->
        if (pressed) mod.offset(x = offset, y = offset) else mod
    }
}
