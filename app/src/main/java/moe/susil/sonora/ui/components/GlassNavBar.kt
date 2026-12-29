/*
 * The bar's structure and its inline/expanded behaviour are
 * EchoMusicApp/Echo-Music's AppFloatingNavBar + FloatingMiniPlayer (GPL-3.0),
 * over the FloatingTabBar vendored in [moe.susil.sonora.ui.components.floatingtabbar].
 * Sonora's own tabs, song model, transport and haptics are wired through it in
 * place of Echo's Screens routing and PlayerConnection.
 */
@file:OptIn(ExperimentalSharedTransitionApi::class)

package moe.susil.sonora.ui.components

import moe.susil.sonora.ui.theme.LocalNocturne
import moe.susil.sonora.ui.theme.Nocturne

import moe.susil.sonora.ui.theme.MidnightTokens
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.theme.brutalistHardShadow
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.R
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.ui.components.floatingtabbar.FloatingTabBar
import moe.susil.sonora.ui.components.floatingtabbar.FloatingTabBarDefaults
import moe.susil.sonora.ui.components.floatingtabbar.FloatingTabBarScrollConnection
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.playback.MusicOnlyPlayback
import moe.susil.sonora.ui.player.PlayerDock
import moe.susil.sonora.ui.player.rememberPlayerSkipMotion
import moe.susil.sonora.ui.player.PlaybackLoadingGlyph
import moe.susil.sonora.ui.player.shouldShowPlaybackLoading
import moe.susil.sonora.ui.player.PlayerPlayPauseGlyph
import moe.susil.sonora.ui.player.rememberPlayerPlayPauseMotion
import moe.susil.sonora.ui.player.AndroidMusicVideo
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.fillMaxSize

/**
 * The liquid glass navigation bar: the iOS 26 shape where the now playing
 * controls and the tabs are one component rather than two stacked bars.
 *
 * Expanded, it is a full width now playing pill sitting over the tab pill, with
 * Search kept separate in Nocturne. Scrolling down collapses it inline — the tabs
 * fold down to just the selected one, the now playing controls narrow into the
 * gap between it and Search, and the whole thing becomes a single row the width
 * of the screen. Scrolling back up expands it. The fold is driven by
 * [scrollConnection], which the page's scroll has to be dispatched into for any
 * of this to move; see MainActivity's `nestedScroll`.
 *
 * Midnight uses [Modifier.liquidGlass] where supported and selected.
 * Brutalist keeps its folding layout, outlines and hard shadows, with optional glass.
 *
 * [song] null means nothing is playing, and the accessory is simply absent: the
 * bar is then the tab pill and Search alone, and the collapse still works.
 */
@Composable
fun GlassNavBar(
    tabs: List<BottomTab>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    scrollConnection: FloatingTabBarScrollConnection,
    song: Song?,
    isPlaying: Boolean,
    isLoading: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    /** @see moe.susil.sonora.data.listentogether.ListenTogether.State.controlsLocked */
    controlsLocked: Boolean = false,
    onBlockedControl: () -> Unit = {},
    /** Where the player's artwork lands when it closes into this bar. */
    dock: PlayerDock? = null,
    /** Dragging the bar's player up into the full player. */
    pull: MiniPlayerPull? = null,
    /** False while the expanded player covers either accessory density. */
    animationsActive: Boolean = true,
    modifier: Modifier = Modifier,
    /** Called when the user taps the currently active tab (scroll-to-top). */
    onActiveTabTap: () -> Unit = {},
    autoMixArtwork: (@Composable (String?, Modifier) -> Unit)? = null,
    allowTransportWhileLoading: Boolean = true,
    /** The saved glass preference, device support and blur preference all allow sampling. */
    brutalistGlassEnabled: Boolean = false,
) {
    // Held for the same reason [tabs] is. The glass factory below closes over
    // this shape, and a fresh RoundedCornerShape each pass means a fresh factory
    // lambda, which the tab bar sees as a changed argument and recomposes on.
    val tokens = LocalDesignTokens.current
    val scheme = MaterialTheme.colorScheme
    val pillShape = remember { RoundedCornerShape(percent = 50) }
    val nocturne = LocalNocturne.current
    val activeAccent = tokens.brutalistAccentAt(selectedIndex, scheme.background)
    val glassContent = glassContentColor()
    val contentColor = if (tokens.isBrutalist || nocturne) scheme.onSurface else glassContent
    val selectedColor = when {
        nocturne -> Nocturne.champagne
        tokens.isBrutalist -> tokens.brutalistOnAccent(activeAccent)
        else -> contentColor
    }
    val unselectedColor = if (tokens.isBrutalist) scheme.onSurfaceVariant else contentColor.copy(alpha = .78f)
    val haptics = rememberHaptics()

    // The tab content lambdas below are captured once per contentKey and held
    // until it changes, so a click handler that reached back to this call's
    // `onTabSelected` would go stale the moment anything it closes over moved.
    // Held through a state that is always current instead, which also keeps the
    // handler out of the key.
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)

    // Search is the odd one out when collapsed: a circle of its own at the end
    // of the row. It is the last tab in Sonora's order, which is where the
    // shape wants it anyway. Other themes merge it when expanded.
    val standaloneIndex = tabs.lastIndex

    // A factory, not a value — see the note in FloatingTabBar's header. Each of
    // the three surfaces gets its own glass modifier and so its own shape cache.
    // The theme's own glass tint, as the liquid top bar has it — no white wash.
    val brutalistShadow = tokens.shadowColor(scheme.background)
    val glassSurface: @Composable () -> Modifier = {
        if (tokens.isBrutalist) {
            val base = Modifier.brutalistHardShadow(tokens.hardShadowOffset * .75f, brutalistShadow, 999.dp)
            val surface = if (brutalistGlassEnabled) {
                // Keep enough of the paper/charcoal tint for clear text over artwork.
                val tintAlpha = if (scheme.surface.luminance() > 0.5f) 0.58f else 0.70f
                base.liquidGlass(
                    shape = pillShape,
                    surfaceTint = scheme.surface.copy(alpha = tintAlpha),
                    floatingChrome = true,
                )
            } else {
                base.clip(pillShape).background(scheme.surface, pillShape)
            }
            surface.border(tokens.borderWidth, scheme.outline, pillShape)
        } else {
            Modifier.liquidGlass(
                shape = pillShape,
                surfaceTint = if (nocturne) Nocturne.glass else if (tokens.isMaterialYou) null else scheme.surface.copy(
                    alpha = if (scheme.surface.luminance() > .5f) .72f else .68f,
                ),
            ).then(if (nocturne) Modifier.border(.5.dp, Nocturne.rim, pillShape) else Modifier)
        }
    }

    FloatingTabBar(
        selectedTabKey = selectedIndex,
        scrollConnection = scrollConnection,
        modifier = modifier
            .windowInsetsPadding(floatingBarInsets)
            .padding(horizontal = NAV_BAR_GUTTER)
            .padding(bottom = NAV_BAR_LIFT)
            .fillMaxWidth(),
        tabBarContentModifier = glassSurface,
        inlineAccessory = song?.let { current ->
            { accessoryModifier, _ ->
                GlassNowPlaying(
                    song = current,
                    isInline = true,
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    allowTransportWhileLoading = allowTransportWhileLoading,
                    animationsActive = animationsActive,
                    contentColor = contentColor,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onExpand = onExpand,
                    controlsLocked = controlsLocked,
                    onBlockedControl = onBlockedControl,
                    dock = dock,
                    pull = pull,
                    modifier = accessoryModifier.then(glassSurface()),
                    autoMixArtwork = autoMixArtwork,
                )
            }
        },
        expandedAccessory = song?.let { current ->
            { accessoryModifier, _ ->
                GlassNowPlaying(
                    song = current,
                    isInline = false,
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    allowTransportWhileLoading = allowTransportWhileLoading,
                    animationsActive = animationsActive,
                    contentColor = contentColor,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onExpand = onExpand,
                    controlsLocked = controlsLocked,
                    onBlockedControl = onBlockedControl,
                    dock = dock,
                    pull = pull,
                    modifier = accessoryModifier.fillMaxWidth().then(glassSurface()),
                    autoMixArtwork = autoMixArtwork,
                )
            }
        },
        // Transparent: the glass surface underneath is the background, and a
        // colour over it would be the thing you saw instead of the backdrop.
        colors = FloatingTabBarDefaults.colors(
            backgroundColor = Color.Transparent,
            accessoryBackgroundColor = Color.Transparent,
            indicatorColor = when {
                nocturne -> Nocturne.selection
                tokens.isBrutalist -> activeAccent
                else -> glassIndicatorColor()
            },
        ),
        // Flat, because the glass is not. Every surface here already draws its
        // own [Shadow.Default] as part of the backdrop pass, and the library's
        // Modifier.shadow on top of that is a second offscreen layer and a
        // second shadow render for each of them — three at rest, six mid-fold,
        // paying twice for a shadow you can only see once.
        elevations = FloatingTabBarDefaults.elevations(
            inlineElevation = 0.dp,
            expandedElevation = 0.dp,
        ),
        // Expanded, this is meant to be the plain [FloatingBottomBar] with a
        // different material — same outer width, same pill inset, same tab
        // padding, same glyph — so the two bars measure identically and the
        // toggle changes the surface rather than the layout. The horizontal tab
        // padding is gone with it: the tabs divide the pill by weight now, the
        // way the plain bar's do, so a per-tab horizontal padding would only
        // inset the ripple.
        sizes = FloatingTabBarDefaults.sizes(
            tabBarContentPadding = PaddingValues(PILL_INSET),
            tabExpandedContentPadding = PaddingValues(vertical = TAB_VERTICAL_PADDING),
            // Collapsed, Apple's row is narrower and more spaced: 48pt circles
            // 28pt in from the screen's sides, 14pt apart, centred on the line
            // the expanded bar's middle runs along.
            inlineComponentSpacing = if (tokens.isBrutalist) 8.dp else INLINE_SPACING,
            inlineBarPadding = PaddingValues(
                start = if (tokens.isBrutalist) 0.dp else INLINE_GUTTER - NAV_BAR_GUTTER,
                end = if (tokens.isBrutalist) 0.dp else INLINE_GUTTER - NAV_BAR_GUTTER,
                bottom = INLINE_LIFT,
            ),
        ),
        // Held too: this is declared `Any?`, so a fresh list every pass is a
        // changed argument by identity and defeats skipping on its own.
        contentKey = remember(selectedIndex, tabs, contentColor, tokens.isBrutalist, activeAccent, selectedColor, unselectedColor) {
            listOf(selectedIndex, tabs, contentColor, tokens.isBrutalist, activeAccent, selectedColor, unselectedColor)
        },
        // Nocturne keeps Search separate at both bar sizes.
        mergeStandaloneWhenExpanded = !nocturne,
    ) {
        tabs.forEachIndexed { index, tab ->
            val isSelected = index == selectedIndex
            val tint = if (isSelected) selectedColor else unselectedColor
            val onClick = {
                if (isSelected) {
                    onActiveTabTap()
                } else {
                    haptics.play(Haptic.Select)
                }
                currentOnTabSelected(index)
            }
            val icon = @Composable {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = tint,
                    modifier = Modifier.size(TAB_ICON_SIZE),
                )
            }
            val title = @Composable {
                Text(
                    text = tab.label,
                    style = if (isSelected) tabLabelStyle().copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) else tabLabelStyle(),
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // The library's Tab stacks the glyph and the label
                    // with nothing between them; the plain bar spaces
                    // them, and this is where that gap goes.
                    modifier = Modifier.padding(top = TAB_ICON_LABEL_GAP),
                )
            }
            if (index == standaloneIndex) {
                // Titled for the expanded bar, where it is the pill's last tab.
                standaloneTab(key = index, icon = icon, onClick = onClick, title = title)
            } else {
                tab(key = index, icon = icon, title = title, onClick = onClick)
            }
        }
    }
}

/**
 * The now playing controls docked into [GlassNavBar] as its accessory.
 *
 * Two densities of the same row rather than two components, so the shared
 * element carrying it between the bar's states has one thing to interpolate:
 * [isInline] drops the skip button and draws the play button smaller. The
 * artwork and the type are the same at both, as they are in Apple's accessory,
 * which only changes width between its two placements.
 *
 * The content is [MiniPlayer]'s — same artwork, same transport, same haptics —
 * and not Echo's, which reaches into a player connection this app doesn't have.
 * The press response is Echo's, and belongs to the glass rather than the row:
 * a surface you can push on is the whole point of the material.
 */
@Composable
private fun GlassNowPlaying(
    song: Song,
    isInline: Boolean,
    isPlaying: Boolean,
    isLoading: Boolean,
    allowTransportWhileLoading: Boolean,
    animationsActive: Boolean,
    contentColor: Color,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    controlsLocked: Boolean,
    onBlockedControl: () -> Unit,
    dock: PlayerDock?,
    pull: MiniPlayerPull?,
    modifier: Modifier = Modifier,
    autoMixArtwork: (@Composable (String?, Modifier) -> Unit)?,
) {
    val haptics = rememberHaptics()
    val pressSource = remember { MutableInteractionSource() }
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val nextMotion = rememberPlayerSkipMotion(active = animationsActive, reduceMotion = reduceAnimation || lightweightMotion)
    val playPauseMotion = rememberPlayerPlayPauseMotion(
        isPlaying = isPlaying,
        active = animationsActive && !isLoading,
        reduceMotion = reduceAnimation || lightweightMotion,
    )
    val isPressed by pressSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && animationsActive && !reduceAnimation && !lightweightMotion) 0.98f else 1f,
        animationSpec = if (reduceAnimation || lightweightMotion || !animationsActive) snap() else tween(if (isPressed) 90 else 130),
        label = "accessoryPressScale",
    )

    val titleStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = if (isInline) ACCESSORY_TITLE_SIZE else 15.sp,
        lineHeight = if (isInline) 18.sp else 20.sp,
        fontWeight = ACCESSORY_TITLE_WEIGHT,
        letterSpacing = ACCESSORY_TITLE_TRACKING,
    )
    val artistStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = if (isInline) ACCESSORY_ARTIST_SIZE else 13.sp,
        lineHeight = if (isInline) 16.sp else 18.sp,
        letterSpacing = ACCESSORY_ARTIST_TRACKING,
    )
    val glyphSlot = if (isInline) 44.dp else MidnightTokens.miniPlayerControlSize
    val glyphSize = if (isInline) 24.dp else EXPANDED_GLYPH_SIZE
    val artSize = if (isInline) ACCESSORY_ART_SIZE else MidnightTokens.miniPlayerArtworkSize
    val artCorner = if (isInline) ACCESSORY_ART_CORNER else MidnightTokens.thumbnailRadius

    Box(
        // Inline, the accessory is stretched to the row's height by the tab bar
        // (`fillMaxHeight` on a row measured at IntrinsicSize.Max), and this row
        // is shorter than that — the tab pill beside it, with a 28dp glyph in
        // 10dp of padding, is the tallest thing in the row and sets the height.
        // A Box defaults to TopStart, so the artwork and the transport sat a
        // couple of dp above the pill's centre line. Expanded the Box wraps its
        // content, so centring is a no-op there.
        contentAlignment = Alignment.Center,
        // The gestures and the tap belong to the whole glass surface, not the
        // row centred in it. Inline, that row is shorter than the pill it sits
        // in, and a pull started in the strip above or below it went nowhere —
        // on a bar only 48dp tall to begin with.
        modifier = Modifier
            // Outside the press scale, which it lifts along with everything else.
            .miniPlayerGestures(
                pull = pull,
                onNext = {
                    haptics.play(Haptic.SkipNext)
                    onNext()
                },
                onPrevious = {
                    haptics.play(Haptic.SkipPrevious)
                    onPrevious()
                },
                locked = controlsLocked,
                onBlocked = onBlockedControl,
            )
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(modifier)
            .clickable(
                interactionSource = pressSource,
                indication = null,
                onClickLabel = stringResource(R.string.open_now_playing),
                onClick = onExpand,
            ),
    ) {
        val compact = isInline && LocalDesignTokens.current.isBrutalist
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (compact) 7.dp else if (isInline) 10.dp else 12.dp,
                    end = if (compact) 4.dp else if (isInline) 8.dp else 12.dp,
                    top = 4.dp,
                    bottom = 4.dp,
                ),
        ) {
            // A music video plays in the cover's place at its own 16:9, as in
            // the floating mini player; the full player takes it over when up.
            val showsPicture = song.isVideo && MusicOnlyPlayback.showsPicture(song.videoId)
            val artWidth by animateDpAsState(
                targetValue = if (showsPicture && !VideoThumbnails.square) artSize * (16f / 9f) else artSize,
                animationSpec = if (reduceAnimation || lightweightMotion || !animationsActive) snap() else tween(180),
                label = "glassMiniArtWidth",
            )
            val tokens = LocalDesignTokens.current
            val artShape = RoundedCornerShape(artCorner)
            Box(
                modifier = Modifier
                    .size(width = artWidth, height = artSize)
                    // Whichever density is visible is the one the player flies to.
                    .playerDockArt(dock, artCorner)
                    .clip(artShape)
                    .then(
                        if (tokens.isBrutalist) {
                            Modifier.border(tokens.borderWidth, MaterialTheme.colorScheme.outline, artShape)
                        } else {
                            Modifier.thumbnailBorder(artShape)
                        },
                    )
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                MiniPlayerArtwork(song, autoMixArtwork, reduceMotion = reduceAnimation || lightweightMotion)
                if (showsPicture) {
                    AndroidMusicVideo(
                        videoId = song.videoId,
                        fit = false,
                        onRenderedChanged = {},
                        modifier = Modifier.fillMaxSize(),
                        priority = 0,
                    )
                }
            }
            Spacer(Modifier.width(if (compact) 6.dp else if (isInline) 8.dp else 9.dp))
            // Keep the compact title readable; the expanded card has room for
            // more prominent type. Long metadata fades at the end.
            Column(Modifier.weight(1f)) {
                val secondary = contentColor.copy(alpha = 0.85f)
                ExplicitSongTitle(
                    song = song,
                    style = titleStyle,
                    color = contentColor,
                    badgeColor = secondary,
                    fadeOverflow = true,
                    fadeWidth = 16.dp,
                )
                FadingLine(
                    fadeWidth = 16.dp,
                    text = song.artist,
                    style = artistStyle,
                    color = secondary,
                )
            }
            val showLoading = shouldShowPlaybackLoading(isLoading, isPlaying, allowTransportWhileLoading)
            val transportEnabled = !isLoading || allowTransportWhileLoading
            val playFill = if (tokens.isBrutalist) tokens.brutalistAccentAt(
                if (isPlaying) 1 else 0, MaterialTheme.colorScheme.background,
            ) else Color.Transparent
            val playInk = if (tokens.isBrutalist) tokens.brutalistOnAccent(playFill) else contentColor
            val actionLabel = stringResource(if (isPlaying) R.string.pause else R.string.play)
            IconButton(
                onClick = {
                    haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                    if (!showLoading) playPauseMotion.onTap()
                    onPlayPause()
                },
                enabled = transportEnabled,
                modifier = Modifier.size(glyphSlot).then(
                    if (tokens.isBrutalist) Modifier
                        .background(playFill, tokens.pillShape)
                        .border(tokens.borderWidth, MaterialTheme.colorScheme.outline, tokens.pillShape)
                    else Modifier,
                ),
            ) {
                if (showLoading) {
                    PlaybackLoadingGlyph(
                        tint = playInk,
                        size = if (isInline) 18.dp else 20.dp,
                        strokeWidth = 2.dp,
                        actionLabel = actionLabel.takeIf { transportEnabled },
                    )
                } else {
                    PlayerPlayPauseGlyph(
                        motion = playPauseMotion,
                        play = Icons.Rounded.PlayArrow,
                        pause = Icons.Rounded.Pause,
                        playPainter = rememberVectorPainter(Icons.Rounded.PlayArrow),
                        pausePainter = rememberVectorPainter(Icons.Rounded.Pause),
                        contentDescription = actionLabel,
                        tint = playInk,
                        modifier = Modifier.size(glyphSize),
                    )
                }
            }
            // Dropped inline: the collapsed row is sharing its width with the
            // tab pill and the Search circle, and the title is what has to
            // survive that, not a second transport button.
            if (!isInline) {
                // Leave a small gap between full-size transport targets.
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = {
                        haptics.play(Haptic.SkipNext)
                        nextMotion.onTap()
                        onNext()
                    },
                    enabled = !controlsLocked,
                    modifier = Modifier.size(glyphSlot),
                ) {
                    MiniPlayerNextGlyph(
                        motion = nextMotion,
                        tint = contentColor.copy(alpha = if (controlsLocked) 0.3f else 1f),
                    )
                }
            }
        }
    }
}

/** The collapsed row's margin at either side of the screen, and its items' spacing. */
private val INLINE_GUTTER = 28.dp
private val INLINE_SPACING = 14.dp

/**
 * Half the difference between the expanded tab row, 62dp, and the collapsed
 * one, 48 — a 28dp glyph in 10dp of padding — so the one folds onto the
 * other's centre line.
 */
private val INLINE_LIFT = 7.dp

/**
 * The accessory's type, measured off Apple's, collapsed and expanded alike:
 * 13pt over 12pt, set looser than the scale's 16 and 14 as SF Pro Text spaces
 * these sizes — the title less so than measured, tuned by eye on device: in
 * Semibold +0.4 read loose and the cut's own spacing tight.
 */
private val ACCESSORY_TITLE_SIZE = 13.sp

/**
 * W700, which in this app's family draws the Semibold cut (see SFProDisplay):
 * Apple's accessory sets its title in Semibold, and the scale's W600 — the
 * Medium cut — read thin at 13sp.
 */
private val ACCESSORY_TITLE_WEIGHT = FontWeight.W700
private val ACCESSORY_TITLE_TRACKING = 0.15.sp
private val ACCESSORY_ARTIST_SIZE = 12.sp
private val ACCESSORY_ARTIST_TRACKING = 0.35.sp

/** Compact artwork; the expanded card uses the shared 40dp size. */
private val ACCESSORY_ART_SIZE = 32.dp
private val ACCESSORY_ART_CORNER = MidnightTokens.thumbnailRadius * .7f

/** The expanded play glyph: its triangle about Apple's 15pt tall. */
private val EXPANDED_GLYPH_SIZE = 29.dp
