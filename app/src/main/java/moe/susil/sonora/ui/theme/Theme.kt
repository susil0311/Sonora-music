package moe.susil.sonora.ui.theme

import androidx.compose.runtime.CompositionLocalProvider

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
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

private val BrutalistDarkColors = DarkColors.copy(
    primary = Color(0xFFD5FA38), onPrimary = Color(0xFF15190A),
    primaryContainer = Color(0xFF34420B), onPrimaryContainer = Color(0xFFE8FF95),
    inversePrimary = Color(0xFF425800),
    secondary = Color(0xFFE1DFD0), onSecondary = Color(0xFF20211A),
    secondaryContainer = Color(0xFF2C2E25), onSecondaryContainer = Color(0xFFF5F4E9),
    background = Color(0xFF10110F), onBackground = Color(0xFFF5F4E9),
    surface = Color(0xFF191A16), onSurface = Color(0xFFF5F4E9),
    surfaceVariant = Color(0xFF24251E), onSurfaceVariant = Color(0xFFC3C4B7),
    surfaceDim = Color(0xFF10110F), surfaceBright = Color(0xFF303129),
    surfaceContainerLowest = Color(0xFF10110F), surfaceContainerLow = Color(0xFF191A16),
    surfaceContainer = Color(0xFF20211B), surfaceContainerHigh = Color(0xFF292A24),
    surfaceContainerHighest = Color(0xFF34352D), surfaceTint = Color(0xFFD5FA38),
    outline = Color(0xFF96988A), outlineVariant = Color(0xFF4C4E42),
    inverseSurface = Color(0xFFF5F4E9), inverseOnSurface = Color(0xFF151610),
)

private val BrutalistLightColors = LightColors.copy(
    primary = Color(0xFF425800), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDF788), onPrimaryContainer = Color(0xFF15190A),
    inversePrimary = Color(0xFFD5FA38),
    secondary = Color(0xFF505247), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E2D8), onSecondaryContainer = Color(0xFF20211A),
    background = Color(0xFFF4F3E9), onBackground = Color(0xFF151610),
    surface = Color(0xFFFAF9F1), onSurface = Color(0xFF151610),
    surfaceVariant = Color(0xFFE9E7DC), onSurfaceVariant = Color(0xFF515247),
    surfaceDim = Color(0xFFE1DFD4), surfaceBright = Color(0xFFFAF9F1),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF8F7EF),
    surfaceContainer = Color(0xFFECEADF), surfaceContainerHigh = Color(0xFFE4E2D8),
    surfaceContainerHighest = Color(0xFFDAD8CC), surfaceTint = Color(0xFF425800),
    outline = Color(0xFF65675B), outlineVariant = Color(0xFFB6B8A9),
    inverseSurface = Color(0xFF151610), inverseOnSurface = Color(0xFFF4F3E9),
)

private val BrutalistAmoledColors = BrutalistDarkColors.copy(
    background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0A0B08),
)

private val BrutalistShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp), small = RoundedCornerShape(2.dp),
    medium = RoundedCornerShape(2.dp), large = RoundedCornerShape(2.dp),
    extraLarge = RoundedCornerShape(2.dp),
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

private val BrutalistTypography = SonoraTypography.withFamily(FontFamily.SansSerif).let { type ->
    type.copy(
        displayLarge = type.displayLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-1.2).sp),
        displayMedium = type.displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-.8).sp),
        headlineLarge = type.headlineLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-.6).sp),
        headlineMedium = type.headlineMedium.copy(fontWeight = FontWeight.Bold),
        titleLarge = type.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = type.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun SonoraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    font: AppFont = AppFont.DEFAULT,
    amoled: Boolean = false,
    design: AppDesign = AppDesign.MIDNIGHT,
    content: @Composable () -> Unit,
) {
    val isPersian = LocalConfiguration.current.locales.get(0)?.language == "fa"
    CompositionLocalProvider(LocalAppDesign provides design) {
        MaterialTheme(
            colorScheme = when {
                design == AppDesign.BRUTALIST && darkTheme && amoled -> BrutalistAmoledColors
                design == AppDesign.BRUTALIST && darkTheme -> BrutalistDarkColors
                design == AppDesign.BRUTALIST -> BrutalistLightColors
                darkTheme && amoled -> AmoledColors
                darkTheme -> DarkColors
                else -> LightColors
            },
            shapes = if (design == AppDesign.BRUTALIST) BrutalistShapes else MidnightShapes,
            typography = when {
                isPersian -> VazirmatnTypography
                font == AppFont.LEGACY -> LegacyTypography
                design == AppDesign.BRUTALIST -> BrutalistTypography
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

