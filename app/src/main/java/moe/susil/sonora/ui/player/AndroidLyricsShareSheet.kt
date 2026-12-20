package moe.susil.sonora.ui.player

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.susil.sonora.R
import moe.susil.sonora.data.canvas.CanvasRepository
import moe.susil.sonora.data.canvas.CanvasSource
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.ui.canvas.PlaylistColorMode
import moe.susil.sonora.ui.canvas.PlaylistPosterExportManager
import moe.susil.sonora.ui.canvas.PosterExportFormat
import moe.susil.sonora.ui.canvas.ShareEditorWorkspace
import moe.susil.sonora.ui.canvas.argbToHsl
import moe.susil.sonora.ui.canvas.hslToArgb
import moe.susil.sonora.ui.components.IosSwitch
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.replay.ShareAction
import moe.susil.sonora.ui.screens.SegmentedControl
import java.io.File
import kotlin.math.roundToInt

private enum class LyricsCustomizeTab {
    STYLE,
    FORMAT,
    COLORS,
    CONTENT,
}

@Composable
internal fun AndroidLyricsShareSheet(
    hazeState: HazeState,
    request: LyricsShareRequest,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val appDarkTheme = isSystemInDarkTheme()

    val legacyLogo by AppSettings.lyricsCardLogo.collectAsStateWithLifecycle()
    val configJson by AppSettings.lyricsCanvasConfigJson.collectAsStateWithLifecycle()
    var config by remember(configJson, legacyLogo) {
        mutableStateOf(LyricsCardConfig.fromJson(configJson, fallbackLogoVisible = legacyLogo))
    }

    val trackShareUrl = remember(request.song.videoId) { ShareableTrackLinkResolver.resolve(request.song) }

    fun updateConfig(transform: (LyricsCardConfig) -> LyricsCardConfig) {
        val next = transform(config).validated()
        val adjusted = if (trackShareUrl == null && next.visibility.showQrCode) {
            next.copy(visibility = next.visibility.copy(showQrCode = false))
        } else {
            next
        }
        config = adjusted
        AppSettings.setLyricsCanvasConfigJson(adjusted.toJson())
        if (adjusted.visibility.showSonoraLogo != legacyLogo) {
            AppSettings.setLyricsCardLogo(adjusted.visibility.showSonoraLogo)
        }
    }

    var image by remember(request) { mutableStateOf<Bitmap?>(null) }
    var painter by remember(request) { mutableStateOf<LyricsCardPainter?>(null) }
    var retryRender by remember(request) { mutableStateOf(0) }
    var failed by remember(request) { mutableStateOf(false) }
    var saved by remember(request) { mutableStateOf(false) }
    var saving by remember(request) { mutableStateOf(false) }
    var sharing by remember(request) { mutableStateOf(false) }
    var exporting by remember(request) { mutableStateOf(false) }
    var exportProgress by remember(request) { mutableFloatStateOf(0f) }
    var activeTab by rememberSaveable { mutableStateOf(LyricsCustomizeTab.STYLE) }
    var showZoomPreview by rememberSaveable { mutableStateOf(false) }

    var clips by remember(request) {
        mutableStateOf(
            CanvasRepository.cached(request.song)?.let { mapOf(it.source to it) }.orEmpty(),
        )
    }
    LaunchedEffect(request) {
        clips = clips + runCatching { CanvasRepository.shareClipsFor(request.song) }.getOrDefault(emptyMap())
    }
    var background by rememberSaveable(request.song.videoId) { mutableStateOf(ShareBackground.GRADIENT) }
    var asVideo by rememberSaveable(request.song.videoId) { mutableStateOf(true) }
    val clip = background.source?.takeIf { asVideo }?.let(clips::get)?.let { found ->
        val vertical = config.ratio == LyricsCardRatio.STORY || config.ratio == LyricsCardRatio.PORTRAIT
        if (vertical) found.copy(url = found.portraitUrl ?: found.url) else found
    }
    val timeline = remember(request) { shareTimeline(request.lines) }
    val videoPossible = timeline != null || clips.isNotEmpty()
    val isVideo = asVideo && videoPossible
    var renderReady by remember(request, config, clip, appDarkTheme) { mutableStateOf(false) }

    LaunchedEffect(request, config, clip, appDarkTheme, retryRender) {
        renderReady = false
        failed = false
        saved = false
        try {
            val paint = lyricsCardPainter(
                context = context,
                card = request,
                config = config,
                transparent = clip != null,
                appDarkTheme = appDarkTheme,
            )
            image = withContext(Dispatchers.Default) { paint.render(null) }
            painter = paint
            renderReady = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }

    var exported by remember(request) { mutableStateOf<Pair<Any, File>?>(null) }
    suspend fun videoFile(): File? {
        val look = listOf(clip, config, appDarkTheme)
        exported?.takeIf { it.first == look && it.second.exists() }?.let { return it.second }
        exporting = true
        exportProgress = 0f
        return try {
            val overlay = lyricsCardPainter(
                context = context,
                card = request,
                config = config,
                transparent = true,
                appDarkTheme = appDarkTheme,
            )
            exportLyricsVideo(
                context = context,
                request = request,
                clip = clip,
                painter = overlay,
                config = config,
                appDarkTheme = appDarkTheme,
                onProgress = { exportProgress = it },
            )?.also { exported = look to it }
        } finally {
            exporting = false
        }
    }

    PlayerDrawer(
        hazeState = hazeState,
        title = stringResource(R.string.lyrics_share_title),
        onDismiss = onDismiss,
        modifier = modifier,
        titleGap = 2.dp,
        maxHeight = (LocalConfiguration.current.screenHeightDp * DRAWER_SCREEN_SHARE).dp,
        scrollContent = false,
        lyricsMotion = true,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SegmentedControl(
                        options = listOf(
                            stringResource(R.string.lyrics_share_video),
                            stringResource(R.string.lyrics_share_image),
                        ),
                        selectedIndex = if (asVideo && videoPossible) 0 else 1,
                        onSelect = {
                            haptics.play(Haptic.Tap)
                            asVideo = it == 0
                        },
                        disabled = if (videoPossible) emptySet() else setOf(0),
                    )
                }
                IconButton(
                    onClick = {
                        haptics.play(Haptic.Tap)
                        updateConfig { LyricsCardConfig() }
                        Toast.makeText(context, R.string.sonora_canvas_reset_done, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                            .size(48.dp)
                        .clip(CircleShape)
                        .background(PlainFill),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.sonora_canvas_reset),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (isVideo) {
                val choices = ShareBackground.entries.filter {
                    it != ShareBackground.OTHER || CanvasSource.OTHER in clips
                }
                SegmentedControl(
                    options = choices.map { stringResource(it.label) },
                    selectedIndex = choices.indexOf(background).coerceAtLeast(0),
                    onSelect = {
                        haptics.play(Haptic.Tap)
                        background = choices[it]
                    },
                    disabled = choices.withIndex()
                        .filter { (_, choice) -> choice.source != null && choice.source !in clips }
                        .mapTo(HashSet()) { it.index },
                )
            }

            ShareEditorWorkspace(
                tabs = LyricsCustomizeTab.entries,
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
                            LyricsCustomizeTab.STYLE -> R.string.sonora_canvas_tab_style
                            LyricsCustomizeTab.FORMAT -> R.string.lyrics_canvas_tab_format
                            LyricsCustomizeTab.COLORS -> R.string.sonora_canvas_tab_colors
                            LyricsCustomizeTab.CONTENT -> R.string.sonora_canvas_tab_content
                        },
                    )
                },
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                dark = true,
                compactPortrait = true,
                preview = { previewModifier ->
                    val bitmap = image
                    val ratio = bitmap?.let { it.width.toFloat() / it.height }
                        ?: config.ratio.aspectRatioOrNull
                        ?: 9f / 16f
                    val expandLabel = stringResource(R.string.sonora_canvas_fullscreen_preview)
                    Box(
                        modifier = previewModifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(PlainFill)
                            .clickable(enabled = !isVideo && renderReady, onClickLabel = expandLabel) {
                                haptics.play(Haptic.Tap)
                                showZoomPreview = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (bitmap != null) {
                            Box(
                                modifier = Modifier
                                    .padding(8.dp)
                                    .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                                    .clip(RoundedCornerShape(12.dp)),
                            ) {
                                if (clip != null) {
                                    CanvasArtworkPlayer(
                                        canvas = clip,
                                        isPlaying = true,
                                        modifier = Modifier.matchParentSize().blur(PREVIEW_BLUR),
                                    )
                                    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = CLIP_SCRIM)))
                                }
                                CardPreview(painter, bitmap, timeline.takeIf { isVideo }, Modifier.fillMaxSize())
                            }
                        }
                        if (!failed && !renderReady) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                strokeWidth = 2.5.dp,
                                color = Color.White,
                            )
                        }
                        if (exporting) ExportSpinner(exportProgress)
                        if (!isVideo && renderReady) {
                            Icon(
                                imageVector = Icons.Rounded.ZoomOutMap,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .size(34.dp)
                                    .background(Color.Black.copy(alpha = 0.66f), CircleShape)
                                    .padding(8.dp),
                            )
                        }
                    }
                },
                controls = { tab ->
                    when (tab) {
                        LyricsCustomizeTab.STYLE -> LyricsStyleTab(
                            selected = config.style,
                            onSelect = { style ->
                                haptics.play(Haptic.Tap)
                                updateConfig { it.copy(style = style) }
                            },
                        )

                        LyricsCustomizeTab.FORMAT -> LyricsFormatTab(
                            config = config,
                            isVideo = isVideo,
                            onRatioSelect = { ratio ->
                                haptics.play(Haptic.Tap)
                                updateConfig { it.copy(ratio = ratio) }
                            },
                            onAlignmentSelect = { alignment ->
                                haptics.play(Haptic.Tap)
                                updateConfig { it.copy(alignment = alignment) }
                            },
                            onFormatSelect = { fmt ->
                                haptics.play(Haptic.Tap)
                                updateConfig { it.copy(exportFormat = fmt) }
                            },
                        )

                        LyricsCustomizeTab.COLORS -> LyricsColorsTab(
                            config = config,
                            motionCanvasActive = clip != null,
                            onModeSelect = { mode ->
                                haptics.play(Haptic.Tap)
                                updateConfig { it.copy(colorMode = mode) }
                            },
                            onCustomColorChange = { argb, liveDrag ->
                                if (!liveDrag) haptics.play(Haptic.Tap)
                                updateConfig { it.copy(colorMode = PlaylistColorMode.CUSTOM, customColorArgb = argb) }
                            },
                        )

                        LyricsCustomizeTab.CONTENT -> LyricsContentTab(
                            request = request,
                            visibility = config.visibility,
                            hasShareableQr = trackShareUrl != null,
                            onChange = { transform ->
                                haptics.play(Haptic.Tap)
                                updateConfig { it.copy(visibility = transform(it.visibility)) }
                            },
                        )
                    }
                },
            )

            if (failed) {
                androidx.compose.material3.TextButton(onClick = { retryRender++ }) { Text("Retry preview") }
                Text(
                    text = stringResource(R.string.couldnt_draw_picture),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.16f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val canExport = renderReady && image != null && !exporting && !saving && !sharing
                val busyText = if (exporting && exportProgress > 0.02f) {
                    stringResource(R.string.lyrics_canvas_export_progress, (exportProgress * 100).roundToInt())
                } else {
                    stringResource(R.string.lyrics_share_saving)
                }
                ShareAction(
                    label = stringResource(R.string.save),
                    icon = Icons.Rounded.Download,
                    accent = false,
                    enabled = canExport,
                    plainFill = PlainFill,
                    modifier = Modifier.weight(1f),
                    saved = saved,
                    savedLabel = stringResource(R.string.saved_bang),
                    busy = saving,
                    busyLabel = busyText,
                    onClick = {
                        val drawn = image ?: return@ShareAction
                        if (!renderReady || saving || sharing || exporting) return@ShareAction
                        val format = config.exportFormat
                        haptics.play(Haptic.Tap)
                        saved = false
                        saving = true
                        scope.launch {
                            val done = try {
                                if (isVideo) {
                                    val video = videoFile()
                                    video != null && saveVideoToGallery(context, video, request.song.title)
                                } else {
                                    PlaylistPosterExportManager.saveToGallery(
                                        context = context,
                                        bitmap = drawn,
                                        playlistTitle = request.song.title,
                                        format = format,
                                    )
                                }
                            } finally {
                                saving = false
                            }
                            if (done) {
                                haptics.play(Haptic.ToggleOn)
                            } else {
                                failed = true
                            }
                            saved = done
                        }
                    },
                )
                ShareAction(
                    label = stringResource(R.string.share),
                    icon = Icons.Rounded.IosShare,
                    accent = true,
                    enabled = canExport,
                    modifier = Modifier.weight(1f),
                    busy = sharing,
                    busyLabel = busyText,
                    onClick = {
                        val drawn = image ?: return@ShareAction
                        if (!renderReady || saving || sharing || exporting) return@ShareAction
                        val format = config.exportFormat
                        haptics.play(Haptic.Tap)
                        sharing = true
                        scope.launch {
                            val send = try {
                                if (isVideo) {
                                    videoFile()?.let { shareVideoIntent(context, it) }
                                } else {
                                    PlaylistPosterExportManager.cacheForSharing(
                                        context = context,
                                        bitmap = drawn,
                                        playlistTitle = request.song.title,
                                        format = format,
                                    )?.let { uri ->
                                        PlaylistPosterExportManager.buildShareIntent(
                                            uri = uri,
                                            playlistTitle = request.song.title,
                                            format = format,
                                        )
                                    }
                                }
                            } finally {
                                sharing = false
                            }
                            if (send == null) {
                                failed = true
                                saved = false
                            } else {
                                context.startActivity(
                                    Intent.createChooser(send, context.getString(R.string.share_your_lyrics)),
                                )
                            }
                        }
                    },
                )
            }
        }
    }

    if (showZoomPreview && image != null && !isVideo) {
        LyricsFullscreenZoomDialog(
            bitmap = image!!,
            ratio = image!!.width.toFloat() / image!!.height.coerceAtLeast(1),
            description = stringResource(R.string.your_lyrics_card),
            onDismiss = { showZoomPreview = false },
        )
    }
}

@Composable
private fun LyricsStyleTab(
    selected: LyricsCardStyle,
    onSelect: (LyricsCardStyle) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(132.dp),
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        contentPadding = PaddingValues(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(LyricsCardStyle.entries) { style ->
            val isSelected = style == selected
            val title = when (style) {
                LyricsCardStyle.AMBIENT -> stringResource(R.string.lyrics_canvas_style_ambient)
                LyricsCardStyle.EDITORIAL -> stringResource(R.string.lyrics_canvas_style_editorial)
                LyricsCardStyle.LIQUID_GLASS -> stringResource(R.string.lyrics_canvas_style_liquid_glass)
                LyricsCardStyle.LINER_NOTES -> stringResource(R.string.lyrics_canvas_style_liner_notes)
            }
            val desc = when (style) {
                LyricsCardStyle.AMBIENT -> stringResource(R.string.lyrics_canvas_style_ambient_desc)
                LyricsCardStyle.EDITORIAL -> stringResource(R.string.lyrics_canvas_style_editorial_desc)
                LyricsCardStyle.LIQUID_GLASS -> stringResource(R.string.lyrics_canvas_style_liquid_glass_desc)
                LyricsCardStyle.LINER_NOTES -> stringResource(R.string.lyrics_canvas_style_liner_notes_desc)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSelected) Color.White.copy(alpha = 0.16f) else PlainFill)
                    .border(
                        width = if (isSelected) 1.6.dp else 1.dp,
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(16.dp),
                    )
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onSelect(style) },
                    )
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LyricsStyleMiniGraphic(
                    style = style,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(66.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                )
                Text(
                    text = desc,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LyricsStyleMiniGraphic(style: LyricsCardStyle, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (style) {
            LyricsCardStyle.AMBIENT -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF47213B), Color(0xFF100E18))))
                drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(12f, 18f), Size(w * 0.68f, 8f), CornerRadius(4f, 4f))
                drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(12f, 32f), Size(w * 0.50f, 8f), CornerRadius(4f, 4f))
            }
            LyricsCardStyle.EDITORIAL -> {
                drawRect(Color(0xFFF3F1ED))
                drawLine(Color(0x33000000), Offset(10f, 12f), Offset(w - 10f, 12f), strokeWidth = 1.5f)
                drawRoundRect(Color(0xFF16161B), Offset(12f, 22f), Size(w * 0.66f, 8f), CornerRadius(3f, 3f))
                drawRoundRect(Color(0xFF606068), Offset(12f, 36f), Size(w * 0.45f, 7f), CornerRadius(3f, 3f))
            }
            LyricsCardStyle.LIQUID_GLASS -> {
                drawRect(Brush.linearGradient(listOf(Color(0xFF2B5876), Color(0xFF4E4376))))
                drawRoundRect(Color.White.copy(alpha = 0.24f), Offset(16f, 10f), Size(w - 32f, h - 20f), CornerRadius(10f, 10f))
                drawRoundRect(Color.White.copy(alpha = 0.44f), Offset(16f, 10f), Size(w - 32f, h - 20f), CornerRadius(10f, 10f), style = Stroke(1.4f))
            }
            LyricsCardStyle.LINER_NOTES -> {
                drawRect(Color(0xFFECE4D8))
                drawCircle(Color(0xFF18181C), radius = 14f, center = Offset(32f, h - 18f))
                drawCircle(Color(0xFFFA2D48), radius = 5f, center = Offset(32f, h - 18f))
                drawRoundRect(Color(0xFF3E352E), Offset(12f, 14f), Size(w * 0.68f, 8f), CornerRadius(3f, 3f))
            }
        }
    }
}

@Composable
private fun LyricsFormatTab(
    config: LyricsCardConfig,
    isVideo: Boolean,
    onRatioSelect: (LyricsCardRatio) -> Unit,
    onAlignmentSelect: (LyricsTextAlignment) -> Unit,
    onFormatSelect: (PosterExportFormat) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.sonora_canvas_ratio_title),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = 0.8f),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LyricsCardRatio.entries.forEach { ratio ->
                val selected = ratio == config.ratio
                val label = if (ratio == LyricsCardRatio.FIT) {
                    stringResource(R.string.lyrics_canvas_ratio_fit)
                } else {
                    ratio.label
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) Color.White else PlainFill)
                        .clickable { onRatioSelect(ratio) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) Color.Black else Color.White,
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.lyrics_canvas_alignment_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.72f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LyricsTextAlignment.entries.forEach { align ->
                        val selected = align == config.alignment
                        val label = when (align) {
                            LyricsTextAlignment.LEFT -> stringResource(R.string.lyrics_canvas_align_left)
                            LyricsTextAlignment.CENTERED -> stringResource(R.string.lyrics_canvas_align_centered)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) Color.White else PlainFill)
                                .clickable { onAlignmentSelect(align) }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.Black else Color.White,
                            )
                        }
                    }
                }
            }

            if (!isVideo) {
                Column(modifier = Modifier.weight(0.75f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.sonora_canvas_format_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PosterExportFormat.entries.forEach { fmt ->
                            val selected = fmt == config.exportFormat
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) Color.White else PlainFill)
                                    .clickable { onFormatSelect(fmt) }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = fmt.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color.Black else Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val LYRICS_CUSTOM_SWATCHES = listOf(
    0xFFFA2D48.toInt(),
    0xFF6366F1.toInt(),
    0xFF0EA5E9.toInt(),
    0xFF10B981.toInt(),
    0xFFF59E0B.toInt(),
    0xFFEC4899.toInt(),
)

@Composable
private fun LyricsColorsTab(
    config: LyricsCardConfig,
    motionCanvasActive: Boolean,
    onModeSelect: (PlaylistColorMode) -> Unit,
    onCustomColorChange: (Int, Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (motionCanvasActive) {
            Text(
                text = stringResource(R.string.lyrics_canvas_video_color_note),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlaylistColorMode.entries.forEach { mode ->
                val selected = mode == config.colorMode
                val label = when (mode) {
                    PlaylistColorMode.ARTWORK -> stringResource(R.string.sonora_canvas_color_artwork)
                    PlaylistColorMode.SONORA_THEME -> stringResource(R.string.sonora_canvas_color_theme)
                    PlaylistColorMode.DARK -> stringResource(R.string.sonora_canvas_color_dark)
                    PlaylistColorMode.LIGHT -> stringResource(R.string.sonora_canvas_color_light)
                    PlaylistColorMode.MONOCHROME -> stringResource(R.string.sonora_canvas_color_monochrome)
                    PlaylistColorMode.CUSTOM -> stringResource(R.string.sonora_canvas_color_custom)
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) Color.White else PlainFill)
                        .clickable { onModeSelect(mode) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Color.Black else Color.White,
                    )
                }
            }
        }

        if (config.colorMode == PlaylistColorMode.CUSTOM) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LYRICS_CUSTOM_SWATCHES.forEach { argb ->
                    val chosen = (config.customColorArgb and 0x00FFFFFF) == (argb and 0x00FFFFFF)
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (chosen) 2.dp else 1.dp,
                                color = if (chosen) Color.White else Color.White.copy(alpha = 0.3f),
                                shape = CircleShape,
                            )
                            .clickable { onCustomColorChange(argb, false) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (chosen) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
            var hue by remember(config.customColorArgb) {
                mutableFloatStateOf(argbToHsl(config.customColorArgb)[0])
            }
            Slider(
                value = hue,
                onValueChange = { next ->
                    hue = next
                    onCustomColorChange(hslToArgb(next, 0.76f, 0.44f), true)
                },
                onValueChangeFinished = {
                    onCustomColorChange(hslToArgb(hue, 0.76f, 0.44f), false)
                },
                valueRange = 0f..360f,
                colors = SliderDefaults.colors(
                    thumbColor = Color(hslToArgb(hue, 0.76f, 0.50f)),
                    activeTrackColor = Color(hslToArgb(hue, 0.76f, 0.50f)),
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                ),
            )
        }
    }
}

@Composable
private fun LyricsContentTab(
    request: LyricsShareRequest,
    visibility: LyricsCardVisibility,
    hasShareableQr: Boolean,
    onChange: ((LyricsCardVisibility) -> LyricsCardVisibility) -> Unit,
) {
    val hasTranslation = remember(request.lines) {
        request.lines.any { !it.subText.isNullOrBlank() && it.subText != it.text }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LyricsToggleRow(
            label = stringResource(R.string.lyrics_canvas_toggle_artwork),
            checked = visibility.showArtwork,
            onChecked = { v -> onChange { it.copy(showArtwork = v) } },
        )
        LyricsToggleRow(
            label = stringResource(R.string.lyrics_canvas_toggle_artist),
            checked = visibility.showArtist,
            enabled = request.song.artist.isNotBlank(),
            onChecked = { v -> onChange { it.copy(showArtist = v) } },
        )
        LyricsToggleRow(
            label = stringResource(R.string.lyrics_canvas_toggle_album),
            checked = visibility.showAlbum,
            enabled = !request.song.albumName.isNullOrBlank(),
            onChecked = { v -> onChange { it.copy(showAlbum = v) } },
        )
        LyricsToggleRow(
            label = stringResource(R.string.lyrics_canvas_toggle_translation),
            checked = visibility.showTranslation,
            enabled = hasTranslation,
            onChecked = { v -> onChange { it.copy(showTranslation = v) } },
        )
        LyricsToggleRow(
            label = stringResource(R.string.lyrics_canvas_toggle_quote),
            checked = visibility.showQuoteMark,
            onChecked = { v -> onChange { it.copy(showQuoteMark = v) } },
        )
        LyricsToggleRow(
            label = stringResource(R.string.lyrics_share_show_logo),
            checked = visibility.showSonoraLogo,
            onChecked = { v -> onChange { it.copy(showSonoraLogo = v) } },
        )
        LyricsToggleRow(
            label = stringResource(R.string.sonora_canvas_toggle_tagline),
            checked = visibility.showTagline,
            onChecked = { v -> onChange { it.copy(showTagline = v) } },
        )
        LyricsToggleRow(
            label = stringResource(R.string.lyrics_canvas_toggle_qr),
            subtitle = if (hasShareableQr) null else stringResource(R.string.lyrics_canvas_qr_unavailable),
            checked = visibility.showQrCode && hasShareableQr,
            enabled = hasShareableQr,
            onChecked = { v -> onChange { it.copy(showQrCode = v) } },
        )
    }
}

@Composable
private fun LyricsToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    subtitle: String? = null,
    onChecked: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(PlainFill)
            .alpha(if (enabled) 1f else 0.45f)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onChecked,
            )
            .padding(start = 14.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        IosSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun LyricsFullscreenZoomDialog(
    bitmap: Bitmap,
    ratio: Float,
    description: String,
    onDismiss: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val next = (scale * zoom).coerceIn(1f, 3.5f)
                        scale = next
                        offset = if (next <= 1.01f) Offset.Zero else Offset(offset.x + pan.x, offset.y + pan.y)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                contentDescription = description,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .aspectRatio(ratio)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    .clip(RoundedCornerShape(16.dp)),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close), tint = Color.White)
            }
        }
    }
}

private enum class ShareBackground(@param:StringRes val label: Int, val source: CanvasSource?) {
    GRADIENT(R.string.lyrics_share_gradient, null),
    APPLE(R.string.lyrics_share_apple_canvas, CanvasSource.APPLE),
    SPOTIFY(R.string.lyrics_share_spotify_canvas, CanvasSource.SPOTIFY),
    OTHER(R.string.lyrics_share_canvas, CanvasSource.OTHER),
}

@Composable
private fun ExportSpinner(progress: Float) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.48f)),
        contentAlignment = Alignment.Center,
    ) {
        if (progress > 0.02f) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(34.dp),
                strokeWidth = 3.dp,
                color = Color.White,
            )
            Text(
                text = "${(progress * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(26.dp),
                strokeWidth = 2.5.dp,
                color = Color.White.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun CardPreview(
    painter: LyricsCardPainter?,
    card: Bitmap,
    timeline: ShareTimeline?,
    modifier: Modifier,
) {
    val description = stringResource(R.string.your_lyrics_card)
    if (painter == null || timeline == null) {
        Image(
            bitmap = remember(card) { card.asImageBitmap() },
            contentDescription = description,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
        return
    }
    var elapsedNanos by remember(painter, timeline) { mutableLongStateOf(0L) }
    LaunchedEffect(painter, timeline) {
        val start = withFrameNanos { it }
        val length = (timeline.durationMs + PREVIEW_REST_MS).coerceAtLeast(1L) * 1_000_000L
        // Rasterize only at preview cadence, even on 120 Hz displays.
        while (true) withFrameNanos {
            val next = (it - start) % length
            if (next < elapsedNanos || next - elapsedNanos >= 32_000_000L) elapsedNanos = next
        }
    }
    val previewBitmap = remember(painter) {
        Bitmap.createBitmap(painter.width, painter.height, Bitmap.Config.ARGB_8888)
    }
    val previewImage = remember(previewBitmap) { previewBitmap.asImageBitmap() }
    Canvas(modifier.semantics { contentDescription = description }) {
        painter.render(timeline.trackMsAt(elapsedNanos / 1_000L), previewBitmap)
        drawImage(
            image = previewImage,
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            filterQuality = FilterQuality.Low,
        )
    }
}

private const val DRAWER_SCREEN_SHARE = 0.92f
private const val PREVIEW_REST_MS = 1_200L
private const val CLIP_SCRIM = 0.4f
private val PREVIEW_BLUR = 10.dp
private val PlainFill = Color.White.copy(alpha = 0.10f)
