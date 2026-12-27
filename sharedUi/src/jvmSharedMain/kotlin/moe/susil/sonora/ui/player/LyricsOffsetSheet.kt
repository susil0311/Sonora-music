package moe.susil.sonora.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import moe.susil.sonora.ui.theme.LocalDesignTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.HazeState
import moe.susil.sonora.sharedui.resources.*
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.theme.MidnightTokens
import org.jetbrains.compose.resources.stringResource
import java.util.Locale
import kotlin.math.roundToInt

private val ControlShape = RoundedCornerShape(MidnightTokens.artworkRadius)
private const val StepMs = 100

/** A player drawer for shifting all synced lyrics against the playback clock. */
@Composable
internal fun LyricsOffsetSheet(
    hazeState: HazeState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val offsetMs by PlayerSettings.lyricsOffsetMs.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()

    val tokens = LocalDesignTokens.current
    val cardShape = if (tokens.isBrutalist) tokens.cardShape else ControlShape
    PlayerDrawer(
        hazeState = hazeState,
        title = stringResource(Res.string.lyrics_offset),
        onDismiss = onDismiss,
        modifier = modifier,
        titleGap = 3.dp,
    ) {
        Text(
            text = stringResource(Res.string.lyrics_offset_description),
            style = MaterialTheme.typography.bodyMedium,
            color = if (tokens.isBrutalist) IndustrialPlayerStyle.secondaryInk else Color.White.copy(alpha = 0.55f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, bottom = 14.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(if (tokens.isBrutalist) IndustrialPlayerStyle.panel else Color.White.copy(alpha = 0.05f))
                .then(
                    if (tokens.isBrutalist) Modifier.border(tokens.borderWidth, IndustrialPlayerStyle.ink, cardShape)
                    else Modifier,
                )
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = formatOffset(offsetMs),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = if (tokens.isBrutalist) FontWeight.Bold else FontWeight.SemiBold,
                ),
                color = if (tokens.isBrutalist) IndustrialPlayerStyle.queueAccent else Color.White,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OffsetButton(
                    label = "−",
                    contentDescription = stringResource(Res.string.decrease_lyrics_offset),
                    enabled = offsetMs > MIN_LYRICS_OFFSET_MS,
                    brutalistColor = tokens.brutalistPink,
                ) {
                    haptics.play(Haptic.Select)
                    PlayerSettings.setLyricsOffsetMs(offsetMs - StepMs)
                }
                ThinSlider(
                    value = offsetToFraction(offsetMs),
                    onValueChange = { PlayerSettings.setLyricsOffsetMs(fractionToOffset(it)) },
                    idleHeight = 6.dp,
                    activeHeight = 10.dp,
                    modifier = Modifier.weight(1f),
                )
                OffsetButton(
                    label = "+",
                    contentDescription = stringResource(Res.string.increase_lyrics_offset),
                    enabled = offsetMs < MAX_LYRICS_OFFSET_MS,
                    brutalistColor = tokens.brutalistSky,
                ) {
                    haptics.play(Haptic.Select)
                    PlayerSettings.setLyricsOffsetMs(offsetMs + StepMs)
                }
            }
        }

        val resetActive = offsetMs != 0
        Text(
            text = stringResource(Res.string.lyrics_offset_reset).let {
                if (tokens.isBrutalist) it.uppercase() else it
            },
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (tokens.isBrutalist) FontWeight.Bold else FontWeight.W600,
            ),
            color = when {
                tokens.isBrutalist && resetActive -> tokens.brutalistOnAccent(IndustrialPlayerStyle.queueAccent)
                tokens.isBrutalist -> IndustrialPlayerStyle.rim
                else -> Color.White.copy(alpha = if (resetActive) 0.8f else 0.35f)
            },
            modifier = Modifier
                .padding(top = 12.dp)
                .clip(if (tokens.isBrutalist) tokens.fieldShape else CircleShape)
                .then(
                    if (tokens.isBrutalist) {
                        Modifier
                            .background(if (resetActive) IndustrialPlayerStyle.queueAccent else IndustrialPlayerStyle.panel)
                            .border(
                                width = 1.5.dp,
                                color = if (resetActive) IndustrialPlayerStyle.ink else Color(0xFF52504A),
                                shape = tokens.fieldShape,
                            )
                    } else Modifier,
                )
                .clickable(enabled = resetActive) {
                    haptics.play(Haptic.Tap)
                    PlayerSettings.setLyricsOffsetMs(0)
                }
                .padding(horizontal = 18.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun OffsetButton(
    label: String,
    contentDescription: String,
    enabled: Boolean,
    brutalistColor: Color = Color.Unspecified,
    onClick: () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val fillColor = if (tokens.isBrutalist && enabled && brutalistColor != Color.Unspecified) brutalistColor else Color(0xFF1E1E1E)
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .then(
                if (tokens.isBrutalist) {
                    Modifier
                        .clip(tokens.fieldShape)
                        .background(fillColor)
                        .border(1.5.dp, IndustrialPlayerStyle.ink.copy(alpha = if (enabled) 1f else 0.35f), tokens.fieldShape)
                } else Modifier,
            )
            .semantics { this.contentDescription = contentDescription },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = if (tokens.isBrutalist) FontWeight.Bold else FontWeight.W600,
            ),
            color = if (tokens.isBrutalist && enabled) {
                tokens.brutalistOnAccent(fillColor)
            } else {
                Color.White.copy(alpha = if (enabled) 0.85f else 0.25f)
            },
        )
    }
}

private fun offsetToFraction(offsetMs: Int): Float =
    (offsetMs - MIN_LYRICS_OFFSET_MS).toFloat() /
        (MAX_LYRICS_OFFSET_MS - MIN_LYRICS_OFFSET_MS)

private fun fractionToOffset(fraction: Float): Int {
    val raw = MIN_LYRICS_OFFSET_MS +
        fraction.coerceIn(0f, 1f) *
        (MAX_LYRICS_OFFSET_MS - MIN_LYRICS_OFFSET_MS)
    return (raw / StepMs).roundToInt() * StepMs
}

private fun formatOffset(offsetMs: Int): String = String.format(
    Locale.getDefault(),
    "%+.1f s",
    offsetMs / 1_000f,
)
