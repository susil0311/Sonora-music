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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import moe.susil.sonora.R
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.ui.theme.MidnightTokens
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private enum class Work { PREPARING, EXPORTING, APPLYING }

@Composable
internal fun RingtoneDialog(song: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val directory = remember(song.videoId) { File(appContext.cacheDir, "ringtone-${UUID.randomUUID()}") }
    var quality by remember(song.videoId) { mutableStateOf(RingtoneQuality.HIGH) }
    var prepared by remember(song.videoId) { mutableStateOf<PreparedRingtone?>(null) }
    var selection by remember(song.videoId) { mutableStateOf<RingtoneSelection?>(null) }
    var work by remember { mutableStateOf<Work?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var saved by remember { mutableStateOf<Uri?>(null) }
    var applied by remember { mutableStateOf(false) }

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
                selection = RingtoneSelection.initial(input.durationMs)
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

    fun create() {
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
                RingtoneAudio.export(appContext, input, range, chosen, output) { progress = it }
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
            uri?.let { if (Settings.System.canWrite(context)) apply(it) }
        }
    }

    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) create() else error = R.string.ringtone_storage_required
    }
    val settingsPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        saved?.let { apply(it) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // The player can provide its own content color. Painting a dark background
        // alone does not reset it, so establish the dialog's surface/ink pair here.
        Surface(
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(0.92f),
            shape = RoundedCornerShape(MidnightTokens.sheetRadius),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(stringResource(R.string.ringtone_set), style = MaterialTheme.typography.titleLarge)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AsyncImage(
                        model = song.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (saved == null) {
                    Text(stringResource(R.string.ringtone_quality), style = MaterialTheme.typography.titleSmall)
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(MidnightTokens.fieldRadius))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    ) {
                        RingtoneQuality.entries.forEachIndexed { index, option ->
                            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), thickness = 0.5.dp)
                            val choose: () -> Unit = {
                                if (quality != option && work == null) {
                                    prepared?.temporaryFile?.delete()
                                    prepared = null
                                    selection = null
                                    quality = option
                                    error = null
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth().selectable(
                                    selected = quality == option, enabled = work == null,
                                    role = Role.RadioButton, onClick = choose,
                                ).padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(option.labelRes), style = MaterialTheme.typography.bodyLarge)
                                    Text(stringResource(R.string.ringtone_bitrate, option.bitrateKbps),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                RadioButton(selected = quality == option, onClick = null, enabled = work == null)
                            }
                        }
                    }
                    Text(stringResource(R.string.ringtone_quality_hint), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)

                    val input = prepared
                    val range = selection
                    if (input != null && range != null) {
                        RingtoneTrimmer(input, range, enabled = work == null) { selection = it }
                    }
                } else {
                    Text(
                        stringResource(if (applied) R.string.ringtone_applied else R.string.ringtone_saved),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (!applied) Text(stringResource(R.string.ringtone_permission_hint),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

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
                    else -> Button(
                        enabled = work == null, modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                            ) storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            else create()
                        },
                    ) { Text(stringResource(R.string.ringtone_set)) }
                }
                if (!applied) TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(if (saved != null) R.string.done else R.string.cancel))
                }
            }
        }
    }
}

private val RingtoneQuality.labelRes: Int get() = when (this) {
    RingtoneQuality.STANDARD -> R.string.ringtone_standard
    RingtoneQuality.HIGH -> R.string.ringtone_high
    RingtoneQuality.BEST -> R.string.ringtone_best
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun RingtoneTrimmer(
    input: PreparedRingtone,
    selection: RingtoneSelection,
    enabled: Boolean,
    onChange: (RingtoneSelection) -> Unit,
) {
    val context = LocalContext.current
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

    fun change(range: RingtoneSelection) {
        player.pause()
        previewError = false
        onChange(range)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.ringtone_trim), style = MaterialTheme.typography.titleSmall)
        RangeSlider(
            value = (selection.startMs / 1000f)..(selection.endMs / 1000f),
            onValueChange = { change(RingtoneSelection.fromSeconds(it, input.durationMs)) },
            valueRange = 0f..(input.durationMs / 1000f),
            enabled = enabled && input.durationMs > 1000L,
            colors = SliderDefaults.colors(
                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
            ),
        )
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
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(15, 20, 30).filter { input.durationMs >= it * 1000L }.forEach { seconds ->
                FilterChip(
                    selected = selection.durationMs == seconds * 1000L,
                    onClick = { change(RingtoneSelection.preset(selection.startMs, seconds * 1000L, input.durationMs)) },
                    label = { Text(stringResource(R.string.ringtone_seconds, seconds)) },
                    enabled = enabled,
                )
            }
        }
        OutlinedButton(
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (previewing) player.pause()
                else {
                    previewError = false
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
        if (previewError) Text(stringResource(R.string.ringtone_preview_failed),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

private fun time(ms: Long): String {
    val seconds = ms / 1000L
    return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}
