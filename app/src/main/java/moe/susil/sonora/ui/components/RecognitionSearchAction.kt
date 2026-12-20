package moe.susil.sonora.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import moe.susil.sonora.R
import moe.susil.sonora.data.recognition.RecognitionHistory
import moe.susil.sonora.data.recognition.RecognitionMatch
import moe.susil.sonora.data.recognition.RecognitionResult
import moe.susil.sonora.data.recognition.SongRecognizer

/** Android-only action. The shared search field remains platform-independent. */
@Composable
internal fun RecognitionSearchAction(
    profileKey: String,
    onSearch: (String) -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val hasMicrophone = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
    }
    if (!hasMicrophone) return
    var open by remember(profileKey) { mutableStateOf(false) }
    IconButton(
        onClick = {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
            open = true
        },
        modifier = Modifier.size(44.dp),
    ) {
        Icon(
            Icons.Rounded.Mic,
            contentDescription = stringResource(R.string.recognition_title),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (open) {
        RecognitionDialog(
            profileKey = profileKey,
            onDismiss = { open = false },
            onSearch = {
                open = false
                onSearch(it)
            },
        )
    }
}

private enum class RecognitionStage { READY, LISTENING, IDENTIFYING, FOUND, NO_MATCH, FAILED, RATE_LIMITED, PERMISSION_DENIED }

@Composable
private fun RecognitionDialog(
    profileKey: String,
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit,
) {
    val context = LocalContext.current
    val historyStore = remember(context, profileKey) { RecognitionHistory(context, profileKey) }
    var history by remember(historyStore) { mutableStateOf(historyStore.read()) }
    var stage by remember { mutableStateOf(RecognitionStage.READY) }
    var found by remember { mutableStateOf<RecognitionMatch?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var permissionPending by remember { mutableStateOf(false) }
    val busy = stage == RecognitionStage.LISTENING || stage == RecognitionStage.IDENTIFYING

    fun begin() {
        found = null
        stage = RecognitionStage.LISTENING
        attempt++
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionPending = false
        if (granted) begin() else stage = RecognitionStage.PERMISSION_DENIED
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val dismissLatest by rememberUpdatedState(onDismiss)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) dismissLatest()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // This effect belongs to the dialog. Close/back/navigation cancels both the
    // capture and the lookup; it is never a persistent or background listener.
    LaunchedEffect(attempt) {
        if (attempt == 0) return@LaunchedEffect
        when (val result = SongRecognizer.recognize { stage = RecognitionStage.IDENTIFYING }) {
            is RecognitionResult.Found -> {
                found = result.match
                history = historyStore.save(result.match)
                stage = RecognitionStage.FOUND
            }
            RecognitionResult.NoMatch -> stage = RecognitionStage.NO_MATCH
            RecognitionResult.Failed -> stage = RecognitionStage.FAILED
            RecognitionResult.RateLimited -> stage = RecognitionStage.RATE_LIMITED
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(62.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp,
                        )
                    }
                    Icon(
                        Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Text(
                    stringResource(R.string.recognition_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                val message = when (stage) {
                    RecognitionStage.READY -> R.string.recognition_intro
                    RecognitionStage.LISTENING -> R.string.recognition_listening
                    RecognitionStage.IDENTIFYING -> R.string.recognition_identifying
                    RecognitionStage.FOUND -> R.string.recognition_found
                    RecognitionStage.NO_MATCH -> R.string.recognition_no_match
                    RecognitionStage.FAILED -> R.string.recognition_failed
                    RecognitionStage.RATE_LIMITED -> R.string.recognition_rate_limited
                    RecognitionStage.PERMISSION_DENIED -> R.string.recognition_permission_denied
                }
                Text(
                    stringResource(message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                found?.let { match ->
                    RecognitionMatchRow(match, onClick = { onSearch(match.searchQuery) })
                    Button(
                        onClick = { onSearch(match.searchQuery) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.recognition_find)) }
                }

                if (!busy) {
                    val listen = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            begin()
                        } else {
                            permissionPending = true
                            permission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                    if (found == null) {
                        Button(
                            onClick = listen,
                            enabled = !permissionPending,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(
                                if (stage == RecognitionStage.READY || stage == RecognitionStage.PERMISSION_DENIED)
                                    R.string.recognition_start else R.string.recognition_retry,
                            ))
                        }
                    } else {
                        OutlinedButton(onClick = listen, enabled = !permissionPending, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.recognition_retry))
                        }
                    }
                    if (stage == RecognitionStage.PERMISSION_DENIED) {
                        TextButton(onClick = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + context.packageName),
                            )
                            runCatching { context.startActivity(intent) }
                        }) {
                            Text(stringResource(R.string.recognition_open_settings))
                        }
                    }
                    Text(
                        stringResource(R.string.recognition_privacy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.recognition_close))
                    }
                    if (history.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(stringResource(R.string.recognition_history), style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = {
                                historyStore.clear()
                                history = emptyList()
                            }) { Text(stringResource(R.string.recognition_clear)) }
                        }
                        history.filterNot { it.identity == found?.identity }.forEach { match ->
                            RecognitionMatchRow(match, onClick = { onSearch(match.searchQuery) })
                        }
                    }
                }
                if (busy) {
                    TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.recognition_cancel))
                    }
                }
            }
        }
    }
}

@Composable
private fun RecognitionMatchRow(match: RecognitionMatch, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null)
            if (match.artworkUrl != null) {
                AsyncImage(
                    model = match.artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(54.dp),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(match.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (match.artist.isNotBlank()) {
                Text(
                    match.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
