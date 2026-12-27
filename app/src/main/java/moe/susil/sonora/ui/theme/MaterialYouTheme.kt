package moe.susil.sonora.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

// Original Sonora fallback palettes, independent of any album or wallpaper.
internal val MaterialYouLightColors = lightColorScheme(
    primary = Color(0xFF5B4892), onPrimary = Color.White,
    primaryContainer = Color(0xFFE9DDFF), onPrimaryContainer = Color(0xFF211047),
    secondary = Color(0xFF625A72), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8DEF8), onSecondaryContainer = Color(0xFF20182C),
    tertiary = Color(0xFF825167), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD8E7), onTertiaryContainer = Color(0xFF341126),
    background = Color(0xFFFFF8FF), onBackground = Color(0xFF1D1B20),
    surface = Color(0xFFFFF8FF), onSurface = Color(0xFF1D1B20),
    surfaceVariant = Color(0xFFE7E0EC), onSurfaceVariant = Color(0xFF49454F),
    outline = Color(0xFF79747E), outlineVariant = Color(0xFFCAC4D0),
    surfaceDim = Color(0xFFDED8E1), surfaceBright = Color(0xFFFFF8FF),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF8F2FA),
    surfaceContainer = Color(0xFFF2ECF5), surfaceContainerHigh = Color(0xFFECE6F0),
    surfaceContainerHighest = Color(0xFFE6E0EA),
    inverseSurface = Color(0xFF322F35), inverseOnSurface = Color(0xFFF5EFF7),
    inversePrimary = Color(0xFFCEBFFF),
)

internal val MaterialYouDarkColors = darkColorScheme(
    primary = Color(0xFFCEBFFF), onPrimary = Color(0xFF322060),
    primaryContainer = Color(0xFF49377A), onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = Color(0xFFCCC2DC), onSecondary = Color(0xFF342D41),
    secondaryContainer = Color(0xFF4A4259), onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFFF3B7CF), onTertiary = Color(0xFF4C2538),
    tertiaryContainer = Color(0xFF663B4E), onTertiaryContainer = Color(0xFFFFD8E7),
    background = Color(0xFF141218), onBackground = Color(0xFFE6E0E9),
    surface = Color(0xFF141218), onSurface = Color(0xFFE6E0E9),
    surfaceVariant = Color(0xFF49454F), onSurfaceVariant = Color(0xFFCAC4D0),
    outline = Color(0xFF938F99), outlineVariant = Color(0xFF49454F),
    surfaceDim = Color(0xFF141218), surfaceBright = Color(0xFF3B383F),
    surfaceContainerLowest = Color(0xFF0F0D13), surfaceContainerLow = Color(0xFF1D1B20),
    surfaceContainer = Color(0xFF211F26), surfaceContainerHigh = Color(0xFF2B2930),
    surfaceContainerHighest = Color(0xFF36343B),
    inverseSurface = Color(0xFFE6E0E9), inverseOnSurface = Color(0xFF322F35),
    inversePrimary = Color(0xFF5B4892),
)

internal data class MaterialYouPalette(val light: ColorScheme, val dark: ColorScheme) {
    val tokens: SonoraDesignTokens
        get() = MaterialYouDesignTokens.copy(accentLight = light.primary, accentDark = dark.primary)

    fun scheme(darkTheme: Boolean, amoled: Boolean): ColorScheme = when {
        !darkTheme -> light
        !amoled -> dark
        else -> dark.copy(
            background = Color.Black, surface = Color.Black,
            surfaceDim = Color.Black, surfaceContainerLowest = Color.Black,
            surfaceContainerLow = lerp(Color.Black, dark.surfaceContainerLow, .55f),
            surfaceContainer = lerp(Color.Black, dark.surfaceContainer, .65f),
            surfaceContainerHigh = lerp(Color.Black, dark.surfaceContainerHigh, .8f),
        )
    }
}

@Composable
internal fun rememberMaterialYouPalette(): MaterialYouPalette {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    // Re-read system resources when returning from wallpaper/settings changes.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) revision++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return remember(context, configuration, revision) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                MaterialYouPalette(dynamicLightColorScheme(context), dynamicDarkColorScheme(context))
            }.getOrElse { MaterialYouPalette(MaterialYouLightColors, MaterialYouDarkColors) }
        } else {
            MaterialYouPalette(MaterialYouLightColors, MaterialYouDarkColors)
        }
    }
}

internal val MaterialYouShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val materialType = Typography()
internal val MaterialYouTypography = materialType.copy(
    displayLarge = materialType.displayLarge.copy(fontWeight = FontWeight.SemiBold),
    displayMedium = materialType.displayMedium.copy(fontWeight = FontWeight.SemiBold),
    headlineLarge = materialType.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
    headlineMedium = materialType.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = materialType.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = materialType.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = materialType.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = materialType.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)
