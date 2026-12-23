package moe.susil.sonora.ui.canvas

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import moe.susil.sonora.R
import moe.susil.sonora.data.model.ROW_ART_PX
import moe.susil.sonora.data.model.artworkAt
import moe.susil.sonora.ui.components.IosSwitch
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.replay.ShareAction
import java.util.Locale

private enum class CanvasControlTab {
    STYLE,
    LAYOUT,
    COLORS,
    CONTENT,
}

@Composable
internal fun SonoraCanvasScreen(
    data: PlaylistPosterData,
    onDismiss: () -> Unit,
    posterViewModel: PlaylistPosterViewModel = viewModel(key = "sonora_canvas_${data.browseId}"),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val darkTheme = studioDarkTheme()

    LaunchedEffect(data, darkTheme) {
        posterViewModel.bind(data, darkTheme)
    }

    val config by posterViewModel.config.collectAsStateWithLifecycle()
    val preview by posterViewModel.preview.collectAsStateWithLifecycle()
    val previewBitmap = preview.bitmap
    val palette by posterViewModel.palette.collectAsStateWithLifecycle()
    val extractedColors by posterViewModel.extractedColors.collectAsStateWithLifecycle()
    val selectedKeys by posterViewModel.selectedTrackKeys.collectAsStateWithLifecycle()
    val isLoadingArtwork by posterViewModel.isLoadingArtwork.collectAsStateWithLifecycle()
    val isExporting by posterViewModel.isExporting.collectAsStateWithLifecycle()
    val savedToGallery by posterViewModel.savedToGallery.collectAsStateWithLifecycle()
    val maxFittingTracks by posterViewModel.maxFittingTracks.collectAsStateWithLifecycle()
    val shareAvailability by posterViewModel.shareAvailability.collectAsStateWithLifecycle()

    var savingOrSharing by remember { mutableStateOf(false) }
    val busy = isExporting || savingOrSharing
    val ready = preview as? PlaylistPosterPreview.Ready
    val overflow = ready != null && ready.requestedTracks > ready.shownTracks

    var activeTab by rememberSaveable { mutableStateOf(CanvasControlTab.STYLE) }
    var showTrackPicker by rememberSaveable { mutableStateOf(false) }
    var showFullscreenPreview by rememberSaveable { mutableStateOf(false) }

    BackHandler {
        when {
            showFullscreenPreview -> showFullscreenPreview = false
            showTrackPicker -> showTrackPicker = false
            else -> if (!busy) onDismiss()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss, enabled = !busy) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                    )
                }
                Text(
                    text = stringResource(R.string.sonora_canvas_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    enabled = !busy,
                    onClick = {
                        haptics.play(Haptic.Tap)
                        posterViewModel.resetToDefaults()
                        Toast.makeText(context, R.string.sonora_canvas_reset_done, Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.sonora_canvas_reset))
                }
            }

            ShareEditorWorkspace(
                tabs = CanvasControlTab.entries,
                selected = activeTab,
                onSelect = { tab ->
                    if (tab != activeTab) {
                        haptics.play(Haptic.Tap)
                        activeTab = tab
                    }
                },
                tabLabel = { tab ->
                    stringResource(
                        when (tab) {
                            CanvasControlTab.STYLE -> R.string.sonora_canvas_tab_style
                            CanvasControlTab.LAYOUT -> R.string.sonora_canvas_tab_layout
                            CanvasControlTab.COLORS -> R.string.sonora_canvas_tab_colors
                            CanvasControlTab.CONTENT -> R.string.sonora_canvas_tab_content
                        },
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                enabled = !busy,
                preview = { previewModifier ->
                    PlaylistPosterPreviewStage(
                        previewBitmap = previewBitmap,
                        ratio = config.ratio,
                        palette = palette,
                        playlistTitle = data.title,
                        trackCountLabel = formatPosterTrackCountLabel(context, data),
                        busy = isLoadingArtwork || preview is PlaylistPosterPreview.Loading,
                        failed = preview is PlaylistPosterPreview.Failed,
                        onRetry = posterViewModel::retryPreview,
                        onExpandClick = {
                            haptics.play(Haptic.Tap)
                            showFullscreenPreview = true
                        },
                        modifier = previewModifier,
                    )
                },
                controls = { tab ->
                    when (tab) {
                        CanvasControlTab.STYLE -> StyleControlsTab(
                            selected = config.style,
                            extracted = extractedColors,
                            onSelect = { style ->
                                haptics.play(Haptic.Tap)
                                posterViewModel.updateConfig { it.copy(style = style) }
                            },
                        )

                        CanvasControlTab.LAYOUT -> LayoutControlsTab(
                            config = config,
                            maxFittingTracks = maxFittingTracks,
                            selectedCustomCount = selectedKeys?.size ?: 0,
                            totalTracks = data.tracks.size,
                            onRatioSelect = { ratio ->
                                haptics.play(Haptic.Tap)
                                posterViewModel.updateConfig { it.copy(ratio = ratio) }
                            },
                            onTrackCountSelect = { mode ->
                                haptics.play(Haptic.Tap)
                                if (mode == PosterTrackCountMode.CUSTOM) {
                                    showTrackPicker = true
                                } else {
                                    posterViewModel.updateConfig { it.copy(trackCountMode = mode) }
                                }
                            },
                            onFormatSelect = { format ->
                                haptics.play(Haptic.Tap)
                                posterViewModel.updateConfig { it.copy(exportFormat = format) }
                            },
                        )

                        CanvasControlTab.COLORS -> ColorsControlsTab(
                            config = config,
                            extracted = extractedColors,
                            palette = palette,
                            onColorModeSelect = { mode ->
                                haptics.play(Haptic.Tap)
                                posterViewModel.updateConfig { it.copy(colorMode = mode) }
                            },
                            onCustomColorChange = { argb, liveDrag ->
                                if (!liveDrag) haptics.play(Haptic.Tap)
                                posterViewModel.updateConfig(debounceMs = if (liveDrag) 90L else 0L, persist = !liveDrag) {
                                    it.copy(colorMode = PlaylistColorMode.CUSTOM, customColorArgb = argb)
                                }
                            },
                        )

                        CanvasControlTab.CONTENT -> ContentControlsTab(
                            data = data,
                            visibility = config.visibility,
                            shareAvailability = shareAvailability,
                            onVisibilityChange = { transform ->
                                haptics.play(Haptic.Tap)
                                posterViewModel.updateConfig { it.copy(visibility = transform(it.visibility)) }
                            },
                            onOpenTrackPicker = {
                                haptics.play(Haptic.Tap)
                                showTrackPicker = true
                            },
                        )
                    }
                },
            )

            if (overflow && ready != null) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.studio_tracks_overflow, ready.shownTracks, ready.requestedTracks),
                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = posterViewModel::keepFittingTracks, enabled = !busy) {
                        Text(stringResource(R.string.studio_trim_tracks))
                    }
                }
            }
            if (ready != null) {
                Text(stringResource(R.string.studio_image_dimensions, config.ratio.width, config.ratio.height, config.exportFormat.label),
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val canExport = ready != null && !overflow && !busy && !isLoadingArtwork
                ShareAction(
                    label = stringResource(R.string.save),
                    savedLabel = stringResource(R.string.saved),
                    busyLabel = stringResource(R.string.sonora_canvas_exporting),
                    icon = Icons.Rounded.Download,
                    accent = false,
                    enabled = canExport && !savedToGallery,
                    saved = savedToGallery,
                    busy = busy,
                    modifier = Modifier.weight(1f),
                ) {
                    if (!canExport || savingOrSharing) return@ShareAction
                    savingOrSharing = true
                    val format = config.exportFormat
                    scope.launch {
                        try {
                            val fullBitmap = posterViewModel.exportFullResolutionBitmap()
                            if (fullBitmap == null) {
                                Toast.makeText(context, R.string.playlist_export_failed, Toast.LENGTH_SHORT).show()
                                return@launch
                            }
                            val ok = try {
                                PlaylistPosterExportManager.saveToGallery(context, fullBitmap, data.title, format)
                            } finally {
                                fullBitmap.recycle()
                            }
                            if (ok) {
                                haptics.play(Haptic.ToggleOn)
                                posterViewModel.markSavedToGallery()
                                Toast.makeText(context, R.string.sonora_canvas_saved_gallery, Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, R.string.playlist_export_failed, Toast.LENGTH_SHORT).show()
                            }
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            Toast.makeText(context, R.string.playlist_export_failed, Toast.LENGTH_SHORT).show()
                        } finally { savingOrSharing = false }
                    }
                }

                ShareAction(
                    label = stringResource(R.string.share),
                    busyLabel = stringResource(R.string.sonora_canvas_exporting),
                    icon = Icons.Rounded.IosShare,
                    accent = true,
                    enabled = canExport,
                    busy = busy,
                    modifier = Modifier.weight(1f),
                ) {
                    if (!canExport || savingOrSharing) return@ShareAction
                    savingOrSharing = true
                    val format = config.exportFormat
                    scope.launch {
                        try {
                            val fullBitmap = posterViewModel.exportFullResolutionBitmap()
                            if (fullBitmap == null) {
                                Toast.makeText(context, R.string.playlist_export_failed, Toast.LENGTH_SHORT).show()
                                return@launch
                            }
                            val uri = try {
                                PlaylistPosterExportManager.cacheForSharing(context, fullBitmap, data.title, format)
                            } finally {
                                fullBitmap.recycle()
                            }
                            if (uri == null) {
                                Toast.makeText(context, R.string.playlist_export_failed, Toast.LENGTH_SHORT).show()
                                return@launch
                            }
                            haptics.play(Haptic.Tap)
                            val intent = PlaylistPosterExportManager.buildShareIntent(uri, data.title, format)
                            context.startActivity(Intent.createChooser(intent, data.title))
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            Toast.makeText(context, R.string.playlist_export_failed, Toast.LENGTH_SHORT).show()
                        } finally { savingOrSharing = false }
                    }
                }
            }
        }
    }

    if (showTrackPicker) {
        TrackPickerBottomSheet(
            entries = data.trackEntries,
            selectedKeys = selectedKeys.takeIf { config.trackCountMode == PosterTrackCountMode.CUSTOM },
            defaultAutoCount = (config.trackCountMode.fixedCount ?: minOf(config.ratio.maxAutoTracks, maxFittingTracks)).coerceAtMost(data.trackEntries.size),
            maxFittingTracks = maxFittingTracks,
            onToggle = posterViewModel::toggleTrackSelection,
            onSelectFirst = posterViewModel::selectFirstTracks,
            onClear = posterViewModel::clearTrackSelection,
            onRestoreOrder = posterViewModel::restoreOriginalTrackOrder,
            onMove = posterViewModel::moveSelectedTrack,
            onDismiss = { showTrackPicker = false },
        )
    }

    if (showFullscreenPreview && previewBitmap != null) {
        FullscreenPreviewDialog(
            bitmap = previewBitmap,
            ratio = config.ratio,
            contentDescription = stringResource(R.string.playlist_share_preview, data.title, ""),
            onDismiss = { showFullscreenPreview = false },
        )
    }
}

@Composable
private fun PlaylistPosterPreviewStage(
    previewBitmap: android.graphics.Bitmap?,
    ratio: PlaylistPosterRatio,
    palette: PlaylistPosterPalette,
    playlistTitle: String,
    trackCountLabel: String,
    busy: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
    onExpandClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animatedRatio by animateFloatAsState(
        targetValue = ratio.aspectRatio,
        animationSpec = spring(stiffness = 500f),
        label = "previewAspect",
    )
    val previewDescription = stringResource(R.string.playlist_share_preview, playlistTitle, trackCountLabel)
    val expandLabel = stringResource(R.string.sonora_canvas_fullscreen_preview)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.cardRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .clickable(enabled = previewBitmap != null, onClickLabel = expandLabel, onClick = onExpandClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .padding(14.dp)
                .aspectRatio(animatedRatio, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.artworkRadius))
                .background(Color(palette.ambientBottom))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.artworkRadius)),
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(targetState = previewBitmap, label = "posterCrossfade") { bmp ->
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = remember(bmp) { bmp.asImageBitmap() },
                        contentDescription = previewDescription,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                }
            }
            if (busy && previewBitmap != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                }
            }
        }
        if (previewBitmap != null) {
            Icon(
                imageVector = Icons.Rounded.ZoomOutMap,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(34.dp)
                    .background(Color.Black.copy(alpha = 0.66f), CircleShape)
                    .padding(8.dp),
            )
        }
        if (failed && !busy) {
            Column(
                modifier = Modifier
                    .align(if (previewBitmap == null) Alignment.Center else Alignment.BottomCenter)
                    .padding(10.dp)
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.fieldRadius))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.couldnt_draw_picture),
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }
        }
    }
}

@Composable
private fun StyleControlsTab(
    selected: PlaylistPosterStyle,
    extracted: ExtractedArtworkColors,
    onSelect: (PlaylistPosterStyle) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(132.dp),
        modifier = Modifier.fillMaxSize().selectableGroup(),
        contentPadding = PaddingValues(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(PlaylistPosterStyle.entries) { style ->
            val isSelected = style == selected
            val title = when (style) {
                PlaylistPosterStyle.CINEMATIC -> stringResource(R.string.sonora_canvas_style_cinematic)
                PlaylistPosterStyle.MINIMAL -> stringResource(R.string.sonora_canvas_style_minimal)
                PlaylistPosterStyle.LIQUID_GLASS -> stringResource(R.string.sonora_canvas_style_liquid_glass)
                PlaylistPosterStyle.RETRO_VINYL -> stringResource(R.string.sonora_canvas_style_retro_vinyl)
            }
            val desc = when (style) {
                PlaylistPosterStyle.CINEMATIC -> stringResource(R.string.sonora_canvas_style_cinematic_desc)
                PlaylistPosterStyle.MINIMAL -> stringResource(R.string.sonora_canvas_style_minimal_desc)
                PlaylistPosterStyle.LIQUID_GLASS -> stringResource(R.string.sonora_canvas_style_liquid_glass_desc)
                PlaylistPosterStyle.RETRO_VINYL -> stringResource(R.string.sonora_canvas_style_retro_vinyl_desc)
            }
            val scale by animateFloatAsState(
                targetValue = if (isSelected) 1.02f else 1f,
                animationSpec = spring(stiffness = 700f),
                label = "styleThumbScale",
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.artworkRadius))
                    .background(
                        if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        },
                    )
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                        },
                        shape = RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.artworkRadius),
                    )
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onSelect(style) },
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StyleThumbnailGraphic(
                    style = style,
                    extracted = extracted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .clip(RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.fieldRadius)),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = desc,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Lightweight vector thumbnail representing each style without generating
 * full-resolution bitmaps during scrolling.
 */
@Composable
private fun StyleThumbnailGraphic(
    style: PlaylistPosterStyle,
    extracted: ExtractedArtworkColors,
    modifier: Modifier = Modifier,
) {
    val dominant = Color(extracted.dominant)
    val vibrant = Color(extracted.vibrant)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (style) {
            PlaylistPosterStyle.CINEMATIC -> {
                drawRect(
                    brush = Brush.verticalGradient(listOf(dominant, Color(0xFF0E0E14))),
                )
                drawCircle(
                    color = vibrant.copy(alpha = 0.38f),
                    radius = w * 0.45f,
                    center = Offset(w * 0.35f, h * 0.28f),
                )
                drawRoundRect(
                    color = vibrant,
                    topLeft = Offset(14f, 16f),
                    size = Size(w * 0.34f, w * 0.34f),
                    cornerRadius = CornerRadius(8f, 8f),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.85f),
                    topLeft = Offset(14f + w * 0.34f + 10f, 22f),
                    size = Size(w * 0.44f, 10f),
                    cornerRadius = CornerRadius(4f, 4f),
                )
                for (i in 0..2) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.45f),
                        topLeft = Offset(14f, h * 0.56f + i * 16f),
                        size = Size(w - 28f, 8f),
                        cornerRadius = CornerRadius(4f, 4f),
                    )
                }
            }

            PlaylistPosterStyle.MINIMAL -> {
                drawRect(color = Color(0xFFF6F5F7))
                drawRoundRect(
                    color = dominant,
                    topLeft = Offset(14f, 16f),
                    size = Size(w * 0.32f, w * 0.32f),
                    cornerRadius = CornerRadius(5f, 5f),
                )
                drawLine(Color(0x28000000), Offset(14f, h * 0.50f), Offset(w - 14f, h * 0.50f), strokeWidth = 1.5f)
                for (i in 0..2) {
                    drawRoundRect(
                        color = Color(0xFF202026).copy(alpha = 0.65f),
                        topLeft = Offset(14f, h * 0.58f + i * 15f),
                        size = Size(w * 0.62f, 7f),
                        cornerRadius = CornerRadius(3f, 3f),
                    )
                }
            }

            PlaylistPosterStyle.LIQUID_GLASS -> {
                drawRect(
                    brush = Brush.linearGradient(listOf(vibrant.copy(alpha = 0.7f), dominant, Color(0xFF14141A))),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.22f),
                    topLeft = Offset(10f, h * 0.44f),
                    size = Size(w - 20f, h * 0.48f),
                    cornerRadius = CornerRadius(12f, 12f),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.42f),
                    topLeft = Offset(10f, h * 0.44f),
                    size = Size(w - 20f, h * 0.48f),
                    cornerRadius = CornerRadius(12f, 12f),
                    style = Stroke(width = 1.5f),
                )
                drawRoundRect(
                    color = vibrant,
                    topLeft = Offset(14f, 14f),
                    size = Size(w * 0.30f, w * 0.30f),
                    cornerRadius = CornerRadius(8f, 8f),
                )
            }

            PlaylistPosterStyle.RETRO_VINYL -> {
                drawRect(color = Color(0xFFF1EAE0))
                val discCenter = Offset(w * 0.44f, h * 0.30f)
                drawCircle(color = Color(0xFF18181C), radius = w * 0.16f, center = discCenter)
                drawCircle(color = vibrant, radius = w * 0.06f, center = discCenter)
                drawRoundRect(
                    color = dominant,
                    topLeft = Offset(14f, 14f),
                    size = Size(w * 0.32f, w * 0.32f),
                    cornerRadius = CornerRadius(4f, 4f),
                )
                for (i in 0..2) {
                    drawRoundRect(
                        color = Color(0xFF282420).copy(alpha = 0.65f),
                        topLeft = Offset(14f, h * 0.56f + i * 16f),
                        size = Size(w * 0.72f, 7f),
                        cornerRadius = CornerRadius(3f, 3f),
                    )
                }
            }
        }
    }
}

@Composable
private fun LayoutControlsTab(
    config: PlaylistPosterConfig,
    maxFittingTracks: Int,
    selectedCustomCount: Int,
    totalTracks: Int,
    onRatioSelect: (PlaylistPosterRatio) -> Unit,
    onTrackCountSelect: (PosterTrackCountMode) -> Unit,
    onFormatSelect: (PosterExportFormat) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.sonora_canvas_ratio_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlaylistPosterRatio.entries.forEach { ratio ->
                val selected = ratio == config.ratio
                val desc = when (ratio) {
                    PlaylistPosterRatio.SQUARE -> stringResource(R.string.sonora_canvas_ratio_square_desc)
                    PlaylistPosterRatio.PORTRAIT -> stringResource(R.string.sonora_canvas_ratio_portrait_desc)
                    PlaylistPosterRatio.STORY -> stringResource(R.string.sonora_canvas_ratio_story_desc)
                    PlaylistPosterRatio.LANDSCAPE -> stringResource(R.string.sonora_canvas_ratio_landscape_desc)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.fieldRadius))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        )
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.fieldRadius),
                        )
                        .clickable { onRatioSelect(ratio) }
                        .padding(vertical = 10.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier.height(22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .height(if (ratio == PlaylistPosterRatio.LANDSCAPE) 14.dp else 20.dp)
                                .aspectRatio(ratio.aspectRatio)
                                .border(
                                    width = 1.6.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    shape = RoundedCornerShape(3.dp),
                                ),
                        )
                    }
                    Text(ratio.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.sonora_canvas_track_count_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PosterTrackCountMode.entries.forEach { mode ->
                val fixed = mode.fixedCount
                val fits = fixed == null || fixed <= maxFittingTracks
                val selected = mode == config.trackCountMode
                val label = when (mode) {
                    PosterTrackCountMode.AUTO -> stringResource(R.string.sonora_canvas_tracks_auto)
                    PosterTrackCountMode.CUSTOM -> if (selected && selectedCustomCount > 0) {
                        stringResource(R.string.sonora_canvas_tracks_selected_summary, selectedCustomCount)
                    } else {
                        stringResource(R.string.sonora_canvas_tracks_custom)
                    }
                    else -> stringResource(R.string.sonora_canvas_tracks_n, fixed ?: 0)
                }
                FilterChip(
                    selected = selected,
                    onClick = { if (fits) onTrackCountSelect(mode) },
                    enabled = fits && (mode != PosterTrackCountMode.CUSTOM || totalTracks > 0),
                    label = { Text(label) },
                )
            }
        }

        if (maxFittingTracks < 10) {
            val ratioDesc = when (config.ratio) {
                PlaylistPosterRatio.SQUARE -> stringResource(R.string.sonora_canvas_ratio_square_desc)
                PlaylistPosterRatio.PORTRAIT -> stringResource(R.string.sonora_canvas_ratio_portrait_desc)
                PlaylistPosterRatio.STORY -> stringResource(R.string.sonora_canvas_ratio_story_desc)
                PlaylistPosterRatio.LANDSCAPE -> stringResource(R.string.sonora_canvas_ratio_landscape_desc)
            }
            Text(
                text = stringResource(
                    R.string.sonora_canvas_tracks_limit_hint,
                    maxFittingTracks,
                    config.ratio.label,
                    ratioDesc,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(
            text = stringResource(R.string.sonora_canvas_format_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PosterExportFormat.entries.forEach { format ->
                FilterChip(
                    selected = format == config.exportFormat,
                    onClick = { onFormatSelect(format) },
                    label = { Text(format.label) },
                )
            }
        }
    }
}

private val CURATED_CUSTOM_SWATCHES = listOf(
    0xFFFA2D48.toInt(),
    0xFF6366F1.toInt(),
    0xFF0EA5E9.toInt(),
    0xFF10B981.toInt(),
    0xFFF59E0B.toInt(),
    0xFFEC4899.toInt(),
    0xFF8B5CF6.toInt(),
    0xFF1E293B.toInt(),
)

@Composable
private fun ColorsControlsTab(
    config: PlaylistPosterConfig,
    extracted: ExtractedArtworkColors,
    palette: PlaylistPosterPalette,
    onColorModeSelect: (PlaylistColorMode) -> Unit,
    onCustomColorChange: (Int, Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        StudioColorControls(config.colorMode, config.customColorArgb, extracted.displaySwatches,
            onColorModeSelect, onCustomColorChange)

    }
}

@Composable
private fun ContentControlsTab(
    data: PlaylistPosterData,
    visibility: PlaylistPosterContentVisibility,
    shareAvailability: ShareLinkAvailability,
    onVisibilityChange: ((PlaylistPosterContentVisibility) -> PlaylistPosterContentVisibility) -> Unit,
    onOpenTrackPicker: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (data.tracks.isNotEmpty()) {
            FilterChip(
                selected = false,
                onClick = onOpenTrackPicker,
                label = { Text(stringResource(R.string.sonora_canvas_pick_tracks)) },
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        ContentToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_artwork),
            checked = visibility.showArtwork,
            onCheckedChange = { v -> onVisibilityChange { it.copy(showArtwork = v) } },
        )
        ContentToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_owner),
            checked = visibility.showOwner,
            enabled = !data.author.isNullOrBlank(),
            onCheckedChange = { v -> onVisibilityChange { it.copy(showOwner = v) } },
        )
        ContentToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_description),
            checked = visibility.showDescription,
            enabled = !data.description.isNullOrBlank(),
            onCheckedChange = { v -> onVisibilityChange { it.copy(showDescription = v) } },
        )
        ContentToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_track_count),
            checked = visibility.showTrackCount,
            onCheckedChange = { v -> onVisibilityChange { it.copy(showTrackCount = v) } },
        )
        ContentToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_duration),
            checked = visibility.showTotalDuration,
            enabled = data.accurateDurationMillis() != null,
            onCheckedChange = { v -> onVisibilityChange { it.copy(showTotalDuration = v) } },
        )
        ContentToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_tracklist),
            checked = visibility.showTracklist,
            enabled = data.tracks.isNotEmpty(),
            onCheckedChange = { v -> onVisibilityChange { it.copy(showTracklist = v) } },
        )
        val tracklistEnabled = visibility.showTracklist && data.tracks.isNotEmpty()
        ContentToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_track_thumbs),
            checked = visibility.showTrackThumbnails,
            enabled = tracklistEnabled,
            onCheckedChange = { v -> onVisibilityChange { it.copy(showTrackThumbnails = v) } },
        )
        ContentToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_artists),
            checked = visibility.showArtistNames,
            enabled = tracklistEnabled,
            onCheckedChange = { v -> onVisibilityChange { it.copy(showArtistNames = v) } },
        )
        ContentToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_numbers),
            checked = visibility.showTrackNumbers,
            enabled = tracklistEnabled,
            onCheckedChange = { v -> onVisibilityChange { it.copy(showTrackNumbers = v) } },
        )
        ContentToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_track_durations),
            checked = visibility.showTrackDurations,
            enabled = tracklistEnabled,
            onCheckedChange = { v -> onVisibilityChange { it.copy(showTrackDurations = v) } },
        )
        ContentToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_remaining),
            checked = visibility.showRemainingCount,
            enabled = tracklistEnabled,
            onCheckedChange = { v -> onVisibilityChange { it.copy(showRemainingCount = v) } },
        )
        ContentToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_tagline),
            checked = visibility.showTagline,
            onCheckedChange = { v -> onVisibilityChange { it.copy(showTagline = v) } },
        )

        val qrAvailable = shareAvailability is ShareLinkAvailability.Available
        val qrDisabledReason = when (val avail = shareAvailability) {
            is ShareLinkAvailability.Available -> null
            is ShareLinkAvailability.Unavailable -> when (avail.reason) {
                QrUnavailableReason.PRIVATE -> stringResource(R.string.sonora_canvas_qr_unavailable_private)
                QrUnavailableReason.LOCAL -> stringResource(R.string.sonora_canvas_qr_unavailable_local)
                QrUnavailableReason.PERSONAL_LIBRARY -> stringResource(R.string.sonora_canvas_qr_unavailable_personal)
                QrUnavailableReason.NO_LINK -> stringResource(R.string.sonora_canvas_qr_unavailable_generic)
            }
        }
        ContentToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_qr),
            subtitle = qrDisabledReason,
            checked = visibility.showQrCode && qrAvailable,
            enabled = qrAvailable,
            onCheckedChange = { v -> onVisibilityChange { it.copy(showQrCode = v) } },
        )
    }
}

@Composable
private fun ContentToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    subtitle: String? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.fieldRadius))
            .alpha(if (enabled) 1f else 0.45f)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        IosSwitch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackPickerBottomSheet(
    entries: List<TrackSelectionEntry>,
    selectedKeys: List<String>?,
    defaultAutoCount: Int,
    maxFittingTracks: Int,
    onToggle: (String) -> Unit,
    onSelectFirst: (Int) -> Unit,
    onClear: () -> Unit,
    onRestoreOrder: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable { mutableStateOf("") }
    val activeKeys = selectedKeys ?: entries.take(defaultAutoCount).map { it.key }
    val activeSet = remember(activeKeys) { activeKeys.toHashSet() }
    val orderIndex = remember(activeKeys) { activeKeys.withIndex().associate { it.value to it.index } }

    val filtered = remember(entries, query, activeKeys) {
        val base = if (query.isBlank()) {
            val byKey = entries.associateBy { it.key }
            val selectedEntries = activeKeys.mapNotNull(byKey::get)
            val unselectedEntries = entries.filter { it.key !in activeSet }
            selectedEntries + unselectedEntries
        } else {
            val q = query.trim().lowercase(Locale.getDefault())
            entries.filter { entry ->
                entry.song.title.lowercase(Locale.getDefault()).contains(q) ||
                    entry.song.artist.lowercase(Locale.getDefault()).contains(q)
            }
        }
        base
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sonora_canvas_pick_tracks),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.sonora_canvas_tracks_selected_summary, activeKeys.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.sonora_canvas_done), fontWeight = FontWeight.Bold)
                }
            }

            if (activeKeys.size > maxFittingTracks) {
                Text(stringResource(R.string.studio_tracks_overflow, maxFittingTracks, activeKeys.size),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.sonora_canvas_search_tracks)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.fieldRadius),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = false,
                    onClick = { onSelectFirst(maxFittingTracks.coerceAtMost(entries.size)) },
                    label = { Text(stringResource(R.string.sonora_canvas_select_first, maxFittingTracks.coerceAtMost(entries.size))) },
                )
                FilterChip(
                    selected = false,
                    onClick = onClear,
                    label = { Text(stringResource(R.string.sonora_canvas_clear_selection)) },
                )
                FilterChip(
                    selected = false,
                    onClick = onRestoreOrder,
                    label = { Text(stringResource(R.string.sonora_canvas_restore_order)) },
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(filtered, key = { it.key }) { entry ->
                    val checked = entry.key in activeSet
                    val selectedPos = orderIndex[entry.key]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.fieldRadius))
                            .clickable { onToggle(entry.key) }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggle(entry.key) },
                        )
                        Spacer(Modifier.width(6.dp))
                        AsyncImage(
                            model = entry.song.thumbnailUrl?.artworkAt(ROW_ART_PX),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.thumbnailRadius))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.song.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = entry.song.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (query.isBlank() && selectedPos != null && activeKeys.size > 1) {
                            IconButton(
                                onClick = { onMove(selectedPos, selectedPos - 1) },
                                enabled = selectedPos > 0,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = stringResource(R.string.studio_move_track_up),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { onMove(selectedPos, selectedPos + 1) },
                                enabled = selectedPos < activeKeys.lastIndex,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = stringResource(R.string.studio_move_track_down),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FullscreenPreviewDialog(
    bitmap: android.graphics.Bitmap,
    ratio: PlaylistPosterRatio,
    contentDescription: String,
    onDismiss: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 3.5f)
                        scale = nextScale
                        offset = if (nextScale <= 1.01f) {
                            Offset.Zero
                        } else {
                            Offset(offset.x + pan.x, offset.y + pan.y)
                        }
                    }
                }
                .semantics { this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center,
        ) {
            if (!bitmap.isRecycled) {
                Image(
                    bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                        .aspectRatio(ratio.aspectRatio)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                        .clip(RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.artworkRadius)),
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.sonora_canvas_close_fullscreen),
                    tint = Color.White,
                )
            }
        }
    }
}
