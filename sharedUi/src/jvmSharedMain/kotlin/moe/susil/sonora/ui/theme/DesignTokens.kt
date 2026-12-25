package moe.susil.sonora.ui.theme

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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Visual design language selectable in Settings -> Appearance. */
enum class DesignStyle(val label: String) {
    MIDNIGHT("Midnight"),
    BRUTALIST("Brutalist"),
}

/**
 * Shared visual tokens for Sonora's design languages.
 *
 * [MidnightDesignTokens] preserves every dimension and color from [MidnightTokens];
 * [BrutalistDesignTokens] switches the app to sharp Industrial / TE (dark) and
 * Neo-Brutalist Paper (light) surfaces with zero live blur.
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
) {
    val isBrutalist: Boolean get() = style == DesignStyle.BRUTALIST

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
}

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
 * Industrial / Teenage Engineering in dark mode (matte black + bone ink + Signal Orange)
 * and Neo-Brutalist Paper in light mode (raw cream + heavy black borders + yellow/vermilion).
 */
val BrutalistDesignTokens = SonoraDesignTokens(
    style = DesignStyle.BRUTALIST,
    artworkRadius = 0.dp,
    thumbnailRadius = 0.dp,
    cardRadius = 2.dp,
    chromeRadius = 2.dp,
    fieldRadius = 0.dp,
    sheetRadius = 2.dp,
    pillPercent = 0,
    borderWidth = 1.5.dp,
    hardShadowOffset = 4.dp,
    disableBlur = true,
    accentDark = Color(0xFFFF4500),
    accentLight = Color(0xFFFF3B1F),
    shadowDark = Color(0xFFFF4500),
    shadowLight = Color(0xFF111111),
    quickMotionMs = 90,
    standardMotionMs = 120,
)

val LocalDesignTokens = compositionLocalOf { MidnightDesignTokens }

/**
 * Draws a flat, sharp offset drop shadow behind a card when [offset] > 0.dp.
 * Zero blur cost — ideal for Industrial / Neo-Brutalist cards and floating bars.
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
        val r = cornerRadius.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(px, px),
            size = size,
            cornerRadius = CornerRadius(r, r),
        )
    }
}
