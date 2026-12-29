package moe.susil.sonora.ui.components

import moe.susil.sonora.ui.theme.LocalNocturne
import moe.susil.sonora.ui.theme.Nocturne

import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import moe.susil.sonora.R
import moe.susil.sonora.data.YtMusicRepository
import moe.susil.sonora.data.model.SearchFilter
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.recognition.RecognitionFingerprint
import moe.susil.sonora.data.recognition.RecognitionHistory
import moe.susil.sonora.data.recognition.RecognitionLaunch
import moe.susil.sonora.data.recognition.RecognitionMatch
import moe.susil.sonora.data.recognition.RecognitionPlaybackLease
import moe.susil.sonora.data.recognition.RecognitionProviderSettings
import moe.susil.sonora.data.recognition.RecognitionResult
import moe.susil.sonora.data.recognition.RecognitionRetry
import moe.susil.sonora.data.recognition.SongRecognizer
import moe.susil.sonora.data.recognition.isConfidentRecognitionMatch
import moe.susil.sonora.data.recognition.recognitionCandidates
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.theme.rememberArtworkPalette
import java.text.DateFormat
import java.util.Date

/**
 * Midnight-styled discovery card for the idle Search screen that launches
 * Sonora Recognition with one tap.
 */
@Composable
internal fun RecognitionDiscoveryCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    if (!remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE) }) return
    val colors = MaterialTheme.colorScheme
    val tokens = LocalDesignTokens.current
    Surface(
        onClick = {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
            RecognitionLaunch.open(autoStart = false)
        },
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 10.dp),
        shape = tokens.cardShape,
        color = colors.surfaceContainerLow,
        border = BorderStroke(tokens.borderWidth, if (tokens.isBrutalist) colors.outline else colors.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(colors.primary.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.size(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.recognition_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.recognition_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.size(10.dp))
            Icon(
                imageVector = SfIcons.ChevronRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

/** Present at the app root so widget, launcher and tile requests work from any page. */
@Composable
internal fun RecognitionHost(
    profileKey: String,
    enabled: Boolean,
    foreground: Boolean,
    reduceMotion: Boolean,
    controller: MediaController?,
    onSearch: (String) -> Unit,
    onPlay: (Song) -> Boolean,
) {
    val pending by RecognitionLaunch.pending.collectAsStateWithLifecycle()
    var open by remember(profileKey) { mutableStateOf(false) }
    var startImmediately by remember(profileKey) { mutableStateOf(false) }
    LaunchedEffect(pending, enabled, foreground) {
        val request = pending ?: return@LaunchedEffect
        if (SystemClock.elapsedRealtime() - request.createdAt > 30_000L) {
            RecognitionLaunch.handled(request)
        } else if (enabled && foreground) {
            if (!open) startImmediately = request.autoStart
            open = true
            RecognitionLaunch.handled(request)
        }
    }
    if (open && enabled) {
        RecognitionDialog(
            profileKey, reduceMotion, controller,
            autoStart = startImmediately,
            onDismiss = { open = false },
            onSearch = { open = false; onSearch(it) },
            onPlay = { if (onPlay(it)) open = false },
        )
    } else if (!enabled && open) {
        LaunchedEffect(enabled) { open = false }
    }
}

private enum class RecognitionStage {
    READY, LISTENING, IDENTIFYING, FOUND, NO_MATCH, FAILED, RATE_LIMITED, PERMISSION_DENIED, DEFERRED, QUEUED, MIC_BUSY
}

@Composable
private fun RecognitionDialog(
    profileKey: String,
    reduceMotion: Boolean,
    controller: MediaController?,
    autoStart: Boolean,
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit,
    onPlay: (Song) -> Unit,
) {
    val context = LocalContext.current
    val historyStore = remember(context, profileKey) { RecognitionHistory(context, profileKey) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val latestController by rememberUpdatedState(controller)
    var history by remember(historyStore) { mutableStateOf(historyStore.read()) }
    var pendingCount by remember(historyStore) { mutableIntStateOf(historyStore.pending().size) }
    var historyQuery by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf(RecognitionStage.READY) }
    var found by remember { mutableStateOf<RecognitionMatch?>(null) }
    var deferred by remember { mutableStateOf<RecognitionFingerprint?>(null) }
    var candidates by remember { mutableStateOf<List<Song>>(emptyList()) }
    var resolving by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var permissionPending by remember { mutableStateOf(false) }
    var levels by remember { mutableStateOf(List(36) { 0f }) }
    var progress by remember { mutableStateOf(0f) }
    var providerSettings by remember { mutableStateOf<RecognitionProviderSettings?>(null) }
    var backupEnabled by remember { mutableStateOf(false) }
    var configureProvider by remember { mutableStateOf(false) }
    var tokenInput by remember { mutableStateOf("") }
    var providerError by remember { mutableStateOf(false) }
    var configuring by remember { mutableStateOf(false) }
    var queueing by remember { mutableStateOf(false) }
    val busy = stage == RecognitionStage.LISTENING || stage == RecognitionStage.IDENTIFYING

    fun begin() {
        found = null
        deferred = null
        candidates = emptyList()
        progress = 0f
        levels = List(36) { 0f }
        stage = RecognitionStage.LISTENING
        attempt++
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionPending = false
        if (granted) begin() else stage = RecognitionStage.PERMISSION_DENIED
    }

    fun cancelListening() {
        // Cancelling the effect releases the playback lease and microphone.
        attempt = 0
        stage = RecognitionStage.READY
        progress = 0f
        levels = List(36) { 0f }
    }

    fun listen() {
        if (permissionPending || busy) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            begin()
        } else {
            permissionPending = true
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // The app's microphone action, widget, tile and private shortcut are explicit
    // user gestures. Public intents cannot cause this effect to run.
    LaunchedEffect(Unit) { if (autoStart) listen() }
    LaunchedEffect(historyStore) {
        val settings = withContext(Dispatchers.IO) { RecognitionProviderSettings(context, historyStore.scope) }
        providerSettings = settings
        backupEnabled = withContext(Dispatchers.IO) { settings.token() != null }
        withContext(Dispatchers.IO) {
            historyStore.pending().forEach { item -> runCatching { RecognitionRetry.schedule(context, historyStore.scope, item) } }
        }
    }
    DisposableEffect(historyStore) {
        val dispose = historyStore.observe {
            history = historyStore.read()
            pendingCount = historyStore.pending().size
        }
        onDispose(dispose)
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val dismissLatest by rememberUpdatedState(onDismiss)
    val busyLatest by rememberUpdatedState(busy)
    val permissionLatest by rememberUpdatedState(permissionPending)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            // The system permission prompt can pause the activity. Keep the
            // dialog alive for its callback, but never keep capturing off screen.
            if (!permissionLatest && (event == Lifecycle.Event.ON_STOP ||
                    (event == Lifecycle.Event.ON_PAUSE && busyLatest))) dismissLatest()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(attempt) {
        if (attempt == 0) return@LaunchedEffect
        lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
        val micLease = moe.susil.sonora.data.search.MicrophoneCaptureGate.shared.tryAcquire()
        if (micLease == null) {
            stage = RecognitionStage.MIC_BUSY
            return@LaunchedEffect
        }
        var lease: RecognitionPlaybackLease? = null
        try {
            val settings = withContext(Dispatchers.IO) {
                providerSettings ?: RecognitionProviderSettings(context, historyStore.scope)
            }
            val token = withContext(Dispatchers.IO) { settings.token() }
            lease = RecognitionPlaybackLease.acquire(latestController)
            when (val result = SongRecognizer.recognize(
                context = context,
                auddToken = token,
                onLevel = { level, fraction ->
                    levels = levels.drop(1) + level
                    progress = fraction
                },
                onCaptureEnded = { lease?.release(); micLease.close() },
                onIdentifying = { stage = RecognitionStage.IDENTIFYING },
            )) {
                is RecognitionResult.Found -> {
                    found = result.match
                    history = historyStore.save(result.match)
                    stage = RecognitionStage.FOUND
                    haptics.play(Haptic.Select)
                }
                is RecognitionResult.DeferredMatch -> {
                    deferred = result.fingerprint
                    stage = RecognitionStage.DEFERRED
                }
                RecognitionResult.NoMatch -> stage = RecognitionStage.NO_MATCH
                RecognitionResult.Failed -> stage = RecognitionStage.FAILED
                RecognitionResult.RateLimited -> stage = RecognitionStage.RATE_LIMITED
            }
        } finally {
            lease?.release()
            micLease.close()
        }
    }

    LaunchedEffect(found) {
        val match = found ?: return@LaunchedEffect
        candidates = emptyList()
        resolving = true
        try {
            val page = YtMusicRepository.searchPage(match.searchQuery, SearchFilter.SONGS, anonymous = false).getOrNull()
            if (page != null) candidates = recognitionCandidates(page.rows, match)
        } finally {
            resolving = false
        }
    }

    val tokens = LocalDesignTokens.current
    val palette = if (!LocalNocturne.current && found != null && !tokens.disableBlur) rememberArtworkPalette(found?.artworkUrl) else null
    val colors = MaterialTheme.colorScheme
    val accent = palette?.accent ?: colors.primary
    val foreground = palette?.onBackground ?: colors.onSurface
    val secondary = palette?.onBackgroundVariant ?: colors.onSurfaceVariant
    val background = palette?.background ?: colors.surfaceContainer

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp).widthIn(max = 460.dp),
            shape = RoundedCornerShape(tokens.sheetRadius),
            color = background,
            contentColor = foreground,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_notification_logo), null, tint = accent, modifier = Modifier.size(22.dp))
                    Text(
                        stringResource(R.string.recognition_title),
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.recognition_close))
                    }
                }
                Crossfade(targetState = found, animationSpec = if (reduceMotion) snap() else tween(260), label = "Recognition result") { match ->
                    if (match == null) {
                        RecognitionSignal(
                            listening = stage == RecognitionStage.LISTENING,
                            busy = busy, levels = levels, progress = progress, accent = accent, reduceMotion = reduceMotion,
                            enabled = !permissionPending && !configuring && !queueing,
                            actionLabel = stringResource(if (busy) R.string.recognition_cancel else R.string.recognition_tap_to_listen),
                            onAction = { if (busy) cancelListening() else listen() },
                        )
                    } else {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(166.dp).clip(tokens.artworkShape).background(accent.copy(alpha = .14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.MusicNote, null, tint = accent, modifier = Modifier.size(46.dp))
                                AsyncImage(
                                    model = match.artworkUrl, contentDescription = null,
                                    contentScale = ContentScale.Crop, modifier = Modifier.size(166.dp),
                                )
                            }
                            Text(match.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 12.dp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                            if (match.artist.isNotBlank()) {
                                Text(match.artist, style = MaterialTheme.typography.bodyLarge, color = secondary,
                                    textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            Text(stringResource(R.string.recognition_matched_provider, match.provider),
                                style = MaterialTheme.typography.labelMedium, color = accent, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                val message = when (stage) {
                    RecognitionStage.READY -> R.string.recognition_tap_to_listen
                    RecognitionStage.LISTENING -> R.string.recognition_listening
                    RecognitionStage.IDENTIFYING -> R.string.recognition_identifying
                    RecognitionStage.FOUND -> R.string.recognition_found
                    RecognitionStage.NO_MATCH -> R.string.recognition_no_match
                    RecognitionStage.FAILED -> R.string.recognition_failed
                    RecognitionStage.RATE_LIMITED -> R.string.recognition_rate_limited
                    RecognitionStage.PERMISSION_DENIED -> R.string.recognition_permission_denied
                    RecognitionStage.DEFERRED -> R.string.recognition_deferred
                    RecognitionStage.QUEUED -> R.string.recognition_queued
                    RecognitionStage.MIC_BUSY -> R.string.recognition_mic_busy
                }
                if (stage != RecognitionStage.FOUND) Text(
                    when (stage) {
                        RecognitionStage.IDENTIFYING -> voiceText(VoiceLine.RECOGNITION_IDENTIFYING, stringResource(message))
                        RecognitionStage.NO_MATCH -> voiceText(VoiceLine.RECOGNITION_NO_MATCH, stringResource(message))
                        else -> stringResource(message)
                    },
                    style = MaterialTheme.typography.bodyMedium, color = secondary, textAlign = TextAlign.Center)

                found?.let { match ->
                    val exact = candidates.filter { isConfidentRecognitionMatch(match, it) }
                    if (exact.size == 1) {
                        Button(onClick = { onPlay(exact.single()) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Text(stringResource(R.string.recognition_play), modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                    OutlinedButton(onClick = { onSearch(match.searchQuery) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.recognition_find))
                    }
                    if (resolving) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text(stringResource(R.string.recognition_finding_versions), color = secondary, style = MaterialTheme.typography.bodySmall)
                    }
                    if (candidates.isNotEmpty()) {
                        Text(stringResource(R.string.recognition_versions), modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.titleSmall)
                        candidates.forEach { song ->
                            MatchRow(song.title, song.artist + listOfNotNull(song.albumName, song.durationText).joinToString(" · ", prefix = if (song.albumName != null || song.durationText != null) " · " else ""),
                                song.thumbnailUrl, accent, onClick = { onPlay(song) }, play = true)
                        }
                    }
                }

                if (busy) {
                    OutlinedButton(onClick = { cancelListening() }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.recognition_cancel))
                    }
                } else {
                    deferred?.let { fingerprint ->
                        Button(
                            onClick = {
                                queueing = true
                                scope.launch {
                                    val queued = withContext(Dispatchers.IO) {
                                        val item = historyStore.enqueue(fingerprint) ?: return@withContext false
                                        // Persisted item is also rescheduled when the dialog is next opened.
                                        runCatching { RecognitionRetry.schedule(context, historyStore.scope, item) }
                                        true
                                    }
                                    queueing = false
                                    if (queued) {
                                        pendingCount = historyStore.pending().size
                                        deferred = null
                                        stage = RecognitionStage.QUEUED
                                    }
                                }
                            },
                            enabled = pendingCount < 5 && !queueing,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.recognition_queue_retry)) }
                        if (pendingCount >= 5) Text(stringResource(R.string.recognition_pending_limit), color = secondary, style = MaterialTheme.typography.bodySmall)
                    }
                    val label = if (stage == RecognitionStage.READY || stage == RecognitionStage.PERMISSION_DENIED)
                        R.string.recognition_start else R.string.recognition_retry
                    if (stage != RecognitionStage.READY) {
                        OutlinedButton(onClick = { listen() }, enabled = !permissionPending && !configuring && !queueing, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(label))
                        }
                    }
                    if (stage == RecognitionStage.PERMISSION_DENIED) {
                        TextButton(onClick = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))) }
                        }) { Text(stringResource(R.string.recognition_open_settings)) }
                    }

                    if (pendingCount > 0) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.recognition_pending_count, pendingCount),
                                modifier = Modifier.weight(1f), color = secondary, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        historyStore.clearPending()
                                        runCatching { RecognitionRetry.cancel(context, historyStore.scope) }
                                    }
                                    pendingCount = 0
                                }
                            }) { Text(stringResource(R.string.recognition_cancel_pending)) }
                        }
                    }
                    if (history.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.recognition_history), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = { confirmClear = true }) { Text(stringResource(R.string.recognition_clear)) }
                        }
                        OutlinedTextField(value = historyQuery, onValueChange = { historyQuery = it }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.recognition_search_history)) })
                        history.filter { item ->
                            item.identity != found?.identity && item.searchQuery.contains(historyQuery, ignoreCase = true)
                        }.forEach { match ->
                            val date = match.detectedAt.takeIf { it > 0L }?.let {
                                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
                            }
                            MatchRow(match.title, listOfNotNull(match.artist.takeIf { it.isNotBlank() }, date).joinToString(" · "),
                                match.artworkUrl, accent, onClick = {
                                    deferred = null
                                    found = match
                                    stage = RecognitionStage.FOUND
                                }, onRemove = { history = historyStore.remove(match.identity) })
                        }
                    }
                    if (providerSettings != null) {
                        TextButton(onClick = { configureProvider = !configureProvider; tokenInput = ""; providerError = false }) {
                            Text(stringResource(if (backupEnabled) R.string.recognition_backup_enabled else R.string.recognition_backup_setup))
                        }
                    }
                    if (configureProvider) {
                        Text(stringResource(R.string.recognition_backup_disclosure), color = secondary, style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(value = tokenInput, onValueChange = { tokenInput = it.take(512) }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.recognition_audd_token)) })
                        if (providerError) Text(stringResource(R.string.recognition_provider_error), color = colors.error)
                        Button(onClick = {
                            scope.launch {
                                configuring = true
                                val success = withContext(Dispatchers.IO) { providerSettings?.save(tokenInput) == true }
                                configuring = false
                                providerError = !success
                                if (success) { backupEnabled = true; tokenInput = ""; configureProvider = false }
                            }
                        }, enabled = tokenInput.isNotBlank() && !configuring, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.recognition_enable_backup))
                        }
                        if (backupEnabled) TextButton(onClick = {
                            scope.launch {
                                val success = withContext(Dispatchers.IO) { providerSettings?.clear() == true }
                                providerError = !success
                                if (success) { backupEnabled = false; configureProvider = false }
                            }
                        }) { Text(stringResource(R.string.recognition_disable_backup)) }
                    }
                }
                if (confirmClear) AlertDialog(
                    onDismissRequest = { confirmClear = false },
                    title = { Text(stringResource(R.string.recognition_clear_confirm)) },
                    confirmButton = {
                        TextButton(onClick = { historyStore.clear(); history = emptyList(); confirmClear = false }) {
                            Text(stringResource(R.string.recognition_clear))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.recognition_cancel)) }
                    },
                )
                Text(stringResource(if (backupEnabled) R.string.recognition_privacy_backup else R.string.recognition_privacy),
                    style = MaterialTheme.typography.bodySmall, color = secondary, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun RecognitionSignal(
    listening: Boolean, busy: Boolean, levels: List<Float>, progress: Float, accent: Color, reduceMotion: Boolean,
    enabled: Boolean, actionLabel: String, onAction: () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val haptics = rememberHaptics()
    val nocturne = LocalNocturne.current
    // Precompute the polar positions once. The existing listening pulse only scales the ring.
    val sparks = remember(nocturne) {
        if (!nocturne) emptyList() else {
            val random = kotlin.random.Random(47)
            List(420) { index ->
                val angle = index * 2.0 * kotlin.math.PI / 420
                val radius = 1f + (random.nextFloat() - random.nextFloat()) * .18f
                Offset(kotlin.math.cos(angle).toFloat() * radius, kotlin.math.sin(angle).toFloat() * radius)
            }
        }
    }
    val scale = if (busy && !reduceMotion) {
        val pulse = rememberInfiniteTransition(label = "Listening pulse")
        val value by pulse.animateFloat(.84f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "Listening radius")
        value
    } else 1f
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(172.dp).clip(tokens.cardShape).clickable(enabled = enabled, role = Role.Button) {
            haptics.play(Haptic.Tap); onAction()
        }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(158.dp)) {
                val radius = size.minDimension * .42f
            if (nocturne) {
                val strength = if (listening && !reduceMotion) levels.lastOrNull()?.coerceIn(0f, 1f) ?: 0f else 0f
                val spread = radius * (scale + .045f * strength)
                drawCircle(Nocturne.champagne.copy(alpha = .08f), spread, style = Stroke(9.dp.toPx()))
                sparks.forEachIndexed { index, point ->
                    drawCircle(Nocturne.champagne.copy(alpha = .32f + .12f * (index % 6)),
                        (.45f + .22f * (index % 4)).dp.toPx(), center + point * spread)
                }
            } else {
                drawCircle(accent.copy(alpha = .09f), radius * scale)
                    drawCircle(accent.copy(alpha = .20f), radius * scale, style = Stroke(1.5.dp.toPx()))
                drawCircle(accent.copy(alpha = .28f), radius * .76f, style = Stroke(1.dp.toPx()))
            }
                if (listening) drawArc(accent, -90f, (progress.coerceIn(0f, 1f) * 360f).coerceAtLeast(2f),
                    useCenter = false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
            val keyShape = if (tokens.isBrutalist) tokens.cardShape else CircleShape
            Box(Modifier.size(86.dp).clip(keyShape).background(accent.copy(alpha = .16f)),
                contentAlignment = Alignment.Center) {
                Icon(if (busy) Icons.Rounded.Close else Icons.Rounded.Mic,
                    actionLabel, tint = accent, modifier = Modifier.size(42.dp))
            }
        }
        if (listening && levels.isNotEmpty()) Canvas(Modifier.fillMaxWidth().height(40.dp)) {
            val step = size.width / levels.size
            levels.forEachIndexed { i, value ->
                val half = (2.dp.toPx() + (size.height / 2f - 2.dp.toPx()) * value.coerceIn(0f, 1f))
                val x = (i + .5f) * step
                drawLine(accent.copy(alpha = .45f + .55f * (i + 1f) / levels.size),
                    Offset(x, center.y - half), Offset(x, center.y + half), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun MatchRow(
    title: String, subtitle: String, art: String?, accent: Color, onClick: () -> Unit, play: Boolean = false,
    onRemove: (() -> Unit)? = null,
) {
    val tokens = LocalDesignTokens.current
    Row(
        modifier = Modifier.fillMaxWidth().clip(tokens.fieldShape).background(accent.copy(alpha = .08f))
            .clickable(onClick = onClick).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(tokens.thumbnailShape).background(accent.copy(alpha = .12f)),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, null, tint = accent)
            AsyncImage(model = art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (play) Icon(Icons.Rounded.PlayArrow, stringResource(R.string.recognition_play), tint = accent)
        onRemove?.let { remove ->
            IconButton(onClick = remove) {
                Icon(Icons.Rounded.Close, stringResource(R.string.recognition_remove_match, title), tint = accent)
            }
        }
    }
}
