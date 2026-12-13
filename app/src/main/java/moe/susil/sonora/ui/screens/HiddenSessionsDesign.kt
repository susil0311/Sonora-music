@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package moe.susil.sonora.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.susil.sonora.R
import moe.susil.sonora.ui.onboarding.OnboardingType

@Immutable
internal data class SessionsColors(
    val paper: Color,
    val panel: Color,
    val ink: Color,
    val secondary: Color,
    val rose: Color,
    val mutedRose: Color,
    val rule: Color,
    val wash: Color,
)

private val DarkSessions = SessionsColors(
    paper = Color(0xFF151014),
    panel = Color(0xFF21171D),
    ink = Color(0xFFF8F3E9),
    secondary = Color(0xFFB7A8AE),
    rose = Color(0xFFDDA5B4),
    mutedRose = Color(0xFFC48C9D),
    rule = Color(0xFF3D2B35),
    wash = Color(0xFF391923),
)

private val LightSessions = SessionsColors(
    paper = Color(0xFFFAF5ED),
    panel = Color(0xFFF0E3E4),
    ink = Color(0xFF28181F),
    secondary = Color(0xFF69535D),
    rose = Color(0xFF8F2945),
    mutedRose = Color(0xFF825165),
    rule = Color(0xFFD9C5C8),
    wash = Color(0xFFF1DCE2),
)

private val CollectionMono = FontFamily(Font(R.font.sessions_ibm_plex_mono_medium, FontWeight.Medium))
private val SignatureFont = FontFamily(
    Font(
        R.font.sessions_caveat,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
)

private val LocalSessionsColors = staticCompositionLocalOf { DarkSessions }
internal val sessionsColors: SessionsColors
    @Composable get() = LocalSessionsColors.current

@Composable
internal fun ProvideSessionsColors(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val colors = when {
        scheme.surface == Color.Black -> DarkSessions.copy(paper = Color.Black)
        scheme.background.luminance() < 0.5f -> DarkSessions
        else -> LightSessions
    }
    CompositionLocalProvider(LocalSessionsColors provides colors, content = content)
}

internal fun sessionsDisplay(size: Int, lineHeight: Int, italic: Boolean = false) =
    OnboardingType.display(size, lineHeight, italic, FontWeight.SemiBold)
        .copy(letterSpacing = (-0.5).sp)

internal fun Modifier.sessionsAtmosphere(paper: Color, tint: () -> Color) = drawWithCache {
    val center = Offset(size.width / 2f, 130.dp.toPx())
    val radius = maxOf(size.width * 0.73f, 210.dp.toPx())
    val brush = Brush.radialGradient(listOf(tint(), paper), center, radius)
    onDrawBehind { drawRect(brush) }
}

@Composable
internal fun SessionsLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = OnboardingType.mono(11, FontWeight.Medium, 1.25.sp).copy(fontFamily = CollectionMono),
        color = sessionsColors.mutedRose,
        modifier = modifier,
    )
}

@Composable
internal fun SessionsSignature(text: String, size: Int, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = OnboardingType.ui(size, FontWeight.Medium).copy(fontFamily = SignatureFont),
        color = sessionsColors.rose,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

@Composable
internal fun SessionsRuledLabel(text: String, centered: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (centered) HorizontalDivider(Modifier.width(20.dp), color = sessionsColors.rule)
        SessionsLabel(text)
        HorizontalDivider(
            if (centered) Modifier.width(20.dp) else Modifier.weight(1f),
            color = sessionsColors.rule,
        )
    }
}
