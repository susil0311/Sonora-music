package moe.susil.sonora.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Interface design is independent of theme mode and playback preferences. */
enum class AppDesign {
    MIDNIGHT, BRUTALIST;

    companion object {
        fun fromStored(value: String?): AppDesign =
            entries.firstOrNull { it.name == value } ?: MIDNIGHT
    }

    fun radius(midnight: Dp): Dp =
        if (this == BRUTALIST) midnight.coerceAtMost(2.dp) else midnight

    fun accent(background: Color): Color {
        if (this == MIDNIGHT) return MidnightTokens.brandAccent(background)
        val lime = Color(0xFFD5FA38)
        val olive = Color(0xFF425800)
        val preferred = if (background.luminance() >= .5f) olive else lime
        if (midnightContrast(preferred, background) >= 4.5f) return preferred
        val alternate = if (preferred == lime) olive else lime
        if (midnightContrast(alternate, background) >= 4.5f) return alternate
        return if (midnightContrast(Color.White, background) >= midnightContrast(Color.Black, background))
            Color.White else Color.Black
    }
}

val LocalAppDesign = staticCompositionLocalOf { AppDesign.MIDNIGHT }

@Composable
@ReadOnlyComposable
fun appDesignRadius(midnight: Dp): Dp = LocalAppDesign.current.radius(midnight)

@Composable
@ReadOnlyComposable
fun appDesignShape(midnight: Dp): RoundedCornerShape = RoundedCornerShape(appDesignRadius(midnight))

@Composable
@ReadOnlyComposable
fun appDesignAccent(background: Color): Color = LocalAppDesign.current.accent(background)
