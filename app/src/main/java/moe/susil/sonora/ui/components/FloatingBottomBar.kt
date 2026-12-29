package moe.susil.sonora.ui.components

import moe.susil.sonora.ui.theme.LocalNocturne
import moe.susil.sonora.ui.theme.Nocturne

import moe.susil.sonora.ui.theme.MidnightTokens
import moe.susil.sonora.ui.theme.brutalistHardShadow

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import kotlin.math.abs
import kotlin.math.roundToInt

data class BottomTab(
    val label: String,
    val icon: ImageVector,
)

/**
 * The gap between the pill's glass edge and the tabs inside it.
 *
 * Apple's selection sits about 4pt in from its tab bar's edge, measured off
 * the WWDC Liquid Glass frames; it was 8 here, then 6.
 *
 * Shared with [GlassNavBar], which is meant to measure the same as this bar
 * rather than merely near it.
 */
internal val PILL_INSET = 4.dp

/**
 * The tab bar's margin at either side of the screen, matched to [BAR_GUTTER]
 * so the MiniPlayer and tab pill share one crisp vertical edge.
 */
internal val NAV_BAR_GUTTER = BAR_GUTTER

/**
 * How far above [floatingBarInsets] the bar sits: on a gesture inset of 15dp
 * this puts its foot 21dp off the screen's edge, where Apple's is.
 */
internal val NAV_BAR_LIFT = 6.dp

/**
 * How far the floating bars stand off the bottom edge: the system navigation
 * bar's inset, but never less than a gesture bar's.
 *
 * With the gesture hint (or the navigation bar itself) switched off that inset
 * is zero, and the tab bar dropped onto the screen's very edge. It keeps the
 * height it has with the hint showing instead. Three-button navigation is
 * taller than the floor, so it still wins there.
 */
internal val floatingBarInsets: WindowInsets
    @Composable get() = WindowInsets.navigationBars.union(WindowInsets(bottom = GESTURE_BAR_FLOOR))

/** A gesture bar's inset — 45px at the test phone's 3x density. */
private val GESTURE_BAR_FLOOR = 15.dp

/**
 * Each tab's own vertical padding, and the counterweight to [PILL_INSET].
 *
 * The pill has no height of its own — it is whatever its contents come to — so
 * taking 2dp off the inset above would have shortened the whole bar by 4. The
 * same 2dp is added back here instead, which leaves the bar's outer height
 * exactly where it was and moves the boundary rather than the bar. The two
 * numbers are a pair: change one and the bar's height moves unless the other
 * moves against it.
 */
internal val TAB_VERTICAL_PADDING = 6.5.dp

/** The gap between a tab's glyph and its label, in both bars. */
internal val TAB_ICON_LABEL_GAP = 1.dp

/**
 * A tab's glyph box. Apple's glyphs stand 21 to 24pt in a bar 61pt tall, a
 * larger share of it than these had at 25dp in 70; at 28 they come out at
 * Apple's sizes, and with the padding above the bar is 62dp.
 */
internal val TAB_ICON_SIZE = 28.dp

/** Keep compact labels legible when the Preview tab shares the available width. */
@Composable
internal fun tabLabelStyle(): TextStyle =
    MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.1.sp)

/**
 * The spring the selection indicator and the tab glyphs both travel on.
 *
 * Damping 0.72 rather than the 0.5 it was: half-damped overshoots two or three
 * times, and a run of diminishing bounces is what makes a control read as a
 * spring rather than as a material. This settles on the second approach — one
 * soft pass beyond the mark and done — which is the difference between bouncy
 * and alive.
 *
 * Stiffness 320 puts the whole movement at roughly a third of a second, quick
 * enough that the tap and the arrival feel like one event.
 */
internal val GlassSpring = spring<Float>(dampingRatio = 0.9f, stiffness = 380f)

/**
 * How far the indicator elongates along its travel, at full stride.
 *
 * This is the part that reads as liquid rather than as a sliding rectangle. A
 * shape crossing a gap under its own momentum does not stay the shape it was:
 * it draws out along the direction it is going and gathers itself back at the
 * end. Driven off how far there is still to go, so it is widest in the middle
 * of the trip and exactly itself once it arrives — no state to keep, and it
 * falls out of a drag for free, since dragging is nothing but a long way still
 * to go.
 *
 * Sixteen percent is enough to be felt and not enough to be caught at: past
 * about a fifth the pill starts reading as a stretched image of itself.
 */
internal const val STRETCH = 0.16f

/**
 * How much of the stretch is taken back out of the indicator's height.
 *
 * Half, not all. Conserving area exactly is what a drop of water does, and it
 * is too much here — the indicator sits behind a glyph that is not deforming
 * with it, and a full counter-squash reads as the pill being crushed rather
 * than drawn. Half keeps the sense of something with a volume to redistribute
 * while leaving the glyph its ground.
 */
internal const val SQUASH = 0.5f

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun FloatingBottomBar(
    tabs: List<BottomTab>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    /** Called when the user taps the currently active tab (scroll-to-top). */
    onActiveTabTap: () -> Unit = {},
) {
    val pillShape = RoundedCornerShape(percent = 50)
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val nocturne = LocalNocturne.current
    val container = if (tokens.isMaterialYou) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val useGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    // The glass settle is exactly the motion "reduce animation" promises to
    // drop — snapping both the indicator's travel and the glyph's pop to
    // their target leaves the tap itself instant rather than eased.
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val glassSpec: AnimationSpec<Float> = when {
        reduceAnimation -> snap()
        tokens.isMaterialYou -> tween(tokens.quickMotionMs)
        lightweightMotion -> tween(145)
        else -> GlassSpring
    }

    var dragOffset by remember { mutableFloatStateOf(0f) }
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)

    var rowSize by remember { mutableStateOf(IntSize.Zero) }
    val gapPx = if (tokens.isMaterialYou) 0f else with(density) { 6.dp.toPx() }
    val n = tabs.size

    // With weight(1f) + spacedBy(gap):
    //   tabWidth = (rowWidth - gap*(n-1)) / n
    //   tab i left edge = i * (tabWidth + gap) = i * (rowWidth + gap) / n
    val tabWidthPx = if (rowSize.width > 0 && n > 0) {
        (rowSize.width - gapPx * (n - 1)) / n
    } else 0f
    val tabStepPx = if (rowSize.width > 0 && n > 0) {
        (rowSize.width + gapPx) / n
    } else 0f

    // The drag below runs in one coroutine for the life of the bar, so it
    // reads everything that can change under it through these. Read plainly,
    // each would stay what it was on the first touch.
    val currentTabStepPx by rememberUpdatedState(tabStepPx)
    val currentLastIndex by rememberUpdatedState(tabs.lastIndex)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)

    var lastHapticTab by remember { mutableIntStateOf(selectedIndex) }

    LaunchedEffect(selectedIndex) {
        dragOffset = 0f
        lastHapticTab = selectedIndex
    }

    val direction = if (androidx.compose.ui.platform.LocalLayoutDirection.current ==
        androidx.compose.ui.unit.LayoutDirection.Rtl) -1f else 1f
    val tabGestures = Modifier
        .onSizeChanged { rowSize = it }
        .pointerInput(direction, tokens.isMaterialYou) {
            // Every drag measures from the tab selected when it starts.
            // A stale index here measured them all from the tab the bar
            // first opened on: a drag right of it still landed, while
            // one to the left clamped back onto it and read as no change.
            var totalDrag = 0f
            var dragStartIndex = currentSelectedIndex
            detectHorizontalDragGestures(
                onDragStart = {
                    totalDrag = 0f
                    dragStartIndex = currentSelectedIndex
                },
                onDragCancel = { dragOffset = 0f },
                onDragEnd = {
                    val step = currentTabStepPx
                    if (step > 0f) {
                        val absoluteIndexFloat = (dragStartIndex + totalDrag / step)
                            .coerceIn(0f, currentLastIndex.toFloat())
                        val newIndex = absoluteIndexFloat.roundToInt()
                        if (newIndex != currentSelectedIndex) {
                            currentOnTabSelected(newIndex)
                        }
                    }
                    dragOffset = 0f
                },
                onHorizontalDrag = { _, delta ->
                    val step = currentTabStepPx
                    if (step <= 0f) return@detectHorizontalDragGestures
                    totalDrag += delta * direction
                    val absoluteIndexFloat = (dragStartIndex + totalDrag / step)
                        .coerceIn(0f, currentLastIndex.toFloat())
                    if (!tokens.isMaterialYou) dragOffset = absoluteIndexFloat * step - currentSelectedIndex * step

                    val approxTab = absoluteIndexFloat.roundToInt()
                    if (approxTab != lastHapticTab) {
                        haptics.play(Haptic.Tick)
                        lastHapticTab = approxTab
                    }
                },
            )
        }

    if (tokens.isMaterialYou) {
        androidx.compose.material3.NavigationBar(
            modifier = modifier.then(tabGestures),
            windowInsets = floatingBarInsets,
            containerColor = container,
            tonalElevation = 0.dp,
        ) {
            tabs.forEachIndexed { index, tab ->
                val active = index == selectedIndex
                NavigationBarItem(
                    selected = active,
                    onClick = {
                        if (active) onActiveTabTap() else haptics.play(Haptic.Select)
                        onTabSelected(index)
                    },
                    icon = { Icon(tab.icon, contentDescription = null) },
                    label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
        return
    }

    val pillTargetPx = if (tabStepPx > 0f) {
        selectedIndex * tabStepPx + dragOffset
    } else 0f

    val animatedPillOffset = animateFloatAsState(
        targetValue = pillTargetPx,
        animationSpec = glassSpec,
        label = "pillOffset",
    )

    val effectiveShape = when {
        tokens.isMaterialYou -> tokens.chromeShape
        tokens.isBrutalist -> tokens.pillShape
        else -> pillShape
    }
    val shadowColor = tokens.shadowColor(MaterialTheme.colorScheme.background)
    val effectiveBorder = if (tokens.isBrutalist) tokens.borderWidth else 0.dp
    Box(
        modifier = modifier
            .windowInsetsPadding(floatingBarInsets)
            .padding(horizontal = NAV_BAR_GUTTER)
            .padding(bottom = NAV_BAR_LIFT)
            .fillMaxWidth()
            .let { mod ->
                if (tokens.isBrutalist) {
                    mod.brutalistHardShadow(tokens.hardShadowOffset, shadowColor, 999.dp)
                } else mod
            }
            .clip(effectiveShape)
            .then(
                if (reduceDynamicBlur || tokens.disableBlur) {
                    Modifier.background(if (tokens.isBrutalist) MaterialTheme.colorScheme.surface else container)
                } else if (useGlass) {
                    Modifier.liquidGlass(shape = pillShape, surfaceTint = if (nocturne) Nocturne.glass else null)
                } else {
                    Modifier.optimizedHazeEffect(
                        state = hazeState,
                        style = HazeMaterials.regular(container),
                    )
                },
            )
            .border(
                if (tokens.isMaterialYou) tokens.borderWidth else if (tokens.isBrutalist) effectiveBorder else GLASS_EDGE_WIDTH,
                if (nocturne) Nocturne.rim else if (tokens.isBrutalist) MaterialTheme.colorScheme.outline
                else if (useGlass && !reduceDynamicBlur) glassEdgeColor()
                else if (tokens.isMaterialYou) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
                effectiveShape,
            )
            .padding(horizontal = PILL_INSET, vertical = PILL_INSET),
    ) {
        if (tabWidthPx > 0f) {
            Box(
                modifier = Modifier
                    .width(with(density) { tabWidthPx.toDp() })
                    .height(with(density) { rowSize.height.toDp() })
                    .graphicsLayer {
                        // Defer frame-by-frame reads to the layer instead of
                        // recomposing the entire navigation bar during motion.
                        val offset = animatedPillOffset.value
                        translationX = offset
                        val lag = if (!lightweightMotion && !tokens.isMaterialYou && tabStepPx > 0f) {
                            (abs(pillTargetPx - offset) / tabStepPx).coerceIn(0f, 1f)
                        } else 0f
                        // Around its own centre, so the indicator draws out
                        // both ways rather than growing a tail off one edge —
                        // a leading edge that ran ahead of the glyph it is
                        // meant to be behind would read as two things moving,
                        // not one thing stretching.
                        scaleX = 1f + lag * STRETCH
                        scaleY = 1f - lag * STRETCH * SQUASH
                    }
                    .clip(effectiveShape)
                    .background(
                        if (tokens.isMaterialYou) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else if (tokens.isBrutalist) {
                            tokens.brutalistAccentAt(selectedIndex, MaterialTheme.colorScheme.background)
                        } else {
                            if (nocturne) Nocturne.selection else if (useGlass) MaterialTheme.colorScheme.primary.copy(alpha = .16f)
                            else MaterialTheme.colorScheme.secondaryContainer
                        },
                    )
                    .then(
                        if (tokens.isBrutalist) {
                            Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, effectiveShape)
                        } else Modifier,
                    ),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(tabGestures),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // A real glass pill samples whatever artwork is behind it, not the
            // theme's surface color, so a fixed onSurfaceVariant gray can lose
            // contrast against it. Glass mode reads luminance off the surface
            // color instead and picks pure black or white, same as the tint
            // Echo's floating nav bar uses for its own liquid glass.
            val glassTint = glassContentColor()
            val adaptiveTint = if (useGlass && !nocturne && !tokens.isBrutalist && !tokens.isMaterialYou) glassTint else null
            val activeAccent = tokens.brutalistAccentAt(selectedIndex, MaterialTheme.colorScheme.background)
            val brutalistSelectedTint = if (tokens.isBrutalist) tokens.brutalistOnAccent(activeAccent) else null
            tabs.forEachIndexed { index, tab ->
                BottomBarItem(
                    tab = tab,
                    selected = index == selectedIndex,
                    glassSpec = glassSpec,
                    selectedTint = if (nocturne) Nocturne.champagne else brutalistSelectedTint ?: adaptiveTint ?: MaterialTheme.colorScheme.onSecondaryContainer,
                    unselectedTint = adaptiveTint?.copy(alpha = 0.78f),
                    onClick = { onTabSelected(index) },
                    onActiveTabTap = onActiveTabTap,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BottomBarItem(
    tab: BottomTab,
    selected: Boolean,
    glassSpec: AnimationSpec<Float>,
    onClick: () -> Unit,
    onActiveTabTap: () -> Unit,
    modifier: Modifier = Modifier,
    /** Overrides the theme's primary/onSurfaceVariant tint — see the glass branch above. */
    selectedTint: Color? = null,
    unselectedTint: Color? = null,
) {
    // The same spring the indicator rides, so the glyph arriving and the glass
    // arriving are one movement rather than two that nearly agree.
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val scale by animateFloatAsState(
        targetValue = if (selected && !tokens.isMaterialYou) 1.08f else 1f,
        animationSpec = glassSpec,
        label = "tabScale",
    )
    val haptics = rememberHaptics()
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val surfaceColor = MaterialTheme.colorScheme.surface
    val brutalistAccent = tokens.brandAccent(surfaceColor)
    val brutalistSelectedTint = tokens.brutalistOnAccent(brutalistAccent)
    val tint by animateColorAsState(
        targetValue = if (selected) {
            when {
                tokens.isMaterialYou -> MaterialTheme.colorScheme.onSecondaryContainer
                selectedTint != null -> selectedTint
                tokens.isBrutalist -> brutalistSelectedTint
                else -> MidnightTokens.brandAccent(surfaceColor)
            }
        } else {
            unselectedTint ?: MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = if (reduced) snap() else tween(tokens.quickMotionMs),
        label = "tabTint",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(if (tokens.isBrutalist) tokens.pillShape else RoundedCornerShape(percent = 50))
            .semantics {
                this.selected = selected
                this.role = Role.Tab
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = if (tokens.isMaterialYou) androidx.compose.foundation.LocalIndication.current else null,
            ) {
                if (selected) {
                    onActiveTabTap()
                } else {
                    haptics.play(Haptic.Select)
                }
                onClick()
            }
            .padding(vertical = TAB_VERTICAL_PADDING),
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(TAB_ICON_SIZE)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
        Spacer(Modifier.height(TAB_ICON_LABEL_GAP))
        Text(
            text = tab.label,
            style = (if (tokens.isMaterialYou) MaterialTheme.typography.labelSmall else tabLabelStyle()).let {
                if (selected) it.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) else it
            },
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
