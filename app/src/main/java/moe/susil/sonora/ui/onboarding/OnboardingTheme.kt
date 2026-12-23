@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package moe.susil.sonora.ui.onboarding

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import moe.susil.sonora.R

/**
 * Colour tokens for "The First Track" onboarding. The pass is a fixed, printed object, so these
 * deliberately do not follow the dynamic app theme; the rest of the app is untouched.
 */
internal object OnboardingColors {
    // Ticket
    val Paper = Color(0xFFF5F3EF)
    val Stub = Color(0xFFE7E1D9)
    val Ink = Color(0xFF222125)
    val Secondary = Color(0xFF625F63)
    // Muted still meets normal-text contrast on the printed field.
    val Muted = Color(0xFF696368)
    val Cherry = Color(0xFF8F2945)
    val DeepCherry = Color(0xFF5F1E31)
    val SoftCherry = Color(0xFFDDA5B4)
    val Line = Color(0xFFD2C8BE)
    val Field = Color(0xFFFCFAF7)
    val FieldBorder = Color(0xFFD9D0C6)
    val ButtonText = Color(0xFFFDFBF8)
    val DisabledFill = Color(0xFFE2DDD6)
    val DisabledText = Color(0xFF756C66)
    val Perforation = Color(0xFFB6A89C)

    // Atmosphere
    val BlackCherry = Color(0xFF101012)
    val DeepViolet = Color(0xFF262531)
    val Raspberry = Color(0xFF4A222E)
    val MidnightBlue = Color(0xFF191C26)
    val WarmCopper = Color(0xFF70273B)
    val DarkPlum = Color(0xFF302B36)
    val NearBlackPurple = Color(0xFF0D0D0F)
}

internal object OnboardingType {
    /** Fraunces Medium 500 / SemiBold 600 (soft, no wonk), instanced to static files to keep the APK small. */
    val Display = FontFamily(
        Font(R.font.pass_fraunces_medium, FontWeight.Medium, FontStyle.Normal),
        Font(R.font.pass_fraunces_semibold, FontWeight.SemiBold, FontStyle.Normal),
        Font(R.font.pass_fraunces_semibold_italic, FontWeight.SemiBold, FontStyle.Italic),
    )
    val Interface = FontFamily(
        listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold).map {
            Font(R.font.pass_jakarta, weight = it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
        },
    )
    val Mono = FontFamily(
        Font(R.font.pass_space_mono_regular, FontWeight.Normal),
        Font(R.font.pass_space_mono, FontWeight.Bold),
    )

    fun display(
        size: Int,
        lineHeight: Int,
        italic: Boolean = false,
        weight: FontWeight = if (italic) FontWeight.SemiBold else FontWeight.Medium,
    ) = TextStyle(
        fontFamily = Display, fontWeight = weight,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontSize = size.sp, lineHeight = lineHeight.sp,
    )

    fun ui(
        size: Int,
        weight: FontWeight = FontWeight.Normal,
        lineHeight: Int = size + 5,
        letterSpacing: TextUnit = TextUnit.Unspecified,
    ) = TextStyle(
        fontFamily = Interface, fontWeight = weight, fontSize = size.sp,
        lineHeight = lineHeight.sp, letterSpacing = letterSpacing,
    )

    fun mono(size: Int, weight: FontWeight = FontWeight.Normal, letterSpacing: TextUnit = 0.8.sp) = TextStyle(
        fontFamily = Mono, fontWeight = weight, fontSize = size.sp,
        lineHeight = (size + 5).sp, letterSpacing = letterSpacing,
    )
}
