package moe.susil.sonora.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material.icons.Icons
import moe.susil.sonora.ui.icons.SfIcons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import moe.susil.sonora.R
import moe.susil.sonora.data.model.Account
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.ui.theme.stableStatusBarInsets
import moe.susil.sonora.ui.theme.brutalistHardShadow
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import kotlin.math.roundToInt

/**
 * The bar's own height, above whatever inset it is sitting under.
 *
 * The single source of truth for it: the bar lays itself out to this, and
 * everything that has to clear the bar — page content padding, either top
 * backdrop, fixed headers that sit directly beneath it — measures from here
 * rather than from a copy of the number.
 */
val TopBarContentHeight = 52.dp

/**
 * The breathing room between the bar's bottom edge and the first thing under
 * it, so content rests below the glass instead of against it.
 */
val TopBarContentGap = 12.dp

/** Between a filling accessory and the actions pill. */
private val ACCESSORY_GAP = 8.dp

/**
 * How far down the window the bar actually ends: the status bar inset it is
 * pinned under, plus its own height.
 *
 * This has to be read at composition rather than baked in as a constant — the
 * inset is a property of the device and of the window, not of the app. A phone
 * with a cutout, one without, and a freeform window with no status bar at all
 * are all different numbers, and a fixed guess is wrong on all but one of them:
 * too tight and content is clipped under the bar, too loose and every page
 * opens on a band of empty space.
 *
 * The inset is read whether the status bar is showing or not: the player can
 * hide it while it is open, and every page under the player would otherwise
 * slide up into the space it left behind.
 */
@Composable
fun topBarHeight(): Dp =
    stableStatusBarInsets().asPaddingValues().calculateTopPadding() +
        if (moe.susil.sonora.ui.theme.LocalDesignTokens.current.isMaterialYou) 64.dp else TopBarContentHeight

/**
 * Where page content should start: clear of the bar, plus [TopBarContentGap].
 */
@Composable
fun topBarContentPadding(): Dp = topBarHeight() + TopBarContentGap

/**
 * The top bar's content — back affordance, search, brand and actions — over no blur of its
 * own.
 *
 * The app mounts it with [transparentBackdrop] and [artworkPageChrome] on every
 * page, in either material: no full-width pane, just floating circles over the
 * shared top gradient — liquid glass when that is on, the navbar's blur when it
 * is not. The bounded-pane path ([TopBarBlur] underneath, lower hairline, solid
 * fill under Reduce dynamic blur) is kept for previews only.
 *
 * Page titles belong to the content, never to the navigation chrome.
 */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun FrostedTopBar(
    modifier: Modifier = Modifier,
    /** Leaves the whole bar transparent so the page's own top gradient is the backdrop. */
    transparentBackdrop: Boolean = false,
    /** Circular back surface for artwork-led pages. */
    artworkPageChrome: Boolean = false,
    /** Source sampled by floating top-bar surfaces when liquid glass is off. */
    backButtonHazeState: HazeState? = null,
    onBack: (() -> Unit)? = null,
    refreshing: Boolean = false,
    // A lambda, not a value: the drag changes every frame, and reading it in
    // the caller would recompose the whole app on each one.
    pullFraction: () -> Float = { 0f },
    /**
     * A page control filling the bar from the leading gutter to [actions] — the
     * Search tab's field — set on a pill of its own; see [AccessoryPill].
     * Root tabs have no back button there for it to collide with.
     */
    accessory: (@Composable () -> Unit)? = null,
    /** Leading brand mark shown on root tabs when no back button or accessory is active. */
    leadingBrand: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    if (moe.susil.sonora.ui.theme.LocalDesignTokens.current.isMaterialYou) {
        val overlay = onBack == null && accessory == null && leadingBrand == null
        Column(modifier.fillMaxWidth()) {
            androidx.compose.material3.TopAppBar(
                windowInsets = stableStatusBarInsets(),
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                    containerColor = if (overlay) Color.Transparent else MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(SfIcons.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    }
                },
                title = {
                    if (accessory != null) AccessoryPill(content = accessory)
                    else if (onBack == null) leadingBrand?.invoke()
                },
                actions = { actions() },
            )
            RefreshPuck(refreshing, pullFraction)
        }
        return
    }
    val reduceDynamicBlur = moe.susil.sonora.ui.theme.LocalDesignTokens.current.reduceDynamicBlur(
        AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle().value,
    )
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val useFloatingChrome = artworkPageChrome ||
        (LocalLiquidGlassEnabled.current && isGlassSupported())
    // Midnight's bounded bar uses a hairline whether blurred or solid.
    // Transparent pages and Brutalist chrome have no visible pane edge.
    val dividerColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.outline.copy(
            alpha = when {
                transparentBackdrop -> 0f
                else -> 0.6f
            },
        ),
        animationSpec = if (reduceAnimation) androidx.compose.animation.core.snap() else tween(220),
        label = "topBarDivider",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (reduceDynamicBlur && !transparentBackdrop) {
                    Modifier.background(MaterialTheme.colorScheme.surface)
                } else Modifier,
            ),
    ) {
        val edge = if (useFloatingChrome) BAR_GUTTER else 4.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(stableStatusBarInsets())
                .height(TopBarContentHeight),
        ) {
            // Every pushed page retains its back affordance.
            if (onBack != null) {
                if (useFloatingChrome) {
                    ArtworkPageBackButton(
                        onClick = onBack,
                        hazeState = backButtonHazeState,
                        // The surface edge aligns with the floating navbar. The
                        // padding belongs outside the circle; its icon remains
                        // centred in the same 44dp control in every material.
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = BAR_GUTTER),
                    )
                } else {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp),
                    ) {
                        Icon(
                            SfIcons.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            val showBrand = leadingBrand != null && onBack == null && accessory == null
            // Reserve room for the trailing actions before measuring the brand or search field.
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .then(
                        if (accessory != null || showBrand) Modifier.fillMaxWidth().padding(
                            start = if (showBrand && !useFloatingChrome) 12.dp else edge,
                        ) else Modifier,
                    )
                    // The page's gutter (the navbar keeps Apple's wider one);
                    // the pill's inset below is internal padding around the
                    // icons, not extra margin.
                    .padding(end = edge),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (accessory != null) {
                    Box(Modifier.weight(1f)) {
                        AccessoryPill(content = accessory)
                    }
                    Spacer(Modifier.width(ACCESSORY_GAP))
                }
                if (showBrand && leadingBrand != null) {
                    Box(Modifier.weight(1f)) {
                        if (useFloatingChrome) {
                            ArtworkPageBrandPill(hazeState = backButtonHazeState, content = leadingBrand)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                                    leadingBrand()
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(ACCESSORY_GAP))
                }
                if (useFloatingChrome) {
                    ArtworkPageActions(
                        hazeState = backButtonHazeState,
                        content = actions,
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        actions()
                    }
                }
            }
        }
        val topBarTokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
        // Brutalist root and detail pages share this transparent chrome.
        // A fixed outline here would sit above scrolling chips, art and rows.
        if (!topBarTokens.isBrutalist) {
            HorizontalDivider(thickness = 0.5.dp, color = dividerColor)
        }
        RefreshPuck(refreshing = refreshing, pullFraction = pullFraction)
    }
}

/** Circular floating back affordance, material-matched to the navbar. */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
private fun ArtworkPageBackButton(
    onClick: () -> Unit,
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
) {
    val shape = CircleShape
    val reduceDynamicBlur = moe.susil.sonora.ui.theme.LocalDesignTokens.current.reduceDynamicBlur(
        AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle().value,
    )
    val useLiquidGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val contentColor = if (useLiquidGlass && !reduceDynamicBlur) {
        glassContentColor()
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(TOP_CONTROL_SIZE)
            .then(artworkPageSurface(shape = shape, hazeState = hazeState)),
    ) {
        Icon(
            SfIcons.ArrowBack,
            contentDescription = stringResource(R.string.back),
            tint = contentColor,
        )
    }
}

/** Leading capsule on root tabs such as Home to display the Sonora brand mark. */
@Composable
private fun ArtworkPageBrandPill(
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduceDynamicBlur = moe.susil.sonora.ui.theme.LocalDesignTokens.current.reduceDynamicBlur(
        AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle().value,
    )
    val useLiquidGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val contentColor = if (useLiquidGlass && !reduceDynamicBlur) {
        glassContentColor()
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier
            .height(TOP_CONTROL_SIZE)
            .then(artworkPageSurface(shape = CircleShape, hazeState = hazeState))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

/** One shared pill for every action at the right of a floating top bar. */
@Composable
private fun ArtworkPageActions(
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    ActionsRow(
        modifier = modifier
            .then(artworkPageSurface(shape = CircleShape, hazeState = hazeState))
            // Keep the right edge fixed while a new action opens room to its
            // left. The surface itself therefore grows instead of jumping to
            // its new width in a single frame.
            .then(
                if (reduceAnimation) {
                    Modifier
                } else {
                    Modifier.animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                },
            )
            // One profile target with no inset is a true circle, the back
            // button's size. Once another action exists, Apple's inset opens at
            // both ends. This is layout padding inside the surface, not an
            // outer margin, so BAR_GUTTER remains unchanged.
            .artworkActionEdgePadding(),
    ) {
        // Apple's pill is as tall as its back button, 44pt, where the actions'
        // own 48dp touch targets stood it 4dp taller than the circle beside it.
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides TOP_CONTROL_SIZE) {
            content()
        }
    }
}

/**
 * The actions side by side, centred on the pill's height, with Apple's gap
 * between each and the one before it.
 *
 * Each gap opens with the width of the action after it, so one sliding in from
 * nothing — the download ring — brings its gap with it rather than the row
 * jumping by a gap's width the frame it appears.
 */
@Composable
private fun ActionsRow(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val target = TOP_CONTROL_SIZE.roundToPx()
        val gap = ACTION_GAP.toPx()
        val gaps = placeables.mapIndexed { index, placeable ->
            if (index == 0) 0 else (gap * (placeable.width.toFloat() / target).coerceIn(0f, 1f)).roundToInt()
        }
        val width = placeables.sumOf { it.width } + gaps.sum()
        val height = placeables.maxOfOrNull { it.height } ?: 0
        layout(width, height) {
            var x = 0
            placeables.forEachIndexed { index, placeable ->
                x += gaps[index]
                placeable.placeRelative(x, (height - placeable.height) / 2)
                x += placeable.width
            }
        }
    }
}

/**
 * The bar's accessory — the Search tab's field — as a squircle pill at the
 * height of the controls beside it, in the field's own solid fill.
 *
 * Deliberately the same with Liquid Glass on as off: the field is somewhere
 * to type, and on glass its hint and text took the glass's content colour
 * over whatever page was scrolling under it. The controls beside it still
 * follow the glass setting.
 */
@Composable
private fun AccessoryPill(content: @Composable () -> Unit) {
    val material = moe.susil.sonora.ui.theme.LocalDesignTokens.current.isMaterialYou
    val shape = if (material) androidx.compose.foundation.shape.CircleShape else remember { SquirclePillShape() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (material) 56.dp else TOP_CONTROL_SIZE)
            .clip(shape)
            .background(if (material) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceVariant),
    ) {
        CompositionLocalProvider(LocalSearchFieldOnSurface provides true, content = content)
    }
}

/**
 * Edge padding that collapses only for the profile-only state.
 *
 * Invisible/animating action slots can measure between zero and a full target,
 * so the natural content width—not the number of emitted composables—is the
 * reliable source of truth. At exactly one icon target the pill stays circular;
 * above that it gains Apple's inset while retaining fully round ends.
 */
private fun Modifier.artworkActionEdgePadding(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0))
    val oneActionWidth = TOP_CONTROL_SIZE.roundToPx()
    val extraActionFraction = ((placeable.width - oneActionWidth).toFloat() / oneActionWidth)
        .coerceIn(0f, 1f)
    val edgePadding = (ACTION_EDGE_INSET.roundToPx() * extraActionFraction).roundToInt()
    val width = (placeable.width + edgePadding * 2).coerceIn(constraints.minWidth, constraints.maxWidth)

    layout(width, placeable.height) {
        placeable.placeRelative(edgePadding, 0)
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
private fun artworkPageSurface(
    shape: CornerBasedShape,
    hazeState: HazeState?,
): Modifier {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val container = colors.surface
    val reduceDynamicBlur = moe.susil.sonora.ui.theme.LocalDesignTokens.current.reduceDynamicBlur(
        AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle().value,
    )
    val useLiquidGlass = LocalLiquidGlassEnabled.current && isGlassSupported() && !reduceDynamicBlur && !tokens.disableBlur
    val effectiveShape = if (tokens.isBrutalist) androidx.compose.foundation.shape.RoundedCornerShape(tokens.chromeRadius) else shape

    return Modifier
        .let { mod ->
            if (tokens.isBrutalist) {
                mod.brutalistHardShadow(2.dp, tokens.shadowColor(colors.background), tokens.chromeRadius)
            } else mod
        }
        .clip(effectiveShape)
        .then(
            when {
                tokens.isBrutalist -> Modifier.background(container)
                useLiquidGlass -> Modifier.liquidGlass(shape)
                reduceDynamicBlur || hazeState == null -> Modifier.background(container)
                else -> Modifier.optimizedHazeEffect(
                    state = hazeState,
                    style = HazeMaterials.regular(container),
                )
            },
        )
        // Keep the same explicit hairline as FloatingBottomBar. Liquid glass
        // also has its refractive highlight, but the navbar retains this edge
        // so these surfaces do as well.
        .border(
            if (tokens.isBrutalist) tokens.borderWidth else GLASS_EDGE_WIDTH,
            when {
                tokens.isBrutalist -> colors.outline
                useLiquidGlass -> glassEdgeColor()
                else -> colors.outlineVariant
            },
            effectiveShape,
        )
}

/**
 * The account affordance at the right end of the bar.
 *
 * It is the signed-in Google account's own photo — the same one YouTube Music
 * shows there — and tapping it opens Settings, where the account lives. Signed
 * out, or before the account menu has come back, it falls back to a person
 * glyph on a filled circle so the tap target never disappears.
 *
 * The hairline ring is what keeps a photo with light edges from dissolving into
 * the bar's glass; it is the same one thumbnails elsewhere carry.
 */
@Composable
fun TopBarAccountButton(
    account: Account?,
    onClick: () -> Unit,
    onSwipeProfile: ((forward: Boolean) -> Boolean)? = null,
    modifier: Modifier = Modifier,
) {
    val translation = remember { Animatable(0f) }
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // Wrapped in an IconButton so it keeps the touch target, the ripple and the
    // spacing every other action in this bar has.
    IconButton(
        onClick = onClick,
        modifier = modifier
            .graphicsLayer { translationY = translation.value }
            .pointerInput(onSwipeProfile, reduceAnimation) {
                if (onSwipeProfile == null) return@pointerInput
                var drag = 0f
                detectVerticalDragGestures(
                    onVerticalDrag = { change, amount -> change.consume(); drag += amount },
                    onDragEnd = {
                        if (kotlin.math.abs(drag) < 28f) return@detectVerticalDragGestures
                        if (!onSwipeProfile.invoke(drag > 0f) && !reduceAnimation) scope.launch {
                            translation.snapTo(if (drag > 0f) 9f else -9f)
                            translation.animateTo(0f, spring())
                        }
                    },
                )
            },
    ) {
        val accountTokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
        val accountShape = if (accountTokens.isBrutalist) accountTokens.thumbnailShape else CircleShape
        val photo = account?.thumbnailUrl
        if (photo != null) {
            AsyncImage(
                model = photo,
                contentDescription = stringResource(R.string.switch_account),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(AVATAR_SIZE)
                    .clip(accountShape)
                    .then(
                        if (accountTokens.isBrutalist) Modifier.border(accountTokens.borderWidth, MaterialTheme.colorScheme.outline, accountShape)
                        else Modifier.thumbnailBorder(accountShape),
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(AVATAR_SIZE)
                    .clip(accountShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .then(
                        if (accountTokens.isBrutalist) Modifier.border(accountTokens.borderWidth, MaterialTheme.colorScheme.outline, accountShape)
                        else Modifier.thumbnailBorder(accountShape),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Person,
                    contentDescription = stringResource(R.string.switch_account),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * The refresh indicator: a round puck that slides out from under the bar's
 * bottom edge as the list is pulled, Chrome-style.
 *
 * It is drawn by the bar rather than by the pull-to-refresh box, so it lands on
 * top of the glass instead of behind it, and it is clipped to the band just
 * below the bar so it emerges from the edge instead of appearing over the
 * status bar. Its position is the pull state's own distance fraction — which
 * the pull box holds at 1 while refreshing and animates back to 0 when done —
 * so the slide down, the rest while loading and the slide back up are all one
 * value. The arc fills with the drag, then spins once the refresh is away.
 *
 * Laid out at zero height, so the bar keeps its size and the puck overhangs
 * the content without taking any touches from it.
 */
@Composable
private fun RefreshPuck(refreshing: Boolean, pullFraction: () -> Float, modifier: Modifier = Modifier) {
    val currentFraction by rememberUpdatedState(pullFraction)
    val pulling by remember { derivedStateOf { currentFraction() > 0f } }
    if (!refreshing && !pulling) return

    val travel = with(LocalDensity.current) { (PUCK_REST + PUCK_SIZE).toPx() }
    Box(
        modifier = modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minHeight = 0))
                layout(placeable.width, 0) { placeable.place(0, 0) }
            }
            .fillMaxWidth()
            .height(PUCK_REST + PUCK_SIZE + PUCK_OVERSHOOT + 12.dp)
            .clipToBounds(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val f = currentFraction().coerceIn(0f, 2f)
                    // Past the threshold the puck keeps following, but
                    // reluctantly, like the list under it.
                    val eased = if (f <= 1f) f else 1f + (f - 1f) * 0.35f
                    translationY = travel * eased - PUCK_SIZE.toPx()
                    alpha = (f * 3f).coerceAtMost(1f)
                }
                .shadow(6.dp, CircleShape)
                .size(PUCK_SIZE)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val indicatorModifier = Modifier.size(22.dp)
            if (refreshing) {
                CircularProgressIndicator(
                    modifier = indicatorModifier,
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.5.dp,
                    strokeCap = StrokeCap.Round,
                )
            } else {
                CircularProgressIndicator(
                    progress = { (currentFraction() * 0.8f).coerceIn(0f, 0.8f) },
                    modifier = indicatorModifier.graphicsLayer {
                        rotationZ = currentFraction().coerceIn(0f, 2f) * 180f
                    },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Transparent,
                    strokeWidth = 2.5.dp,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                )
            }
        }
    }
}

private val PUCK_SIZE = 40.dp

/**
 * The floating top controls' height — the back circle and the actions pill
 * alike — and each action's slot in the pill: Apple's 44pt.
 */
private val TOP_CONTROL_SIZE = 44.dp

/**
 * Between two actions in the pill, and from each end to the action there,
 * measured off Apple Music's share-and-more pill: 101pt wide, its glyphs
 * centred 23.4pt in from the ends and 54pt apart.
 */
private val ACTION_GAP = 10.dp
private val ACTION_EDGE_INSET = 1.5.dp

/** How far below the bar's edge the puck rests while a refresh runs. */
private val PUCK_REST = 16.dp

/** Headroom for the damped travel past the threshold. */
private val PUCK_OVERSHOOT = 20.dp

/**
 * The account photo's diameter.
 *
 * Smaller than an icon's 24dp box: a filled circle carries more weight than a
 * glyph does, and at 24 it sat heavier in the bar than the wordmark opposite it.
 */
private val AVATAR_SIZE = 28.dp
