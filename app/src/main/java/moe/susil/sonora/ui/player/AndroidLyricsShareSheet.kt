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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.susil.sonora.R
import moe.susil.sonora.data.canvas.CanvasArtwork
import moe.susil.sonora.data.canvas.CanvasRepository
import moe.susil.sonora.data.canvas.CanvasSource
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.ui.canvas.PlaylistColorMode
import moe.susil.sonora.ui.canvas.PlaylistPosterExportManager
import moe.susil.sonora.ui.canvas.PosterExportFormat
import moe.susil.sonora.ui.canvas.ShareEditorWorkspace
import moe.susil.sonora.ui.canvas.StudioChoice
import moe.susil.sonora.ui.canvas.StudioColorControls
import moe.susil.sonora.ui.canvas.studioDarkTheme
import moe.susil.sonora.ui.components.IosSwitch
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.replay.ShareAction
import moe.susil.sonora.ui.theme.LocalDesignTokens
import java.io.File
import kotlin.math.roundToInt

private enum class LyricsCustomizeTab {
    STYLE,
    FORMAT,
    COLORS,
    CONTENT,
}

@Suppress("UNUSED_PARAMETER")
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
    val appDarkTheme = studioDarkTheme()

    val legacyLogo by AppSettings.lyricsCardLogo.collectAsStateWithLifecycle()
    val configJson by AppSettings.lyricsCanvasConfigJson.collectAsStateWithLifecycle()
    var config by remember(request) {
        mutableStateOf(LyricsCardConfig.fromJson(configJson, fallbackLogoVisible = legacyLogo))
    }

    val trackShareUrl = remember(request.song.videoId) { ShareableTrackLinkResolver.resolve(request.song) }

    fun updateConfig(persist: Boolean = true, transform: (LyricsCardConfig) -> LyricsCardConfig) {
        val next = transform(config).validated()
        val adjusted = if (trackShareUrl == null && next.visibility.showQrCode) {
            next.copy(visibility = next.visibility.copy(showQrCode = false))
        } else {
            next
        }
        config = adjusted
        if (persist) AppSettings.setLyricsCanvasConfigJson(adjusted.toJson())
        if (persist && adjusted.visibility.showSonoraLogo != legacyLogo) {
            AppSettings.setLyricsCardLogo(adjusted.visibility.showSonoraLogo)
        }
    }

    var image by remember(request) { mutableStateOf<Bitmap?>(null) }
    var painter by remember(request) { mutableStateOf<LyricsCardPainter?>(null) }
    var retryRender by remember(request) { mutableStateOf(0) }
    var overflow by remember(request) { mutableStateOf(false) }
    var failed by remember(request) { mutableStateOf(false) }
    var saved by remember(request) { mutableStateOf(false) }
    var saving by remember(request) { mutableStateOf(false) }
    var sharing by remember(request) { mutableStateOf(false) }
    var exporting by remember(request) { mutableStateOf(false) }
    var exportProgress by remember(request) { mutableFloatStateOf(0f) }
    var activeTab by rememberSaveable { mutableStateOf(LyricsCustomizeTab.STYLE) }
    var showZoomPreview by rememberSaveable { mutableStateOf(false) }
    var includeAudio by rememberSaveable { mutableStateOf(true) }
    var previewPlaying by rememberSaveable { mutableStateOf(true) }
    var replayKey by remember { mutableStateOf(0) }
    val busy = saving || sharing || exporting

    var clips by remember(request) {
        mutableStateOf(
            CanvasRepository.cached(request.song)?.let { mapOf(it.source to it) }.orEmpty(),
        )
    }
    LaunchedEffect(request) {
        clips = clips + runCatching { CanvasRepository.shareClipsFor(request.song) }
            .onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyMap())
    }
    var background by rememberSaveable(request.song.videoId) { mutableStateOf(ShareBackground.GRADIENT) }
    var asVideo by rememberSaveable(request.song.videoId) { mutableStateOf(false) }
    val clip = background.source?.takeIf { asVideo }?.let(clips::get)?.let { found ->
        val vertical = config.ratio == LyricsCardRatio.STORY || config.ratio == LyricsCardRatio.PORTRAIT
        if (vertical) found.copy(url = found.portraitUrl ?: found.url) else found
    }
    val timeline = remember(request) { shareTimeline(request.lines) }
    val videoPossible = timeline != null || clips.isNotEmpty()
    val isVideo = asVideo && videoPossible
    var renderReady by remember(request, config, clip, appDarkTheme) { mutableStateOf(false) }

    LaunchedEffect(isVideo, includeAudio, background) { saved = false }
    LaunchedEffect(request, config, clip, appDarkTheme, retryRender) {
        renderReady = false
        failed = false
        overflow = false
        saved = false
        try {
            delay(80)
            val paint = lyricsCardPainter(
                context = context,
                card = request,
                config = config,
                transparent = clip != null,
                appDarkTheme = appDarkTheme,
            )
            image = withContext(Dispatchers.Default) { paint.render(null, paint.previewBitmap()) }
            painter = paint
            renderReady = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: LyricsCardOverflowException) {
            overflow = true
            image = null
            painter = null
        } catch (_: Exception) {
            failed = true
        }
    }

    var exported by remember(request) { mutableStateOf<Pair<Any, File>?>(null) }
    suspend fun videoFile(): File? {
        val look = listOf(clip, config, appDarkTheme, includeAudio)
        exported?.takeIf { it.first == look && it.second.exists() }?.let { return it.second }
        exporting = true
        exportProgress = 0f
        return try {
            val overlay = lyricsCardPainter(
                context = context,
                card = request,
                config = config,
                transparent = clip != null,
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
                includeAudio = includeAudio,
                onAudioUnavailable = { Toast.makeText(context, R.string.studio_video_no_audio, Toast.LENGTH_LONG).show() },
            )?.also { exported = look to it }
        } finally {
            exporting = false
        }
    }

    suspend fun <T> fullImage(action: suspend (Bitmap) -> T): T {
        val fullPainter = lyricsCardPainter(context, request, config, transparent = false, appDarkTheme = appDarkTheme)
        val full = withContext(Dispatchers.Default) { fullPainter.render(null) }
        return try { action(full) } finally { full.recycle() }
    }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss, enabled = !busy) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                    Text(stringResource(R.string.lyrics_share_title), modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    TextButton(onClick = {
                        updateConfig { LyricsCardConfig() }
                        background = ShareBackground.GRADIENT
                        asVideo = false
                        includeAudio = true
                        Toast.makeText(context, R.string.sonora_canvas_reset_done, Toast.LENGTH_SHORT).show()
                    }, enabled = !busy) {
                        Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.sonora_canvas_reset))
                    }
                }
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioChoice(stringResource(R.string.lyrics_share_image), !isVideo,
                        { haptics.play(Haptic.Tap); asVideo = false }, Modifier.weight(1f), !busy)
                    StudioChoice(stringResource(R.string.lyrics_share_video), isVideo,
                        {
                            haptics.play(Haptic.Tap)
                            asVideo = true
                            if (timeline == null && background.source == null) {
                                background = ShareBackground.entries.firstOrNull { it.source?.let { source -> source in clips } == true } ?: ShareBackground.GRADIENT
                            }
                        }, Modifier.weight(1f), !busy && videoPossible)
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
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    enabled = !busy,
                    preview = { previewModifier ->
                        val bitmap = image
                        val ratio = bitmap?.let { it.width.toFloat() / it.height }
                            ?: config.ratio.aspectRatioOrNull
                            ?: 9f / 16f
                        val expandLabel = stringResource(R.string.sonora_canvas_fullscreen_preview)
                        Box(
                            modifier = previewModifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(enabled = renderReady && !busy, onClickLabel = expandLabel) {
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
                                        key(replayKey) {
                                            CanvasArtworkPlayer(
                                                canvas = clip,
                                                isPlaying = previewPlaying && !busy && !showZoomPreview,
                                                modifier = Modifier.matchParentSize().blur(PREVIEW_BLUR),
                                            )
                                        }
                                        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = CLIP_SCRIM)))
                                    }
                                    CardPreview(painter, bitmap, timeline.takeIf { isVideo }, Modifier.fillMaxSize(),
                                        playing = previewPlaying && !busy && !showZoomPreview, replayKey = replayKey)
                                }
                            }
                            if (!failed && !overflow && !renderReady) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    strokeWidth = 2.5.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (exporting) ExportSpinner(exportProgress)
                            if (isVideo && renderReady && !busy) {
                                Row(Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f))) {
                                    IconButton(onClick = { previewPlaying = !previewPlaying }) {
                                        Icon(if (previewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = stringResource(if (previewPlaying) R.string.studio_pause_preview else R.string.studio_play_preview), tint = Color.White)
                                    }
                                    IconButton(onClick = { replayKey++ }) {
                                        Icon(Icons.Rounded.RestartAlt, contentDescription = stringResource(R.string.studio_restart_preview), tint = Color.White)
                                    }
                                }
                            }
                            if (renderReady && !busy) {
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
                                includeAudio = includeAudio,
                                audioPossible = timeline != null,
                                onAudioChange = { includeAudio = it },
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
                                isVideo = isVideo,
                                background = background,
                                availableSources = clips.keys,
                                gradientAvailable = timeline != null,
                                artworkSwatches = painter?.artworkSwatches.orEmpty(),
                                onBackgroundSelect = { background = it },
                                onModeSelect = { mode ->
                                    haptics.play(Haptic.Tap)
                                    updateConfig { it.copy(colorMode = mode) }
                                },
                                onCustomColorChange = { argb, liveDrag ->
                                    if (!liveDrag) haptics.play(Haptic.Tap)
                                    updateConfig(persist = !liveDrag) { it.copy(colorMode = PlaylistColorMode.CUSTOM, customColorArgb = argb) }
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

                if (overflow) {
                    Text(stringResource(R.string.studio_lyrics_overflow), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error)
                    Row {
                        if (config.ratio != LyricsCardRatio.FIT) TextButton(onClick = { updateConfig { it.copy(ratio = LyricsCardRatio.FIT) } }) {
                            Text(stringResource(R.string.studio_use_fit))
                        }
                        if (config.visibility.showTranslation && request.lines.any { !it.subText.isNullOrBlank() }) {
                            TextButton(onClick = { updateConfig { it.copy(visibility = it.visibility.copy(showTranslation = false)) } }) {
                                Text(stringResource(R.string.studio_hide_translation))
                            }
                        }
                    }
                } else if (failed) {
                    TextButton(onClick = { retryRender++ }) { Text(stringResource(R.string.studio_preview_retry)) }
                    Text(
                        text = stringResource(R.string.couldnt_draw_picture),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }

                HorizontalDivider()
                if (renderReady) painter?.let { paint ->
                    Text(if (isVideo && clip != null) "MP4"
                        else if (isVideo) stringResource(R.string.studio_video_duration, ((timeline?.durationMs ?: 10_000L) / 1000f).roundToInt())
                        else stringResource(R.string.studio_image_dimensions, paint.width, paint.height, config.exportFormat.label),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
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
                            modifier = Modifier.weight(1f),
                        saved = saved,
                        savedLabel = stringResource(R.string.saved_bang),
                        busy = saving,
                        busyLabel = busyText,
                        onClick = {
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
                                        fullImage { full ->
                                            PlaylistPosterExportManager.saveToGallery(
                                                context = context, bitmap = full, playlistTitle = request.song.title, format = format,
                                            )
                                        }
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    false
                                } finally {
                                    saving = false
                                }
                                if (done) {
                                    haptics.play(Haptic.ToggleOn)
                                } else {
                                    Toast.makeText(context, R.string.studio_export_failed, Toast.LENGTH_SHORT).show()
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
                            if (!renderReady || saving || sharing || exporting) return@ShareAction
                            val format = config.exportFormat
                            haptics.play(Haptic.Tap)
                            sharing = true
                            scope.launch {
                                val send = try {
                                    if (isVideo) {
                                        videoFile()?.let { shareVideoIntent(context, it) }
                                    } else {
                                        fullImage { full ->
                                            PlaylistPosterExportManager.cacheForSharing(
                                                context = context, bitmap = full, playlistTitle = request.song.title, format = format,
                                            )?.let { uri ->
                                                PlaylistPosterExportManager.buildShareIntent(uri, request.song.title, format)
                                            }
                                        }
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    null
                                } finally {
                                    sharing = false
                                }
                                if (send == null) {
                                    Toast.makeText(context, R.string.studio_export_failed, Toast.LENGTH_SHORT).show()
                                    saved = false
                                } else {
                                    try {
                                        context.startActivity(Intent.createChooser(send, context.getString(R.string.share_your_lyrics)))
                                    } catch (_: Exception) {
                                        Toast.makeText(context, R.string.studio_export_failed, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    if (showZoomPreview && renderReady && image != null) {
        LyricsFullscreenZoomDialog(
            bitmap = image!!,
            ratio = image!!.width.toFloat() / image!!.height.coerceAtLeast(1),
            description = stringResource(R.string.your_lyrics_card),
            painter = painter,
            timeline = timeline.takeIf { isVideo },
            clip = clip,
            isVideo = isVideo,
            playing = previewPlaying,
            replayKey = replayKey,
            onTogglePlay = { previewPlaying = !previewPlaying },
            onRestart = { replayKey++ },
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
            val tokens = LocalDesignTokens.current
            val colors = MaterialTheme.colorScheme
            val cardShape = if (tokens.isBrutalist) tokens.cardShape else RoundedCornerShape(16.dp)
            val accentColor = if (tokens.isBrutalist) tokens.brutalistAccentAt(style.ordinal, colors.background) else colors.primary
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(
                        if (isSelected) {
                            if (tokens.isBrutalist) accentColor.copy(alpha = 0.22f) else colors.primaryContainer
                        } else {
                            colors.surfaceVariant
                        },
                    )
                    .border(
                        width = if (tokens.isBrutalist) (if (isSelected) tokens.borderWidth else 1.5.dp) else if (isSelected) 1.6.dp else 1.dp,
                        color = if (isSelected) accentColor else if (tokens.isBrutalist) colors.outline else colors.outlineVariant,
                        shape = cardShape,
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
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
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
    includeAudio: Boolean,
    audioPossible: Boolean,
    onAudioChange: (Boolean) -> Unit,
    onRatioSelect: (LyricsCardRatio) -> Unit,
    onAlignmentSelect: (LyricsTextAlignment) -> Unit,
    onFormatSelect: (PosterExportFormat) -> Unit,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.sonora_canvas_ratio_title), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LyricsCardRatio.entries.forEach { ratio ->
                StudioChoice(if (ratio == LyricsCardRatio.FIT) stringResource(R.string.lyrics_canvas_ratio_fit) else ratio.label,
                    ratio == config.ratio, { onRatioSelect(ratio) }, Modifier.weight(1f))
            }
        }
        Text(stringResource(R.string.lyrics_canvas_alignment_title), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LyricsTextAlignment.entries.forEach { align ->
                StudioChoice(stringResource(if (align == LyricsTextAlignment.LEFT) R.string.lyrics_canvas_align_left else R.string.lyrics_canvas_align_centered),
                    align == config.alignment, { onAlignmentSelect(align) }, Modifier.weight(1f))
            }
        }
        if (isVideo) {
            LyricsToggleRow(stringResource(R.string.studio_video_audio), includeAudio && audioPossible, enabled = audioPossible, onChecked = onAudioChange)
        } else {
            Text(stringResource(R.string.sonora_canvas_format_title), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PosterExportFormat.entries.forEach { fmt ->
                    StudioChoice(fmt.label, fmt == config.exportFormat, { onFormatSelect(fmt) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LyricsColorsTab(
    config: LyricsCardConfig,
    motionCanvasActive: Boolean,
    isVideo: Boolean,
    background: ShareBackground,
    availableSources: Set<CanvasSource>,
    gradientAvailable: Boolean,
    artworkSwatches: List<Int>,
    onBackgroundSelect: (ShareBackground) -> Unit,
    onModeSelect: (PlaylistColorMode) -> Unit,
    onCustomColorChange: (Int, Boolean) -> Unit,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (isVideo) {
            val choices = ShareBackground.entries.filter { it.source == null || it.source in availableSources }
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                choices.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { choice ->
                            StudioChoice(stringResource(choice.label), choice == background, { onBackgroundSelect(choice) },
                                Modifier.weight(1f), enabled = choice.source != null || gradientAvailable)
                        }
                    }
                }
            }
        }
        if (motionCanvasActive) {
            Text(stringResource(R.string.lyrics_canvas_video_color_note), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            StudioColorControls(config.colorMode, config.customColorArgb, artworkSwatches, onModeSelect, onCustomColorChange)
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
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val rowShape = if (tokens.isBrutalist) tokens.fieldShape else RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(rowShape)
            .background(if (tokens.isBrutalist) colors.surface else colors.surfaceVariant)
            .then(
                if (tokens.isBrutalist) {
                    Modifier.border(1.5.dp, if (checked) tokens.brutalistSky else colors.outline, rowShape)
                } else Modifier,
            )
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
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    painter: LyricsCardPainter?,
    timeline: ShareTimeline?,
    clip: CanvasArtwork?,
    isVideo: Boolean,
    playing: Boolean,
    replayKey: Int,
    onTogglePlay: () -> Unit,
    onRestart: () -> Unit,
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
            Box(
                modifier = Modifier
                    .padding(18.dp)
                    .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    .clip(RoundedCornerShape(16.dp)),
            ) {
                if (clip != null) {
                    key(replayKey) {
                        CanvasArtworkPlayer(canvas = clip, isPlaying = playing, modifier = Modifier.matchParentSize().blur(PREVIEW_BLUR))
                    }
                    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = CLIP_SCRIM)))
                }
                CardPreview(painter, bitmap, timeline, Modifier.fillMaxSize(), playing, replayKey)
            }
            if (isVideo) {
                Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.65f))) {
                    IconButton(onClick = onTogglePlay) {
                        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(if (playing) R.string.studio_pause_preview else R.string.studio_play_preview), tint = Color.White)
                    }
                    IconButton(onClick = onRestart) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = stringResource(R.string.studio_restart_preview), tint = Color.White)
                    }
                }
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
    playing: Boolean = true,
    replayKey: Int = 0,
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
    var elapsedNanos by remember(painter, timeline, replayKey) { mutableLongStateOf(0L) }
    LaunchedEffect(painter, timeline, playing, replayKey) {
        if (!playing) return@LaunchedEffect
        val start = withFrameNanos { it } - elapsedNanos
        val length = (timeline.durationMs + PREVIEW_REST_MS).coerceAtLeast(1L) * 1_000_000L
        // Rasterize only at preview cadence, even on 120 Hz displays.
        while (true) withFrameNanos {
            val next = (it - start) % length
            if (next < elapsedNanos || next - elapsedNanos >= 32_000_000L) elapsedNanos = next
        }
    }
    val previewBitmap = remember(painter) {
        painter.previewBitmap()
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

private const val PREVIEW_REST_MS = 1_200L
private const val CLIP_SCRIM = 0.4f
private val PREVIEW_BLUR = 10.dp

