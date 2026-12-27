package moe.susil.sonora.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import moe.susil.sonora.ui.theme.brutalistHardShadow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import moe.susil.sonora.ui.haptics.HapticsSettings
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected as semanticsSelected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.ui.graphics.fadingEdges
import moe.susil.sonora.ui.player.PlayerSettings
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/**
 * Apple's segmented control: a squircle track in the tertiary fill, and the
 * selected segment a squircle pill that slides between the others.
 *
 * The proportions are the Liquid Glass mode picker's, but both shapes are flat
 * fills — no backdrop is sampled — so it looks and costs the same whether
 * Liquid Glass is on or off.
 *
 * Every "pick one of these" in the app — Settings' choices, a folder's
 * Songs / Albums / Artists tabs, Search's sources and its YouTube filters.
 *
 * Segments share the track evenly while every label fits its share, take what
 * their labels need and split what is left while the labels fit together, and
 * past that keep their own widths and scroll, faded out at whichever edge has
 * more beyond it. The selection is kept in view.
 */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun PillSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Segments shown but not offered: their labels dimmed, taps ignored. */
    disabled: Set<Int> = emptySet(),
    /** Search filters can opt into outlined individual chips in Brutalist. */
    separateBrutalistChips: Boolean = false,
) {
    if (options.isEmpty()) return
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val separateChips = tokens.isBrutalist && separateBrutalistChips
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    if (tokens.isMaterialYou) {
        val labelStyle = MaterialTheme.typography.labelLarge
        val measure = rememberTextMeasurer()
        val minWidth = remember(options, labelStyle, density, measure) {
            with(density) {
                options.maxOf { measure.measure(it, labelStyle, maxLines = 1).size.width }.toDp() + 56.dp
            }
        }
        val select: (Int) -> Unit = { index ->
            if (index != selectedIndex) {
                if (HapticsSettings.enabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelect(index)
            }
        }
        BoxWithConstraints(modifier.fillMaxWidth()) {
            val step = if (constraints.hasBoundedWidth) maxOf(minWidth, maxWidth / options.size) else minWidth
            val scroll = rememberScrollState()
            val viewport = constraints.maxWidth
            val placed = remember { booleanArrayOf(false) }
            LaunchedEffect(selectedIndex, step, viewport, density) {
                if (selectedIndex in options.indices && constraints.hasBoundedWidth) {
                    val x = with(density) { step.toPx() * (selectedIndex + 0.5f) - viewport / 2f }
                    val target = x.roundToInt().coerceAtLeast(0)
                    if (placed[0] && !reduceAnimation) scroll.animateScrollTo(target) else scroll.scrollTo(target)
                    placed[0] = true
                }
            }
            Box(if (constraints.hasBoundedWidth) Modifier.horizontalScroll(scroll) else Modifier) {
                if (separateBrutalistChips) {
                    androidx.compose.foundation.layout.Row(
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    ) {
                        options.forEachIndexed { index, title ->
                            androidx.compose.material3.FilterChip(
                                modifier = Modifier.width(step - 8.dp),
                                selected = index == selectedIndex,
                                enabled = enabled && index !in disabled,
                                onClick = { select(index) },
                                label = { Text(title, maxLines = 1) },
                            )
                        }
                    }
                } else {
                    androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.width(step * options.size)) {
                        options.forEachIndexed { index, title ->
                            SegmentedButton(
                                selected = index == selectedIndex,
                                enabled = enabled && index !in disabled,
                                onClick = { select(index) },
                                shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(index, options.size),
                                label = { Text(title, maxLines = 1) },
                            )
                        }
                    }
                }
            }
        }
        return
    }
    val baseStyle = MaterialTheme.typography.labelMedium
    val style = if (tokens.isBrutalist) {
        baseStyle.copy(
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            letterSpacing = androidx.compose.ui.unit.TextUnit(if (separateChips) 0f else 0.6f, androidx.compose.ui.unit.TextUnitType.Sp),
        )
    } else baseStyle
    val measurer = rememberTextMeasurer()
    val light = colors.surface.luminance() > 0.5f
    val trackColor = if (tokens.isBrutalist) colors.surface else colors.surfaceContainerHigh
    val brutalistAccent = if (separateChips) {
        if (light) tokens.brutalistYellow else tokens.brutalistMint(colors.background)
    } else tokens.brandAccent(colors.surface)
    val pillColor = when {
        tokens.isBrutalist -> brutalistAccent
        light -> colors.surfaceContainerLowest
        else -> colors.surfaceContainerHighest
    }
    val labelColor = colors.onSurface
    val selectedLabelColor = when {
        tokens.isBrutalist -> tokens.brutalistOnAccent(brutalistAccent)
        else -> labelColor
    }
    val effectiveTrackShape = when {
        tokens.isBrutalist -> tokens.cardShape
        else -> TrackShape
    }
    val effectivePillShape = when {
        tokens.isBrutalist -> tokens.fieldShape
        else -> PillShape
    }
    val selected = selectedIndex.takeIf { it in options.indices }
    val displayOptions = remember(options, tokens.isBrutalist, separateChips) {
        if (tokens.isBrutalist && !separateChips) options.map { it.uppercase() } else options
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .then(if (separateChips) Modifier else Modifier
                .then(if (tokens.isBrutalist) Modifier.brutalistHardShadow(3.dp, tokens.shadowColor(colors.background), tokens.cardRadius) else Modifier)
                .clip(effectiveTrackShape)
                .background(trackColor)
                .then(if (tokens.isBrutalist) Modifier.border(tokens.borderWidth, colors.outline, effectiveTrackShape) else Modifier)),
    ) {
        val inset = with(density) { TRACK_PADDING.toPx() }
        val labelPadding = with(density) { LABEL_PADDING.toPx() }
        val viewport = constraints.maxWidth.toFloat()
        val room = viewport - inset * 2f
        val natural = remember(displayOptions, style, measurer, density) {
            displayOptions.map { label ->
                measurer.measure(label, style, maxLines = 1, softWrap = false).size.width + labelPadding * 2f
            }
        }
        val needed = natural.sum()
        val scrolls = needed > room
        val widths = when {
            scrolls -> natural
            natural.max() * displayOptions.size <= room -> List(displayOptions.size) { room / displayOptions.size }
            else -> natural.map { it + (room - needed) / displayOptions.size }
        }
        val starts = widths.runningFold(inset) { start, width -> start + width }
        val contentWidth = if (scrolls) needed + inset * 2f else viewport

        val motion: AnimationSpec<Float> = if (reduceAnimation) snap() else spring(PILL_DAMPING, Spring.StiffnessMediumLow)
        val pillStart by animateFloatAsState(selected?.let(starts::get) ?: 0f, motion, label = "segmentStart")
        val pillWidth by animateFloatAsState(selected?.let(widths::get) ?: 0f, motion, label = "segmentWidth")

        val scroll = rememberScrollState()
        // The selection centred, as far as the ends allow: there at once the
        // first time, slid there after.
        val placed = remember { booleanArrayOf(false) }
        LaunchedEffect(selected, natural, viewport) {
            if (!scrolls || selected == null) return@LaunchedEffect
            val max = snapshotFlow { scroll.maxValue }.first { it > 0 }
            val centred = (starts[selected] + widths[selected] / 2f - viewport / 2f).roundToInt().coerceIn(0, max)
            if (placed[0] && !reduceAnimation) scroll.animateScrollTo(centred) else scroll.scrollTo(centred)
            placed[0] = true
        }

        Box(
            Modifier
                .fillMaxWidth()
                .then(
                    if (scrolls) {
                        // Out at whichever edge has more beyond it, deepening as
                        // that edge's overflow grows to a fade's width.
                        val fadePx = with(density) { EDGE_FADE.toPx() }
                        Modifier
                            .fadingEdges(
                                EDGE_FADE,
                                start = { scroll.value / fadePx },
                                end = { (scroll.maxValue - scroll.value) / fadePx },
                            )
                            .horizontalScroll(scroll)
                    } else {
                        Modifier
                    },
                ),
        ) {
            Box(
                Modifier
                    .width(with(density) { contentWidth.toDp() })
                    .padding(vertical = TRACK_PADDING),
            ) {
                if (selected != null && !separateChips) {
                    Box(
                        Modifier
                            .matchParentSize()
                            // Read here rather than in composition, so the slide
                            // relays this box out and recomposes nothing.
                            .layout { measurable, constraints ->
                                val width = pillWidth.roundToInt().coerceAtLeast(0)
                                val placeable = measurable.measure(Constraints.fixed(width, constraints.maxHeight))
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.place(pillStart.roundToInt(), 0)
                                }
                            }
                            .clip(effectivePillShape)
                            .background(pillColor),
                    )
                }
                displayOptions.forEachIndexed { index, label ->
                    val textColor = if (index == selected) selectedLabelColor else labelColor
                    Box(
                        modifier = Modifier
                            .atX(starts[index])
                            .width(with(density) { widths[index].toDp() })
                            .then(if (separateChips) Modifier.padding(horizontal = 2.dp)
                                .clip(effectivePillShape)
                                .background(if (index == selected) pillColor else trackColor)
                                .border(1.dp, colors.outline, effectivePillShape) else Modifier)
                            .semantics {
                                this.semanticsSelected = index == selected
                                this.role = Role.Tab
                            }
                            .clickable(
                                enabled = enabled && index !in disabled,
                                interactionSource = null,
                                indication = null,
                            ) {
                                if (index != selected) {
                                    if (HapticsSettings.enabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelect(index)
                                }
                            }
                            .padding(vertical = LABEL_VERTICAL_PADDING),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = style,
                            color = if (index in disabled) textColor.copy(alpha = DISABLED_LABEL_ALPHA) else textColor,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

/** Placed [x] pixels along. */
private fun Modifier.atX(x: Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.place(IntOffset(x.roundToInt(), 0)) }
}

private val TrackShape = SquirclePillShape()
private val PillShape = SquirclePillShape()

private val TRACK_PADDING = 4.dp
/** Air either side of a label: past this a segment reads as a word, not a cramped tab. */
private val LABEL_PADDING = 18.dp
private val LABEL_VERTICAL_PADDING = 11.dp
private val EDGE_FADE = 28.dp
private const val PILL_DAMPING = 0.8f
private const val DISABLED_LABEL_ALPHA = 0.3f
