package moe.susil.sonora.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.data.settings.AppSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics

/**
 * Compact switch using the selected Sonora design language.
 * A null callback leaves the enclosing row as the sole interactive target.
 * The interactive track retains a minimum 48dp touch target.
 */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") colors: SwitchColors? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val tokens = LocalDesignTokens.current
    // Use the native Material control rather than restyling the iOS track.
    if (tokens.isMaterialYou) {
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = modifier,
            thumbContent = thumbContent,
            colors = colors ?: androidx.compose.material3.SwitchDefaults.colors(),
        )
        val haptics = rememberHaptics()
        var settled by remember { mutableStateOf(false) }
        LaunchedEffect(checked) {
            if (settled && enabled) haptics.play(if (checked) Haptic.ToggleOn else Haptic.ToggleOff)
            settled = true
        }
        return
    }
    val dark = scheme.background.luminance() < 0.5f
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val reduceMotion = reduceAnimation || lightweightMotion
    val trackShape = if (tokens.isBrutalist) RoundedCornerShape(9.dp) else CircleShape
    val thumbShape = if (tokens.isBrutalist) RoundedCornerShape(6.dp) else CircleShape
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val position by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 700f),
        label = "iosSwitchThumb",
    )
    val stretch by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 1.08f else 1f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.7f, stiffness = 900f),
        label = "iosSwitchStretch",
    )
    val trackTarget = when {
        tokens.isBrutalist && checked -> if (dark) tokens.brutalistMint(scheme.background) else tokens.brutalistYellow
        tokens.isBrutalist -> scheme.surfaceContainerHighest
        checked && dark -> Color(0xFF30D158)
        checked -> Color(0xFF34C759)
        else -> Color(0xFF8E8E93).copy(alpha = if (dark) 0.36f else 0.22f)
    }
    val track by animateColorAsState(
        targetValue = trackTarget,
        animationSpec = if (reduceMotion) snap() else spring(),
        label = "midnightSwitchTrack",
    )
    val thumb = if (tokens.isBrutalist) tokens.brutalistOnAccent(trackTarget) else Color.White
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr

    val haptics = rememberHaptics()
    // Skips the first run, so a switch scrolling into view stays quiet.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(checked) {
        if (settled) haptics.play(if (checked) Haptic.ToggleOn else Haptic.ToggleOff)
        settled = true
    }

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .then(
                if (onCheckedChange != null) {
                    Modifier.minimumInteractiveComponentSize().toggleable(
                        value = checked,
                        enabled = enabled,
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Switch,
                        onValueChange = onCheckedChange,
                    )
                } else {
                    Modifier
                },
            )
            .size(TrackWidth, TrackHeight)
            .clip(trackShape)
            .background(track)
            .then(if (tokens.isBrutalist) Modifier.border(tokens.borderWidth, scheme.outline, trackShape) else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    val travel = (TrackWidth - ThumbWidth - ThumbPadding * 2).toPx()
                    val x = ThumbPadding.toPx() + travel * position
                    translationX = if (ltr) x else -x
                    // Grows from the edge it is leaving, so the stretch reads
                    // as reaching toward the other side.
                    transformOrigin = TransformOrigin(if (checked == ltr) 1f else 0f, 0.5f)
                    scaleX = stretch
                }
                .size(ThumbWidth, ThumbHeight)
                .then(if (tokens.isBrutalist) Modifier else Modifier.shadow(1.dp, thumbShape))
                .background(thumb, thumbShape),
        )
    }
}

private val TrackWidth = 52.dp
private val TrackHeight = 28.dp
private val ThumbWidth = 22.dp
private val ThumbHeight = 22.dp
private val ThumbPadding = 3.dp
