package moe.susil.sonora.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import moe.susil.sonora.R
import moe.susil.sonora.data.settings.AppFont

// Apple Music's signature red. No longer the primary accent, but kept for the
// spots (Replay's rank badge) that want that specific red regardless of theme.
val AccentRed = Color(0xFFFA2D48)

// Midnight: neutral ink and ivory let album art supply the expressive colour.
internal val DarkColors = darkColorScheme(
    primary = Color(0xFFF5F3EF),
    onPrimary = Color(0xFF101012),
    primaryContainer = Color(0xFF38383F),
    onPrimaryContainer = Color(0xFFF5F3EF),
    inversePrimary = Color(0xFF45454D),
    secondary = Color(0xFFDAC8B4),
    onSecondary = Color(0xFF2D251F),
    secondaryContainer = Color(0xFF40372F),
    onSecondaryContainer = Color(0xFFF3E4D3),
    tertiary = Color(0xFFBFC9C6),
    onTertiary = Color(0xFF25322F),
    tertiaryContainer = Color(0xFF354340),
    onTertiaryContainer = Color(0xFFE1E9E6),
    background = Color(0xFF0D0D0F),
    onBackground = Color(0xFFF5F3EF),
    surface = Color(0xFF17171A),
    onSurface = Color(0xFFF5F3EF),
    surfaceVariant = Color(0xFF232327),
    onSurfaceVariant = Color(0xFFA6A6AD),
    surfaceDim = Color(0xFF111113),
    surfaceBright = Color(0xFF38383F),
    surfaceContainerLowest = Color(0xFF0D0D0F),
    surfaceContainerLow = Color(0xFF17171A),
    surfaceContainer = Color(0xFF1C1C20),
    surfaceContainerHigh = Color(0xFF28282D),
    surfaceContainerHighest = Color(0xFF38383F),
    surfaceTint = Color(0xFFF5F3EF),
    outline = Color(0xFF55555D),
    outlineVariant = Color(0xFF38383F),
    inverseSurface = Color(0xFFF5F3EF),
    inverseOnSurface = Color(0xFF202024),
)

internal val AmoledColors = DarkColors.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceVariant = Color(0xFF141416),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0C),
    surfaceContainer = Color(0xFF111113),
    surfaceContainerHigh = Color(0xFF1A1A1D),
    surfaceContainerHighest = Color(0xFF26262A),
    outline = Color(0xFF3E3E44),
    outlineVariant = Color(0xFF26262A),
)

internal val LightColors = lightColorScheme(
    primary = Color(0xFF222125),
    onPrimary = Color(0xFFFDFBF8),
    primaryContainer = Color(0xFFE7E2DB),
    onPrimaryContainer = Color(0xFF222125),
    inversePrimary = Color(0xFFE8E2D9),
    secondary = Color(0xFF725A44),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0E0CD),
    onSecondaryContainer = Color(0xFF3D3025),
    tertiary = Color(0xFF48615A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD9E8E1),
    onTertiaryContainer = Color(0xFF1B352D),
    background = Color(0xFFF6F4F0),
    onBackground = Color(0xFF222125),
    surface = Color(0xFFFCFAF7),
    onSurface = Color(0xFF222125),
    surfaceVariant = Color(0xFFEDE9E3),
    onSurfaceVariant = Color(0xFF565258),
    surfaceDim = Color(0xFFE4DFD8),
    surfaceBright = Color(0xFFFCFAF7),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFCFAF7),
    surfaceContainer = Color(0xFFF0ECE6),
    surfaceContainerHigh = Color(0xFFEAE5DF),
    surfaceContainerHighest = Color(0xFFE2DDD6),
    surfaceTint = Color(0xFF222125),
    outline = Color(0xFF8F8A87),
    outlineVariant = Color(0xFFD3CDC4),
    inverseSurface = Color(0xFF2B292B),
    inverseOnSurface = Color(0xFFF6F4F0),
)

private val MidnightShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(MidnightTokens.thumbnailRadius),
    medium = RoundedCornerShape(MidnightTokens.artworkRadius),
    large = RoundedCornerShape(MidnightTokens.cardRadius),
    extraLarge = RoundedCornerShape(MidnightTokens.sheetRadius),
)

/**
 * SF Pro Display, the face Apple Music itself is set in, drawn one weight
 * lighter than it is asked for.
 *
 * Measured against Apple Music's own screens, every weight here came out a
 * cut heavier than the same text there: its titles are Semibold where these
 * asked for Bold, its metadata Medium where these asked for Semibold. The
 * shift is made once, in the family, so it reaches the type scale and every
 * weight set in place alike and keeps the steps between them: Heavy draws
 * Bold, Bold draws Semibold, Semibold draws Medium, Medium draws Regular.
 * Regular stays Regular — no lighter cut is bundled, and Apple's body text is
 * Regular too. A FontWeight in this app therefore names the step it sits at in
 * the scale, not the cut it draws.
 *
 * Compose synthesises nothing, so a weight outside these falls back to the
 * nearest one listed.
 */
val SFProDisplay = FontFamily(
    Font(R.font.sf_pro_display_regular, FontWeight.W400),
    Font(R.font.sf_pro_display_regular, FontWeight.W500),
    Font(R.font.sf_pro_display_medium, FontWeight.W600),
    Font(R.font.sf_pro_display_semibold, FontWeight.W700),
    Font(R.font.sf_pro_display_bold, FontWeight.W800),
)

/*
 * Letter spacing measured off Apple Music's own screens: the spacing the
 * bundled Display cut needs, at the weight it draws, to set a line to the
 * width Apple sets it. Apple sets text under 20pt in SF Pro Text, which is
 * spaced looser than Display, so the small sizes open up — about +0.25 to
 * +0.4 at 12 to 14 — and the spacing closes as the size grows, to just under
 * nothing for semibold titles at 18 to 24. The large titles had nothing to
 * measure against and follow the same trend.
 */
private val SonoraTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    displayMedium = TextStyle(fontWeight = FontWeight.W800, fontSize = 32.sp, lineHeight = 39.sp, letterSpacing = (-0.4).sp),
    displaySmall = TextStyle(fontWeight = FontWeight.W700, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.35).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.25).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = 0.05.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp, lineHeight = 19.sp, letterSpacing = 0.3.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.W400, fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.25.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.W600, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.15.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.25.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.3.sp),
).withFamily(SFProDisplay)

/**
 * SF Pro Display as the app first shipped it, before [SFProDisplay] moved every
 * weight a cut lighter: each weight draws its own cut, Heavy included. Kept for
 * [AppFont.LEGACY].
 */
val SFProDisplayLegacy = FontFamily(
    Font(R.font.sf_pro_display_regular, FontWeight.W400),
    Font(R.font.sf_pro_display_medium, FontWeight.W500),
    Font(R.font.sf_pro_display_semibold, FontWeight.W600),
    Font(R.font.sf_pro_display_bold, FontWeight.W700),
    Font(R.font.sf_pro_display_heavy, FontWeight.W800),
)

// Heavy, tight typography — the original scale [AppFont.LEGACY] restores.
private val LegacyTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp),
    displayMedium = TextStyle(fontWeight = FontWeight.W800, fontSize = 32.sp, lineHeight = 39.sp, letterSpacing = (-0.7).sp),
    displaySmall = TextStyle(fontWeight = FontWeight.W700, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.7).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = (-0.2).sp),
    titleSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.W400, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.W600, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp, lineHeight = 14.sp),
).withFamily(SFProDisplayLegacy)

/**
 * Vazirmatn for Persian UI, where SF Pro Display lacks Arabic-script glyphs.
 * Letter spacing stays at 0 so cursive Persian letters stay joined cleanly.
 */
val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.W400),
    Font(R.font.vazirmatn_medium, FontWeight.W500),
    Font(R.font.vazirmatn_semibold, FontWeight.W600),
    Font(R.font.vazirmatn_bold, FontWeight.W700),
    Font(R.font.vazirmatn_extrabold, FontWeight.W800),
)

private val VazirmatnTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, lineHeight = 44.sp),
    displayMedium = TextStyle(fontWeight = FontWeight.W800, fontSize = 32.sp, lineHeight = 42.sp),
    displaySmall = TextStyle(fontWeight = FontWeight.W700, fontSize = 28.sp, lineHeight = 36.sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, lineHeight = 30.sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.W400, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.W600, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp, lineHeight = 17.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp, lineHeight = 15.sp),
).withFamily(Vazirmatn)

/**
 * Brutalist typography pairing using fonts already bundled for onboarding:
 * variable Plus Jakarta Sans for crisp neo-grotesque headlines/body and
 * Space Mono for technical labels, tabs, and badges.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val BrutalistSans = FontFamily(
    listOf(FontWeight.W400, FontWeight.W500, FontWeight.W600, FontWeight.W700, FontWeight.W800).map { weight ->
        Font(
            resId = R.font.pass_jakarta,
            weight = weight,
            variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(
                androidx.compose.ui.text.font.FontVariation.weight(weight.weight),
            ),
        )
    },
)

val BrutalistMono = FontFamily(
    Font(R.font.pass_space_mono_regular, FontWeight.W400),
    Font(R.font.pass_space_mono_regular, FontWeight.W500),
    Font(R.font.pass_space_mono, FontWeight.W600),
    Font(R.font.pass_space_mono, FontWeight.W700),
    Font(R.font.pass_space_mono, FontWeight.W800),
)

private val BrutalistTypography = Typography(
    displayLarge = TextStyle(fontFamily = BrutalistSans, fontWeight = FontWeight.W800, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.9).sp),
    displayMedium = TextStyle(fontFamily = BrutalistSans, fontWeight = FontWeight.W800, fontSize = 32.sp, lineHeight = 37.sp, letterSpacing = (-0.8).sp),
    displaySmall = TextStyle(fontFamily = BrutalistSans, fontWeight = FontWeight.W800, fontSize = 28.sp, lineHeight = 33.sp, letterSpacing = (-0.6).sp),
    headlineLarge = TextStyle(fontFamily = BrutalistSans, fontWeight = FontWeight.W800, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.7).sp),
    headlineMedium = TextStyle(fontFamily = BrutalistSans, fontWeight = FontWeight.W700, fontSize = 22.sp, lineHeight = 27.sp, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontFamily = BrutalistSans, fontWeight = FontWeight.W700, fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = BrutalistSans, fontWeight = FontWeight.W700, fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = BrutalistSans, fontWeight = FontWeight.W700, fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontFamily = BrutalistSans, fontWeight = FontWeight.W600, fontSize = 14.sp, lineHeight = 19.sp, letterSpacing = 0.sp),
    bodyLarge = TextStyle(fontFamily = BrutalistSans, fontWeight = FontWeight.W500, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
    bodyMedium = TextStyle(fontFamily = BrutalistSans, fontWeight = FontWeight.W400, fontSize = 14.sp, lineHeight = 19.sp, letterSpacing = 0.05.sp),
    bodySmall = TextStyle(fontFamily = BrutalistMono, fontWeight = FontWeight.W400, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelLarge = TextStyle(fontFamily = BrutalistMono, fontWeight = FontWeight.W700, fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.35.sp),
    labelMedium = TextStyle(fontFamily = BrutalistMono, fontWeight = FontWeight.W700, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontFamily = BrutalistMono, fontWeight = FontWeight.W400, fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = 0.35.sp),
)

/** Applies [family] to every style in the scale, so nothing is left on Roboto. */
private fun Typography.withFamily(family: FontFamily) = Typography(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)

internal val BrutalistDarkColors = darkColorScheme(
    primary = BrutalistDesignTokens.accentDark,
    onPrimary = Color(0xFF0B0B0B),
    primaryContainer = Color(0xFF262626),
    onPrimaryContainer = Color(0xFFF4F2EC),
    inversePrimary = BrutalistDesignTokens.accentLight,
    secondary = Color(0xFFF4F2EC),
    onSecondary = Color(0xFF0B0B0B),
    secondaryContainer = Color(0xFF1F1F1F),
    onSecondaryContainer = Color(0xFFF4F2EC),
    tertiary = Color(0xFFA8CBA7),
    onTertiary = Color(0xFF0B0B0B),
    tertiaryContainer = Color(0xFF28362A),
    onTertiaryContainer = Color(0xFFDAE9D8),
    // Separate page, card, and elevated surfaces instead of using nearly identical black.
    background = Color(0xFF101110),
    onBackground = Color(0xFFF4F2EC),
    surface = Color(0xFF1C1D1B),
    onSurface = Color(0xFFF4F2EC),
    surfaceVariant = Color(0xFF272825),
    onSurfaceVariant = Color(0xFFB6B8AE),
    surfaceDim = Color(0xFF101110),
    surfaceBright = Color(0xFF323330),
    surfaceContainerLowest = Color(0xFF101110),
    surfaceContainerLow = Color(0xFF1A1B19),
    surfaceContainer = Color(0xFF20211E),
    surfaceContainerHigh = Color(0xFF2B2C29),
    surfaceContainerHighest = Color(0xFF323330),
    surfaceTint = BrutalistDesignTokens.accentDark,
    outline = Color(0xFF82837A),
    outlineVariant = Color(0xFF464741),
    inverseSurface = Color(0xFFF4F2EC),
    inverseOnSurface = Color(0xFF0B0B0B),
)

internal val BrutalistAmoledColors = BrutalistDarkColors.copy(
    background = Color.Black,
    surface = Color(0xFF151613),
    surfaceVariant = Color(0xFF20211E),
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF2B2C29),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF111210),
    surfaceContainer = Color(0xFF191A17),
    surfaceContainerHigh = Color(0xFF232421),
    surfaceContainerHighest = Color(0xFF2B2C29),
)

internal val BrutalistLightColors = lightColorScheme(
    // Dark ink on paper; the yellow and pastel accents of light mode stay.
    primary = BrutalistDesignTokens.accentLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE500),
    onPrimaryContainer = Color(0xFF111111),
    inversePrimary = BrutalistDesignTokens.accentDark,
    secondary = Color(0xFF111111),
    onSecondary = Color(0xFFF5F0E6),
    secondaryContainer = Color(0xFFFFE500),
    onSecondaryContainer = Color(0xFF111111),
    tertiary = Color(0xFF00723A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC8F7DD),
    onTertiaryContainer = Color(0xFF09361D),
    background = Color(0xFFF5F0E6),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFFFFDF8),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFEBE4D6),
    onSurfaceVariant = Color(0xFF4A4842),
    surfaceDim = Color(0xFFE0D8C8),
    surfaceBright = Color(0xFFFFFDF8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFDF8),
    surfaceContainer = Color(0xFFF2ECE0),
    surfaceContainerHigh = Color(0xFFEBE4D6),
    surfaceContainerHighest = Color(0xFFE5DEC9),
    surfaceTint = Color(0xFF111111),
    outline = Color(0xFF111111),
    outlineVariant = Color(0xFFCFC7B8),
    inverseSurface = Color(0xFF111111),
    inverseOnSurface = Color(0xFFF5F0E6),
)

private val BrutalistShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

@Composable
fun SonoraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    font: AppFont = AppFont.DEFAULT,
    amoled: Boolean = false,
    designStyle: DesignStyle = DesignStyle.MIDNIGHT,
    content: @Composable () -> Unit,
) {
    val isPersian = LocalConfiguration.current.locales.get(0)?.language == "fa"
    val isBrutalist = designStyle == DesignStyle.BRUTALIST
    val tokens = when {
        isBrutalist && darkTheme && amoled -> BrutalistAmoledDesignTokens
        isBrutalist && darkTheme -> BrutalistDarkDesignTokens
        isBrutalist -> BrutalistDesignTokens
        else -> MidnightDesignTokens
    }
    CompositionLocalProvider(LocalDesignTokens provides tokens) {
        MaterialTheme(
            colorScheme = when {
                isBrutalist && darkTheme && amoled -> BrutalistAmoledColors
                isBrutalist && darkTheme -> BrutalistDarkColors
                isBrutalist -> BrutalistLightColors
                darkTheme && amoled -> AmoledColors
                darkTheme -> DarkColors
                else -> LightColors
            },
            shapes = if (isBrutalist) BrutalistShapes else MidnightShapes,
            typography = when {
                isPersian -> VazirmatnTypography
                isBrutalist -> BrutalistTypography
                font == AppFont.LEGACY -> LegacyTypography
                else -> SonoraTypography
            },
            content = content,
        )
    }
}

/**
 * Draws the status and navigation bar glyphs dark or light.
 *
 * `enableEdgeToEdge()` decides this from the *system* dark-mode setting, which
 * is the wrong input the moment the in-app theme disagrees with it: Light theme
 * on a phone in dark mode left white icons on a white bar, invisible. The bars
 * have to follow the content the app is actually painting. The player supplies
 * its own stable light-icon value and paints contrast behind it; every other
 * surface follows the theme. Hence a parameter rather than reading it here.
 */
@Composable
fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = findWindow(view) ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }
}

