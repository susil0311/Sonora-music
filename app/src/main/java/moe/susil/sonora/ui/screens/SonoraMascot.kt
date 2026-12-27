package moe.susil.sonora.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import moe.susil.sonora.R
import moe.susil.sonora.ui.onboarding.rememberOnboardingReduceMotion
import moe.susil.sonora.ui.personality.LocalVoice
import moe.susil.sonora.ui.personality.Voice

/** Soni is decorative. Coil sizes each decode to its actual slot. */
@Composable
internal fun SonoraMascot(modifier: Modifier) {
    AsyncImage(model = R.drawable.sonora_soni, contentDescription = null, modifier = modifier)
}

@Composable
internal fun SupportHero(background: Color) {
    val colors = MaterialTheme.colorScheme
    val crush = LocalVoice.current == Voice.FLIRTY
    val band = if (crush) colors.tertiaryContainer else colors.primaryContainer
    val ink = if (crush) colors.onTertiaryContainer else colors.onPrimaryContainer
    val still = rememberOnboardingReduceMotion()
    val arrival = remember(still) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(still) {
        if (!still) arrival.animateTo(1f, spring(dampingRatio = .72f, stiffness = 135f))
    }
    BoxWithConstraints(Modifier.fillMaxWidth().clipToBounds().clearAndSetSemantics { }) {
        val height = (maxWidth * .64f).coerceIn(174.dp, 298.dp)
        Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.BottomCenter) {
            Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().fillMaxHeight(.72f)
                .background(band).clipToBounds(), verticalArrangement = Arrangement.Center) {
                repeat(2) { index ->
                    Text(if (index == 0) "SONORA MUSIC" else "MUSIC SONORA",
                        color = ink.copy(alpha = .19f), fontWeight = FontWeight.Black,
                        fontSize = (height.value * .35f).sp, lineHeight = (height.value * .34f).sp,
                        letterSpacing = (-3).sp, maxLines = 1, softWrap = false,
                        modifier = Modifier.wrapContentWidth(Alignment.CenterHorizontally, unbounded = true)
                            .graphicsLayer {
                                translationX = (if (index == 0) 1f else -1f) * (1f - arrival.value) * 64.dp.toPx()
                            })
                }
            }
            SonoraMascot(Modifier.size(height).graphicsLayer {
                val t = arrival.value
                translationY = (1f - t) * size.height * .28f
                rotationZ = (1f - t) * -6f
                alpha = t.coerceIn(0f, 1f)
            })
            Box(Modifier.fillMaxWidth().fillMaxHeight(.35f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, background))))
        }
    }
}
