package moe.susil.sonora.ringtone

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import moe.susil.sonora.R
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.ui.theme.MidnightTokens
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private enum class Work { PREPARING, EXPORTING, APPLYING }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RingtoneDialog(song: Song, initialPositionMs: Long? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val directory = remember(song.videoId) { File(appContext.cacheDir, "ringtone-${UUID.randomUUID()}") }
    val preferences = remember(appContext) { appContext.getSharedPreferences("ringtone_studio", android.content.Context.MODE_PRIVATE) }
    var quality by remember(song.videoId) {
        mutableStateOf(RingtoneQuality.entries.firstOrNull {
            it.name == preferences.getString("quality", null)
        } ?: RingtoneQuality.HIGH)
    }
    var prepared by remember(song.videoId) { mutableStateOf<PreparedRingtone?>(null) }
    var selection by remember(song.videoId) { mutableStateOf<RingtoneSelection?>(null) }
    var work by remember { mutableStateOf<Work?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var saved by remember { mutableStateOf<Uri?>(null) }
    var applied by remember { mutableStateOf(false) }
    var applyAfterSave by remember { mutableStateOf(true) }
    var softFades by remember { mutableStateOf(false) }
    var customEditing by remember { mutableStateOf(false) }
    var changingQuality by remember(song.videoId) { mutableStateOf(false) }
    var rememberedRange by remember(song.videoId) { mutableStateOf<RingtoneSelection?>(null) }

    DisposableEffect(directory) {
        onDispose { directory.deleteRecursively() }
    }

    fun prepare() {
        if (work != null) return
        val chosen = quality
        work = Work.PREPARING
        progress = null
        error = null
        scope.launch {
            try {
                val input = RingtoneAudio.prepare(appContext, song, chosen, directory) { fraction ->
                    val old = progress
                    if (fraction == null || old == null || fraction >= 1f || abs(old - fraction) >= 0.01f) {
                        progress = fraction
                    }
                }
                prepared = input
                val prior = rememberedRange
                selection = RingtoneSelection.preset(prior?.startMs ?: initialPositionMs ?: 0L,
                    prior?.durationMs ?: RingtoneSelection.MAX_PRESET_MS, input.durationMs)
                rememberedRange = null
                changingQuality = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = R.string.ringtone_prepare_failed
            } finally {
                work = null
                progress = null
            }
        }
    }

    fun apply(uri: Uri) {
        if (work != null) return
        if (!Settings.System.canWrite(context)) {
            error = R.string.ringtone_permission_required
            return
        }
        work = Work.APPLYING
        error = null
        scope.launch {
            try {
                RingtoneAudio.setDefault(appContext, uri)
                applied = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = R.string.ringtone_apply_failed
            } finally {
                work = null
            }
        }
    }

    fun create(shouldApply: Boolean) {
        val input = prepared ?: return
        val range = selection ?: return
        val chosen = quality
        if (work != null || saved != null) return
        work = Work.EXPORTING
        progress = null
        error = null
        scope.launch {
            val output = File(directory, "clip-${UUID.randomUUID()}.m4a")
            var uri: Uri? = null
            try {
                RingtoneAudio.export(appContext, input, range, chosen, output, softFades = softFades) { progress = it }
                progress = null
                uri = RingtoneAudio.save(appContext, song, output)
                saved = uri
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = R.string.ringtone_export_failed
            } finally {
                output.delete()
                work = null
                progress = null
            }
            // When already authorised, the original explicit action is enough.
            // Otherwise the saved clip stays intact while the user grants access.
            uri?.let { if (shouldApply && Settings.System.canWrite(context)) apply(it) }
        }
    }

    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) create(applyAfterSave) else error = R.string.ringtone_storage_required
    }
    val settingsPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        saved?.let { apply(it) }
    }

    fun requestCreate(shouldApply: Boolean) {
        applyAfterSave = shouldApply
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        else create(shouldApply)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = MidnightTokens.sheetRadius, topEnd = MidnightTokens.sheetRadius),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 840.dp).padding(horizontal = 20.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (prepared == null) 12.dp else 8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.ringtone_studio_title), Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = onDismiss) { Text(stringResource(if (saved != null) R.string.done else R.string.ringtone_close)) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MidnightTokens.fieldRadius))
                        .background(lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.secondaryContainer, 0.35f)).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AsyncImage(
                        model = song.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(if (prepared == null) 52.dp else 44.dp).clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (saved == null) {
                    val input = prepared
                    val range = selection
                    if (input != null && !changingQuality) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.ringtone_quality), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(stringResource(quality.labelRes) + " · " +
                                    stringResource(R.string.ringtone_bitrate_short, quality.bitrateKbps),
                                    style = MaterialTheme.typography.bodyMedium)
                            }
                            TextButton(enabled = work == null, onClick = { changingQuality = true }) {
                                Text(stringResource(R.string.ringtone_change_quality))
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.ringtone_quality), Modifier.weight(1f),
                                style = MaterialTheme.typography.titleSmall)
                            if (input != null) TextButton(onClick = { changingQuality = false }) {
                                Text(stringResource(R.string.done))
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            RingtoneQuality.entries.toList().chunked(2).forEach { options ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    options.forEach { option ->
                                        val choose: () -> Unit = {
                                            if (quality != option && work == null) {
                                                // Retain the already prepared audio when only the AAC target changes.
                                                if (quality.source != option.source && prepared?.temporaryFile != null) {
                                                    rememberedRange = selection
                                                    prepared?.temporaryFile?.delete()
                                                    prepared = null
                                                    selection = null
                                                    customEditing = false
                                                }
                                                quality = option
                                                preferences.edit().putString("quality", option.name).apply()
                                                error = null
                                            }
                                            if (work == null) changingQuality = false
                                        }
                                        Row(
                                            Modifier.weight(1f).clip(RoundedCornerShape(MidnightTokens.fieldRadius))
                                                .background(if (quality == option) MaterialTheme.colorScheme.secondaryContainer
                                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                                .selectable(
                                                    selected = quality == option, enabled = work == null,
                                                    role = Role.RadioButton, onClick = choose,
                                                ).padding(horizontal = 10.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                val ink = if (quality == option) MaterialTheme.colorScheme.onSecondaryContainer
                                                    else MaterialTheme.colorScheme.onSurface
                                                Text(stringResource(option.labelRes), style = MaterialTheme.typography.titleSmall, color = ink)
                                                Text(stringResource(R.string.ringtone_bitrate_short, option.bitrateKbps),
                                                    style = MaterialTheme.typography.bodySmall, color = ink)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Text(stringResource(R.string.ringtone_quality_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (input != null && range != null) {
                        RingtoneTrimmer(
                            input, range, enabled = work == null && !changingQuality, initialPositionMs = initialPositionMs,
                            softFades = softFades, onSoftFades = { softFades = it },
                            onCustomEditing = { customEditing = it },
                        ) { selection = it }
                        Text(
                            stringResource(R.string.ringtone_estimated_size,
                                (range.durationMs * quality.bitrateKbps / 8000L).coerceAtLeast(1L)),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else {
                    Text(
                        stringResource(if (applied) R.string.ringtone_applied else R.string.ringtone_saved),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (!applied && applyAfterSave && !Settings.System.canWrite(context)) Text(stringResource(R.string.ringtone_permission_hint),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

            }
            HorizontalDivider()
            Column(
                Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                work?.let { active ->
                    Text(stringResource(when (active) {
                        Work.PREPARING -> R.string.ringtone_preparing
                        Work.EXPORTING -> R.string.ringtone_exporting
                        Work.APPLYING -> R.string.ringtone_applying
                    }), style = MaterialTheme.typography.bodyMedium)
                    val fraction = progress
                    if (fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                }
                error?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }

                when {
                    applied -> Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.done)) }
                    saved != null -> Button(
                        enabled = work == null,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val uri = saved
                            if (uri != null) {
                                applyAfterSave = true
                                if (Settings.System.canWrite(context)) apply(uri)
                                else {
                                    error = null
                                    try {
                                        settingsPermission.launch(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                            Uri.parse("package:${context.packageName}")))
                                    } catch (_: Exception) {
                                        error = R.string.ringtone_permission_required
                                    }
                                }
                            }
                        },
                    ) { Text(stringResource(R.string.ringtone_set)) }
                    prepared == null -> Button(
                        onClick = ::prepare, enabled = work == null, modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.ringtone_prepare)) }
                    else -> {
                        Button(
                            enabled = work == null && !customEditing && !changingQuality, modifier = Modifier.fillMaxWidth(),
                            onClick = { requestCreate(true) },
                        ) { Text(stringResource(R.string.ringtone_set)) }
                        TextButton(
                            enabled = work == null && !customEditing && !changingQuality, modifier = Modifier.fillMaxWidth(),
                            onClick = { requestCreate(false) },
                        ) { Text(stringResource(R.string.ringtone_save_only)) }
                    }
                }
            }
        }
    }
}

private val RingtoneQuality.labelRes: Int get() = when (this) {
    RingtoneQuality.STANDARD -> R.string.ringtone_standard
    RingtoneQuality.HIGH -> R.string.ringtone_high
    RingtoneQuality.BEST -> R.string.ringtone_best_short
    RingtoneQuality.ULTRA -> R.string.ringtone_ultra
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun RingtoneTrimmer(
    input: PreparedRingtone,
    selection: RingtoneSelection,
    enabled: Boolean,
    initialPositionMs: Long?,
    softFades: Boolean,
    onSoftFades: (Boolean) -> Unit,
    onCustomEditing: (Boolean) -> Unit,
    onChange: (RingtoneSelection) -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val player = remember(input.uri) {
        ExoPlayer.Builder(context.applicationContext).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
        }
    }
    var previewing by remember(player) { mutableStateOf(false) }
    var previewError by remember(player) { mutableStateOf(false) }
    var previewMs by remember(player) { mutableStateOf(0L) }
    var loop by remember(player) { mutableStateOf(false) }
    var customOpen by remember(input.uri) { mutableStateOf(false) }
    var customText by remember(input.uri) { mutableStateOf("") }
    var zoomWindow by remember(input.uri) { mutableStateOf<RingtoneSelection?>(null) }
    var advancedOpen by remember(input.uri) { mutableStateOf(false) }
    val customLength = RingtoneSelection.customLengthMs(customText, input.durationMs)
    val waveform = rememberRingtoneWaveform(input)
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                previewing = playWhenReady
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    player.pause()
                    previewing = false
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                previewing = false
                previewError = true
                player.pause()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.pause()
        }
        player.addListener(listener)
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(enabled) { if (!enabled) player.pause() }
    LaunchedEffect(loop) { player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }
    LaunchedEffect(previewing, selection, softFades) {
        while (previewing) {
            previewMs = player.currentPosition.coerceIn(0L, selection.durationMs)
            val fadeIn = minOf(if (softFades) 500L else 35L, selection.durationMs / 3)
            val fadeOut = minOf(if (softFades) 800L else 80L, selection.durationMs / 3)
            player.volume = minOf(
                if (fadeIn > 0) previewMs.toFloat() / fadeIn else 1f,
                if (fadeOut > 0) (selection.durationMs - previewMs).toFloat() / fadeOut else 1f,
                1f,
            ).coerceIn(0f, 1f)
            delay(40)
        }
        player.volume = 1f
    }
    fun closeCustom() {
        customOpen = false
        onCustomEditing(false)
    }

    fun change(range: RingtoneSelection) {
        player.pause()
        previewError = false
        previewMs = 0L
        onChange(range)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.ringtone_trim), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            TextButton(enabled = enabled && input.durationMs > 1000, onClick = {
                zoomWindow = if (zoomWindow != null) null else RingtoneSelection(
                    (selection.startMs - 10_000).coerceAtLeast(0L),
                    (selection.endMs + 10_000).coerceAtMost(input.durationMs),
                )
            }) {
                Text(stringResource(if (zoomWindow == null) R.string.ringtone_zoom else R.string.ringtone_full_track))
            }
        }
        val window = zoomWindow ?: RingtoneSelection(0L, input.durationMs)
        Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
            RingtoneWaveformView(waveform, input.durationMs, window, selection,
                if (previewing) selection.startMs + previewMs else null, Modifier.fillMaxSize())
            RangeSlider(
                modifier = Modifier.fillMaxWidth(),
                value = (selection.startMs / 1000f)..(selection.endMs / 1000f),
                onValueChange = {
                    closeCustom()
                    val relative = RingtoneSelection.fromSeconds(
                        (it.start - window.startMs / 1000f)..(it.endInclusive - window.startMs / 1000f),
                        window.durationMs,
                    )
                    change(RingtoneSelection(window.startMs + relative.startMs, window.startMs + relative.endMs))
                },
                valueRange = (window.startMs / 1000f)..(window.endMs / 1000f),
                enabled = enabled && input.durationMs > 1000L,
                colors = SliderDefaults.colors(
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    disabledActiveTrackColor = Color.Transparent,
                    disabledInactiveTrackColor = Color.Transparent,
                ),
            )
        }
        RingtoneWaveformStatus(waveform)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.ringtone_start, time(selection.startMs)),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Start,
            )
            Text(
                stringResource(R.string.ringtone_length, time(selection.durationMs)),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.ringtone_end, time(selection.endMs)),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.End,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            listOf(15, 20, 30).filter { input.durationMs >= it * 1000L }.forEach { seconds ->
                FilterChip(
                    selected = !customOpen && selection.durationMs == seconds * 1000L,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        closeCustom()
                        zoomWindow = null
                        change(RingtoneSelection.preset(selection.startMs, seconds * 1000L, input.durationMs))
                    },
                    label = { Text(stringResource(R.string.ringtone_seconds, seconds)) },
                    enabled = enabled,
                )
            }
            FilterChip(
                selected = customOpen || listOf(15L, 20L, 30L).none { selection.durationMs == it * 1000L },
                onClick = {
                    if (customOpen) closeCustom()
                    else {
                        player.pause()
                        customText = String.format(Locale.ROOT, "%.3f", selection.durationMs / 1000.0).trimEnd('0').trimEnd('.')
                        customOpen = true
                        onCustomEditing(true)
                    }
                },
                label = { Text(stringResource(R.string.ringtone_custom)) },
                enabled = enabled,
            )
        }
        if (customOpen) {
            OutlinedTextField(
                value = customText,
                onValueChange = { customText = it.take(14) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.ringtone_custom_seconds)) },
                supportingText = {
                    Text(stringResource(R.string.ringtone_custom_hint, time(input.durationMs)))
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                isError = customText.isNotEmpty() && customLength == null,
                enabled = enabled,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { closeCustom() }) { Text(stringResource(R.string.cancel)) }
                Button(
                    enabled = enabled && customLength != null,
                    onClick = {
                        customLength?.let {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            zoomWindow = null
                            change(RingtoneSelection.preset(selection.startMs, it, input.durationMs))
                            closeCustom()
                        }
                    },
                ) { Text(stringResource(R.string.ringtone_use_duration)) }
            }
        }
        OutlinedButton(
            enabled = enabled && !customOpen,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (previewing) player.pause()
                else {
                    previewError = false
                    previewMs = 0L
                    player.setMediaItem(RingtoneAudio.mediaItem(input, selection))
                    player.prepare()
                    player.play()
                }
            },
        ) {
            if (!previewing) Icon(SfIcons.Play, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(if (previewing) R.string.ringtone_stop_preview else R.string.ringtone_preview),
                modifier = if (previewing) Modifier else Modifier.padding(start = 8.dp))
        }
        if (previewing) Text(
            stringResource(R.string.ringtone_preview_position, time(previewMs), time(selection.durationMs)),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        if (previewError) Text(stringResource(R.string.ringtone_preview_failed),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = { advancedOpen = !advancedOpen }, enabled = enabled,
            modifier = Modifier.align(Alignment.Start)) {
            Text(stringResource(if (advancedOpen) R.string.ringtone_hide_options else R.string.ringtone_more_options))
        }
        if (advancedOpen) {
            if (initialPositionMs != null) {
                TextButton(enabled = enabled, onClick = {
                    closeCustom()
                    zoomWindow = null
                    change(RingtoneSelection.preset(initialPositionMs, selection.durationMs, input.durationMs))
                }) { Text(stringResource(R.string.ringtone_current_position)) }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.ringtone_soft_fades), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.ringtone_soft_fades_hint), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = softFades, enabled = enabled, onCheckedChange = onSoftFades)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ringtone_loop), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = loop, enabled = enabled, onCheckedChange = { loop = it })
            }
        }
    }
}

private fun time(ms: Long): String {
    val seconds = ms / 1000L
    val base = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    val fraction = ms % 1000L
    return if (fraction == 0L) base else base + String.format(Locale.ROOT, ".%03d", fraction).trimEnd('0')
}
