package moe.susil.sonora.ui.player

import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import moe.susil.sonora.ui.theme.MidnightTokens
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import moe.susil.sonora.ui.theme.LocalDesignTokens
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.ui.utils.containSheetGestures
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal val DRAWER_SHAPE = RoundedCornerShape(topStart = MidnightTokens.sheetRadius, topEnd = MidnightTokens.sheetRadius)

/**
 * The widest the drawer itself gets, however wide the window behind it is.
 *
 * Full-bleed it is fine on a phone and wrong on a tablet: the rows inside are a
 * label and a radio mark, so stretched across a landscape window each one is a
 * word at the far left, a mark at the far right and a hand's width of nothing
 * between them. Matches Material's own [BottomSheetDefaults.SheetMaxWidth], so
 * this drawer and the sheets the rest of the app puts up at the M3 default
 * settle at the same width instead of at two.
 *
 * No effect on a phone, which is narrower than this everywhere it runs.
 */
internal val DRAWER_MAX_WIDTH = 640.dp
internal val ROW_SHAPE = RoundedCornerShape(MidnightTokens.artworkRadius)
internal val SCRIM_COLOR = Color.Black.copy(alpha = 0.5f)

/**
 * How much of its own height the drawer has to be dragged before letting go
 * dismisses it rather than springing back. A quarter is enough to be a decision
 * and little enough that a flick reads as one.
 */
private const val DISMISS_DRAG_FRACTION = 0.25f

/**
 * The bottom-edge drawer shell every player sheet in this package puts up —
 * [AudioOutputSheet] and [ListenTogetherMembersSheet] alike: dark over a
 * scrim, a grab handle, a title, drag down to put it away. Pulled out because
 * the drag gesture, the scrim fade tied to it, and the haze background are
 * identical between the two and worth keeping in exactly one place.
 *
 * Public because a platform's own player sheet draws in it too: the phone's
 * lyrics card goes up in this same shell rather than in a second one that would
 * have to re-learn the drag gesture, the scrim fade and the frosted material.
 */
@Composable
fun PlayerDrawer(
    hazeState: HazeState,
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** Air between the title and whatever the drawer opens with. */
    titleGap: Dp = 14.dp,
    /**
     * The tallest the drawer grows before its rows scroll. Most drawers are a
     * list and want the cap; one whose actions sit at the bottom — the lyrics
     * share — asks for more so they are on screen without a scroll.
     */
    maxHeight: Dp = 560.dp,
    scrollContent: Boolean = true,
    /** The lyrics feature always retains its reading and drawer motion. */
    lyricsMotion: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {

    // How far the drawer has been dragged down, in pixels. Released, it either
    // springs back or goes — see [DISMISS_DRAG_FRACTION].
    val appReduceMotion by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lightweightMotion by PlayerPlatform.host.lightweightMotion.collectAsStateWithLifecycle()
    val reduceMotion = (appReduceMotion || lightweightMotion) && !lyricsMotion
    val latestReduceMotion by rememberUpdatedState(reduceMotion)
    val latestDismiss by rememberUpdatedState(onDismiss)
    val scope = rememberCoroutineScope()
    var drag by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(0) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    // Follow the finger directly. Springing toward every pointer sample adds
    // input latency and leaves the scrim/redraw behind the user's gesture.
    val settleBack: () -> Unit = {
        settleJob?.cancel()
        if (latestReduceMotion || drag <= 0f) {
            drag = 0f
        } else {
            val start = drag
            settleJob = scope.launch {
                animate(start, 0f, animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                )) { value, _ -> drag = value.coerceAtLeast(0f) }
                drag = 0f
            }
        }
    }

    // Flipped on the first composition so the drawer travels up from the edge
    // instead of appearing over the player fully formed.
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    // The drawer's rows scroll, and that scroll takes the finger before the
    // drag detector below ever sees it. So a pull down past the top of the
    // list moves the drawer itself — the way a sheet with a list in it
    // behaves — and pushing back up returns it before the list scrolls again.
    // Everything left over is kept here rather than handed on to the player's
    // sheet, which would otherwise be dragged down along with the drawer.
    //
    // Only where scrolling is dragging, though: see [drawerFollowsListScroll].
    // Where it is not, the connection is left off entirely and the drawer
    // answers to its own drag alone, because a scroll leftover means something
    // else there and must not be read as a pull.
    val dismissOnRelease: () -> Unit = {
        if (height > 0 && drag > height * DISMISS_DRAG_FRACTION) {
            settleJob?.cancel()
            latestDismiss()
        } else settleBack()
    }
    val finishDrag by rememberUpdatedState(dismissOnRelease)
    val drawerScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || drag <= 0f || available.y >= 0f) return Offset.Zero
                settleJob?.cancel()
                val used = available.y.coerceAtLeast(-drag)
                drag += used
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    settleJob?.cancel()
                    drag += available.y
                }
                // Upward leftover is taken only as far as the drawer has already
                // been dragged. Returning all of it would hand the player sheet
                // — the very thing this connection is here to keep clear — the
                // gesture meant to undo the drag, and the drawer would have no
                // way back to where it started, because a list resting on its
                // top consumes nothing and so never produces a pre-scroll to
                // give back.
                if (source == NestedScrollSource.UserInput && drag > 0f && available.y < 0f) {
                    settleJob?.cancel()
                    val used = available.y.coerceAtLeast(-drag)
                    drag += used
                    return Offset(0f, used)
                }
                return available
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drag <= 0f) return Velocity.Zero
                finishDrag()
                return available
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
        }
    }

    val tokens = LocalDesignTokens.current
    val drawerShape = if (tokens.isBrutalist) {
        RoundedCornerShape(topStart = tokens.sheetRadius, topEnd = tokens.sheetRadius)
    } else {
        DRAWER_SHAPE
    }
    val scrimBase = if (tokens.isBrutalist) Color.Black.copy(alpha = 0.72f) else SCRIM_COLOR
    Box(
        modifier = modifier
            .fillMaxSize()
            .containSheetGestures()
            .drawBehind {
                // Read drag/height in draw; the drawer content is not recomposed
                // on each animation frame just to change the dimming color.
                val scrimAlpha = if (height > 0) (1f - drag / height).coerceIn(0f, 1f) else 1f
                drawRect(scrimBase.copy(alpha = scrimBase.alpha * scrimAlpha))
            }
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = shown,
            enter = if (reduceMotion) EnterTransition.None else slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it },
            exit = if (reduceMotion) ExitTransition.None else slideOutVertically(tween(180)) { it },
        ) {
        Column(
            modifier = Modifier
                // Capped so a phone full of rows scrolls inside the drawer
                // rather than growing one into a full-screen page.
                .heightIn(max = maxHeight)
                // Capped before the fill, so [Modifier.fillMaxWidth] fills to
                // the cap rather than to the window. Centred by the parent's
                // own BottomCenter alignment once it is narrower.
                .widthIn(max = DRAWER_MAX_WIDTH)
                .fillMaxWidth()
                .onSizeChanged { height = it.height }
                .offset { IntOffset(0, drag.roundToInt()) }
                .clip(drawerShape)
                .then(
                    if (tokens.isBrutalist) {
                        Modifier
                            .background(Color(0xFF131313))
                            .border(tokens.borderWidth, Color(0xFFF4F2EC), drawerShape)
                    } else {
                        // The ⋯ menu's frost, so the drawers and the menu read as one
                        // material over the player — see [playerMenuSurface].
                        Modifier.playerMenuSurface(DRAWER_SHAPE, hazeState)
                    },
                )
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                )
                // Dragged down to dismiss, like every other sheet in the app.
                // Upward drag is clamped to zero rather than followed: there is
                // nothing above the drawer to reveal.
                .then(if (drawerFollowsListScroll) Modifier.nestedScroll(drawerScroll) else Modifier)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { settleJob?.cancel() },
                        onDragEnd = { finishDrag() },
                        onDragCancel = settleBack,
                    ) { _, delta ->
                        drag = (drag + delta).coerceAtLeast(0f)
                    }
                }
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp, bottom = 20.dp)
                .then(if (scrollContent) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The grab handle every sheet here has, and the thing that says the
            // drawer can be pulled away before anybody tries it.
            Box(
                Modifier
                    .padding(bottom = 12.dp)
                    .size(width = if (tokens.isBrutalist) 44.dp else 36.dp, height = if (tokens.isBrutalist) 5.dp else 4.dp)
                    .clip(CircleShape)
                    .background(if (tokens.isBrutalist) tokens.brutalistYellow else Color.White.copy(alpha = 0.25f)),
            )
            Text(
                text = if (tokens.isBrutalist) title.uppercase() else title,
                style = if (tokens.isBrutalist) {
                    MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                } else {
                    MaterialTheme.typography.titleLarge
                },
                color = if (tokens.isBrutalist) Color(0xFFF4F2EC) else Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, bottom = titleGap),
            )
            content()
        }
        }
    }
}
