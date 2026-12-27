package moe.susil.sonora.ui.onboarding

import androidx.compose.material.icons.rounded.Person
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import moe.susil.sonora.R
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.stats.Backup
import moe.susil.sonora.ui.theme.LocalDesignTokens

internal fun slowSetupFrames(samples: Int, slow: Int) =
    samples >= 24 && slow * 4 >= samples

/** Observe existing welcome animation frames only. Ignore warm-up and long interruptions. */
@Composable
internal fun rememberBlurAdvice(active: Boolean): Boolean {
    var suggest by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (!active || suggest) return@LaunchedEffect
        kotlinx.coroutines.delay(450)
        var last = withFrameNanos { it }
        val start = last
        var count = 0
        var slow = 0
        while (last - start < 1_500_000_000L && count < 90) {
            val now = withFrameNanos { it }
            val delta = now - last
            last = now
            if (delta in 1L..120_000_000L) {
                count++
                if (delta >= 30_000_000L) slow++
            }
            if (slowSetupFrames(count, slow)) {
                suggest = true
                break
            }
        }
    }
    return suggest
}

@Composable
internal fun rememberSetupPortrait(): MutableState<String?> {
    val context = LocalContext.current
    return remember(context) {
        mutableStateOf(context.getSharedPreferences("setup_card", Context.MODE_PRIVATE).getString("photo", null))
    }
}

@Composable
internal fun SetupPortraitImage(uri: String?) {
    if (uri != null) AsyncImage(
        model = Uri.parse(uri), contentDescription = stringResource(R.string.card_picture),
        contentScale = ContentScale.Crop, modifier = Modifier.size(76.dp).clip(CircleShape),
    )
}

@Composable
internal fun SetupTransfer(suggestBlur: Boolean, onImport: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var expanded by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableIntStateOf(0) }
    val lessBlur by AppSettings.reduceDynamicBlur.collectAsState()
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            busy = true
            scope.launch {
                try {
                    status = if (Backup.importFrom(context, uri).isSuccess) R.string.setup_restored
                        else R.string.setup_restore_failed
                } finally {
                    busy = false
                }
            }
        }
    }
    if (busy) AlertDialog(
        onDismissRequest = {}, confirmButton = {},
        title = { Text(stringResource(R.string.setup_restoring)) },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
    )
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.setup_restore)) },
        text = { Text(stringResource(R.string.setup_replace)) },
        confirmButton = { TextButton(onClick = {
            confirm = false
            restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        }) { Text(stringResource(R.string.setup_choose_file)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(android.R.string.cancel)) } },
    )
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (suggestBlur && !lessBlur) {
            Text(stringResource(R.string.setup_frame_hint), style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { AppSettings.setReduceDynamicBlur(true) }) {
                Text(stringResource(R.string.setup_less_blur))
            }
        }
        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(if (expanded) R.string.setup_collapse else R.string.setup_transfer))
        }
        if (expanded) {
            OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.setup_restore))
            }
            OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.setup_playlist))
            }
        }
        if (status != 0) Text(stringResource(status), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun SwipePractice(close: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.setup_practice)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(when (step) {
                    0 -> R.string.setup_swipe_next
                    1 -> R.string.setup_swipe_back
                    else -> R.string.setup_swipe_complete
                }))
                Surface(
                    shape = LocalDesignTokens.current.cardShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().pointerInput(step) {
                        var travel = 0f
                        val threshold = 72.dp.toPx()
                        detectHorizontalDragGestures(
                            onDragStart = { travel = 0f },
                            onDragEnd = {
                                if (step == 0 && travel <= -threshold) step = 1
                                else if (step == 1 && travel >= threshold) step = 2
                            },
                        ) { change, dx -> change.consume(); travel += dx }
                    },
                ) {
                    Box(Modifier.height(132.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.setup_demo_track, if (step == 1) 2 else 1),
                            style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) {
            Text(stringResource(if (step == 2) R.string.done else R.string.taste_skip))
        } },
    )
}

@Composable
internal fun SetupPhotoButton(photo: MutableState<String?>, enabled: Boolean) {
    val context = LocalContext.current
    var status by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    fun setPhoto(next: Uri?) {
        val old = photo.value
        if (next?.toString() == old) return
        val flag = Intent.FLAG_GRANT_READ_URI_PERMISSION
        if (next != null && (next.scheme != "content" || runCatching {
                context.contentResolver.takePersistableUriPermission(next, flag)
            }.isFailure)) {
            status = R.string.card_picture_error
            return
        }
        photo.value = next?.toString()
        context.getSharedPreferences("setup_card", Context.MODE_PRIVATE)
            .edit().putString("photo", photo.value).apply()
        if (old != null) runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(old), flag)
        }
        status = 0
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) setPhoto(uri)
    }
    val label = stringResource(if (photo.value == null) R.string.card_picture else R.string.card_change)
    FilledIconButton(enabled = enabled, onClick = {
        if (photo.value == null) picker.launch(arrayOf("image/*")) else menu = true
    }) {
        Icon(androidx.compose.material.icons.Icons.Rounded.Person, label)
    }
    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        DropdownMenuItem(text = { Text(label) }, onClick = {
            menu = false
            picker.launch(arrayOf("image/*"))
        })
        DropdownMenuItem(text = { Text(stringResource(R.string.card_remove)) }, onClick = {
            menu = false
            setPhoto(null)
        })
    }
    if (status != 0) AlertDialog(onDismissRequest = { status = 0 },
        text = { Text(stringResource(status)) },
        confirmButton = { TextButton(onClick = { status = 0 }) { Text(stringResource(R.string.done)) } })
}
