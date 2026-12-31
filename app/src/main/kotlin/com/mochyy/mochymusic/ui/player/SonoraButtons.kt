package com.mochyy.mochymusic.ui.player

import com.mochyy.mochymusic.constants.CrossmixMode
import com.mochyy.mochymusic.constants.CrossmixModeKey
import com.mochyy.mochymusic.constants.CrossfadeEnabledKey
import com.mochyy.mochymusic.constants.DefaultTransitionMode
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.utils.rememberEnumPreference
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.mochyy.mochymusic.R

@Composable
internal fun SonoraStar(liked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    SonoraTitleButton(if (liked) SonoraGlyphs.StarFilled else SonoraGlyphs.Star,
        if (liked) R.string.action_remove_like else R.string.action_like, modifier, onClick)
}

@Composable
internal fun SonoraMore(modifier: Modifier, onClick: () -> Unit) {
    SonoraTitleButton(SonoraGlyphs.More, R.string.more_options, modifier, onClick)
}

@Composable
private fun SonoraTitleButton(icon: ImageVector, label: Int, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .9f else 1f, label = "titlePress")
    Box(modifier.size(34.dp).clickable(source, null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(icon, stringResource(label), Modifier.size(25.dp).scale(scale), tint = Color.White)
    }
}

@Composable
internal fun SonoraQueueModes(
    shuffle: Boolean, repeat: Int, autoplay: Boolean,
    onShuffle: () -> Unit, onRepeat: () -> Unit, onAutoplay: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().wrapContentWidth().widthIn(max = SonoraPlayerWidth).fillMaxWidth().padding(horizontal = SonoraGutter, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Mode(SonoraGlyphs.QueueShuffle, R.string.shuffle, shuffle, onShuffle)
        Mode(if (repeat == Player.REPEAT_MODE_ONE) SonoraGlyphs.QueueRepeatOne else SonoraGlyphs.QueueRepeat,
            when (repeat) {
                Player.REPEAT_MODE_ONE -> R.string.repeat_mode_one
                Player.REPEAT_MODE_ALL -> R.string.repeat_mode_all
                else -> R.string.repeat_mode_off
            }, repeat != Player.REPEAT_MODE_OFF, onRepeat)
        Mode(SonoraGlyphs.Infinity, R.string.auto_load_more, autoplay, onAutoplay)
        val (mode, setMode) = rememberEnumPreference(CrossmixModeKey, defaultValue = DefaultTransitionMode)
        val (_, setCrossfade) = rememberPreference(CrossfadeEnabledKey, defaultValue = false)
        val mixing = mode == CrossmixMode.CROSSMIX
        Mode(SonoraGlyphs.QueueAutoMix, R.string.transition_crossmix, mixing) {
            setMode(if (mixing) CrossmixMode.OFF else CrossmixMode.CROSSMIX)
            setCrossfade(!mixing)
        }
    }
}

@Composable
private fun RowScope.Mode(icon: ImageVector, label: Int, active: Boolean, action: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .96f else 1f, label = "modePress")
    val fill by animateColorAsState(Color.White.copy(alpha = if (active) .76f else .14f), label = "modeFill")
    val ink by animateColorAsState(if (active) Color.Black.copy(alpha = .9f) else Color.White, label = "modeInk")
    Box(Modifier.weight(1f).height(48.dp).semantics { selected = active }
        .clickable(source, null, role = Role.Button, onClick = action), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(36.dp).scale(scale).background(fill, CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(icon, stringResource(label), Modifier.size(24.dp), tint = ink)
        }
    }
}

// Original Sonora player artwork from sharedUi's SonoraIcons.
internal object SonoraGlyphs {
    internal val QueueAutoMix: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_queue_automix",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                moveTo(11.7f, 16.5f)
                arcToRelative(5.65f, 5.65f, 0f, isMoreThanHalf = true, isPositiveArc = true, 0f, -9f)
            }
            path(fill = stroke, pathFillType = PathFillType.EvenOdd) {
                moveTo(9.4f, 12f)
                arcToRelative(5.8f, 5.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 11.6f, 0f)
                arcToRelative(5.8f, 5.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, -11.6f, 0f)
                close()
                moveTo(13.8f, 12f)
                arcToRelative(1.4f, 1.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2.8f, 0f)
                arcToRelative(1.4f, 1.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2.8f, 0f)
                close()
            }
        }.build()
    }

    val More by lazy {
        ImageVector.Builder("More", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = stroke) {
                for (x in listOf(6f, 12f, 18f)) {
                    moveTo(x - 2f, 12f)
                    arcToRelative(2f, 2f, 0f, false, true, 4f, 0f)
                    arcToRelative(2f, 2f, 0f, false, true, -4f, 0f)
                    close()
                }
            }
        }.build()
    }

    private const val STROKE = 2.2f
    private val stroke = SolidColor(Color.Black)

    /** Compact list and quotation-bubble shapes used by the player controls. */
    val Queue: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_queue", defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                for (y in listOf(6f, 12f, 18f)) {
                    moveTo(8f, y)
                    lineTo(21f, y)
                }
            }
            path(fill = stroke) {
                for (y in listOf(6f, 12f, 18f)) {
                    moveTo(4.35f, y)
                    arcToRelative(1.25f, 1.25f, 0f, true, true, -2.5f, 0f)
                    arcToRelative(1.25f, 1.25f, 0f, true, true, 2.5f, 0f)
                    close()
                }
            }
        }.build()
    }

    val LyricsQuote: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_lyrics_quote", defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke, strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 3.5f)
                lineTo(18f, 3.5f)
                quadTo(21f, 3.5f, 21f, 6.5f)
                lineTo(21f, 15f)
                quadTo(21f, 18f, 18f, 18f)
                lineTo(10f, 18f)
                lineTo(6f, 21f)
                lineTo(6f, 18f)
                quadTo(3f, 18f, 3f, 15f)
                lineTo(3f, 6.5f)
                quadTo(3f, 3.5f, 6f, 3.5f)
                close()
            }
            path(fill = stroke) {
                for (x in listOf(7.6f, 12.8f)) {
                    moveTo(x, 8f)
                    lineTo(x + 3f, 8f)
                    lineTo(x + 3f, 11.1f)
                    quadTo(x + 3f, 13.2f, x + 0.5f, 13.7f)
                    lineTo(x + 0.5f, 12.3f)
                    quadTo(x + 1.7f, 12f, x + 1.7f, 11f)
                    lineTo(x, 11f)
                    close()
                }
            }
        }.build()
    }
    internal val QueueRepeat: ImageVector by lazy { queueRepeatGlyph("bc_queue_repeat", one = false) }
    internal val QueueRepeatOne: ImageVector by lazy { queueRepeatGlyph("bc_queue_repeat_one", one = true) }

    /**
     * The queue's glyphs share one weight and footprint with [Infinity] and
     * [QueueAutoMix] beside them: about 18 x 13 including the stroke, at
     * [QUEUE_MODE_STROKE]. Shuffle and repeat carry more lines than the
     * lemniscate, so at the family's [STROKE] they read heavier than it.
     */
    private const val QUEUE_MODE_STROKE = 2f

    /** [Shuffle] drawn to the queue's playback-mode footprint and weight. */
    internal val QueueShuffle: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_queue_shuffle",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = QUEUE_MODE_STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Strand that crosses downwards, with its arrow head
                moveTo(4f, 8.4f); lineTo(7.4f, 8.4f); lineTo(15.6f, 15.6f); lineTo(20f, 15.6f)
                moveTo(17.9f, 13.5f); lineTo(20f, 15.6f); lineTo(17.9f, 17.7f)
                // Strand that crosses upwards, broken around the intersection
                moveTo(4f, 15.6f); lineTo(7.4f, 15.6f); lineTo(9.9f, 13.4f)
                moveTo(13.1f, 10.6f); lineTo(15.6f, 8.4f); lineTo(20f, 8.4f)
                moveTo(17.9f, 6.3f); lineTo(20f, 8.4f); lineTo(17.9f, 10.5f)
            }
        }.build()
    }

    /** The queue's rounded counter-running arrows; One shortens the top run for the numeral. */
    private fun queueRepeatGlyph(name: String, one: Boolean): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            val upperTip = if (one) 15.6f else 19.5f
            val upperShoulder = upperTip - 2.2f
            path(
                stroke = stroke,
                strokeLineWidth = QUEUE_MODE_STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.5f, 11.2f)
                curveTo(4.5f, 9.4f, 5.9f, 8f, 7.7f, 8f)
                lineTo(upperTip, 8f)
                moveTo(upperShoulder, 5.8f); lineTo(upperTip, 8f); lineTo(upperShoulder, 10.2f)

                moveTo(19.5f, 12.8f)
                curveTo(19.5f, 14.6f, 18.1f, 16f, 16.3f, 16f)
                lineTo(4.5f, 16f)
                moveTo(6.7f, 13.8f); lineTo(4.5f, 16f); lineTo(6.7f, 18.2f)
            }
            if (one) {
                path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                    moveTo(18.1f, 6.6f); lineTo(19.6f, 5.6f); lineTo(19.6f, 10.4f)
                }
            }
        }.build()

    val Infinity: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_infinity",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 12f)
                curveTo(10.1f, 9.1f, 8.7f, 8f, 7.1f, 8f)
                arcToRelative(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0f, 8f)
                curveTo(8.7f, 16f, 10.1f, 14.9f, 12f, 12f)
                curveTo(13.9f, 9.1f, 15.3f, 8f, 16.9f, 8f)
                arcToRelative(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0f, 8f)
                curveTo(15.3f, 16f, 13.9f, 14.9f, 12f, 12f)
            }
        }.build()
    }
    val Star: ImageVector by lazy { star("bc_star", filled = false) }

    val StarFilled: ImageVector by lazy { star("bc_star_filled", filled = true) }

    private fun star(name: String, filled: Boolean): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = PLAYER_TOP_STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                fill = if (filled) stroke else null,
            ) {
                // Outer radius 9, inner 0.44 of it, centred on its own bounds
                // so the shorter lower half doesn't sit the star high.
                moveTo(12f, 3.86f)
                lineTo(14.33f, 9.66f)
                lineTo(20.56f, 10.08f)
                lineTo(15.77f, 14.08f)
                lineTo(17.29f, 20.14f)
                lineTo(12f, 16.82f)
                lineTo(6.71f, 20.14f)
                lineTo(8.23f, 14.08f)
                lineTo(3.44f, 10.08f)
                lineTo(9.67f, 9.66f)
                close()
            }
        }.build()

    /** The weight of the glyphs beside the player's title: [Star] and [Share]. */
    private const val PLAYER_TOP_STROKE = 1.6f
}
