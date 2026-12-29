package moe.susil.sonora.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.data.settings.AppSettings
import androidx.compose.foundation.border
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.theme.brutalistHardShadow
import androidx.compose.ui.text.font.FontWeight
import moe.susil.sonora.ui.player.playerBarSurface
import dev.chrisbanes.haze.HazeState

/** A unique queue result, so repeating the same action restarts its lifetime. */
data class QueueActionNotice(
    val id: Int,
    val message: String,
)

/** Brief queue confirmation shown immediately above the mini player. */
@Composable
fun QueueActionNoticeHost(
    notice: QueueActionNotice?,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    hazeState: HazeState? = null,
) {
    val tokens = LocalDesignTokens.current
    val scheme = MaterialTheme.colorScheme
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()

    val lightweight by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val reduceBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val glass = hazeState != null && !tokens.reduceDynamicBlur(reduceBlur) && !lightweight
    val foreground = when {
        tokens.isMaterialYou -> scheme.inverseOnSurface
        tokens.isBrutalist -> scheme.onSurface
        else -> Color.White
    }
    AnimatedContent(
        targetState = notice,
        transitionSpec = {
            if (reduceAnimation || lightweight) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                (fadeIn(tween(tokens.quickMotionMs)) + slideInVertically(tween(tokens.standardMotionMs)) { height -> height / 3 }) togetherWith
                    (fadeOut(tween(tokens.quickMotionMs)) + slideOutVertically(tween(tokens.quickMotionMs)) { height -> height / 3 })
            }
        },
        contentKey = { it?.id },
        label = "queueActionNotice",
        modifier = modifier.fillMaxWidth(),
    ) { current ->
        if (current != null) {
            val shape = if (tokens.isBrutalist || tokens.isMaterialYou) {
                tokens.cardShape
            } else {
                RoundedCornerShape(if (hazeState != null) moe.susil.sonora.ui.theme.MidnightTokens.artworkRadius else moe.susil.sonora.ui.theme.MidnightTokens.fieldRadius)
            }
            Surface(
                color = when {
                    tokens.isBrutalist -> scheme.surface
                    tokens.isMaterialYou -> scheme.inverseSurface
                    glass -> Color.Transparent
                    else -> moe.susil.sonora.ui.theme.MidnightTokens.darkSurfaceFocused
                },
                contentColor = foreground,
                shape = shape,
                shadowElevation = if (glass || tokens.isBrutalist) 0.dp else 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
                    .let { mod ->
                        if (tokens.isBrutalist) {
                            mod
                                .brutalistHardShadow(3.dp, tokens.shadowColor(scheme.background), tokens.cardRadius)
                                .border(tokens.borderWidth, scheme.outline, shape)
                        } else if (glass && hazeState != null) {
                            mod.playerBarSurface(RoundedCornerShape(16.dp), hazeState)
                        } else mod
                    }
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = current.message,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (tokens.isBrutalist) FontWeight.Bold else FontWeight.Normal,
                        ),
                        color = foreground,
                        modifier = Modifier.weight(1f).padding(vertical = 16.dp),
                    )
                    if (current.id == notice?.id && actionLabel != null && onAction != null) {
                        TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(
                                text = if (tokens.isBrutalist) actionLabel.uppercase() else actionLabel,
                                fontWeight = if (tokens.isBrutalist) FontWeight.Bold else FontWeight.W600,
                                color = if (tokens.isBrutalist) tokens.brandAccent(scheme.surface) else foreground,
                            )
                        }
                    }
                }
            }
        }
    }
}
