package moe.susil.sonora.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import moe.susil.sonora.R
import moe.susil.sonora.data.listentogether.ListenTogether
import moe.susil.sonora.data.listentogether.NearbyDiscovery
import moe.susil.sonora.data.listentogether.NearbyBluetooth
import moe.susil.sonora.data.listentogether.NearbyInvite
import moe.susil.sonora.data.listentogether.hasNearbyNetwork
import moe.susil.sonora.ui.components.QrCode
import moe.susil.sonora.data.listentogether.manualNearbyEndpoint
import moe.susil.sonora.ui.theme.MidnightTokens

@Composable
internal fun NearbyPartyLanding(scope: CoroutineScope) {
    val context = LocalContext.current.applicationContext
    var generation by remember { mutableIntStateOf(0) }
    val discovery = remember(context, generation) { NearbyDiscovery(context) }
    DisposableEffect(discovery) { discovery.start(); onDispose { discovery.close() } }
    val rooms by discovery.rooms.collectAsStateWithLifecycle()
    val diagnostic by discovery.diagnostic.collectAsStateWithLifecycle()
    val networkReady by produceState(false) {
        while (true) { value = withContext(Dispatchers.IO) { hasNearbyNetwork() }; delay(3000) }
    }
    val clipboard = LocalClipboardManager.current
    val bluetoothPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { generation++ }
    var scanError by remember { mutableStateOf<String?>(null) }
    val scanFailed = stringResource(R.string.party_nearby_scan_failed)

    var name by remember { mutableStateOf(ListenTogether.nickname()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    fun loadInvite(payload: String) {
        val result = NearbyInvite.parse(payload)
        if (result == null) { scanError = scanFailed; return }
        code = result.code
        address = "${result.address.hostAddress}:${result.port}"
        manual = true; scanError = null
    }
    val scan = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) scope.launch {
            val raw = withContext(Dispatchers.Default) {
                runCatching {
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels)))).text
                }.getOrNull()
            }
            if (raw == null) scanError = scanFailed else loadInvite(raw)
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(MidnightTokens.cardRadius), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(36.dp))
                Text(stringResource(R.string.party_nearby_hero), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.party_nearby_description), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(if (networkReady) R.string.party_nearby_network_ready else R.string.party_nearby_network_missing),
                    color = if (networkReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
        OutlinedTextField(value = name, onValueChange = { name = it.take(80) },
            label = { Text(stringResource(R.string.party_nearby_name)) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(MidnightTokens.chromeRadius))
        Button(onClick = {
            busy = true; error = null
            scope.launch {
                try { ListenTogether.createNearby(name).onFailure { error = it.message } }
                finally { busy = false }
            }
        }, enabled = !busy && name.isNotBlank(), modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(MidnightTokens.chromeRadius)) {
            Text(stringResource(R.string.party_nearby_create))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.party_nearby_rooms), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { generation++ }, enabled = !busy) { Text(stringResource(R.string.party_nearby_refresh)) }
        }
        if (rooms.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (networkReady && !rememberMixtapeReduceMotion()) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.party_nearby_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        rooms.forEach { room ->
            Surface(onClick = {
                busy = true; error = null
                scope.launch {
                    try { ListenTogether.joinNearby(room, name).onFailure { error = it.message } }
                    finally { busy = false }
                }
            }, enabled = !busy && name.isNotBlank(), modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(MidnightTokens.cardRadius), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(room.name.ifBlank { stringResource(R.string.party_nearby_title) }, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.party_nearby_room_code, room.code),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        diagnostic?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (NearbyBluetooth.permissions().isNotEmpty() && !NearbyBluetooth.allowed(context)) {
            OutlinedButton(onClick = { bluetoothPermission.launch(NearbyBluetooth.permissions()) },
                modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.party_nearby_enable_bluetooth)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                runCatching { scan.launch(null) }.onFailure { scanError = scanFailed }
            }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.party_nearby_scan)) }
            OutlinedButton(onClick = { loadInvite(clipboard.getText()?.text.orEmpty()) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.party_nearby_paste))
            }
        }
        scanError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = { manual = !manual }) { Text(stringResource(R.string.party_nearby_manual)) }
        if (manual) {
            OutlinedTextField(value = code, onValueChange = { code = it.uppercase().take(6) },
                singleLine = true, label = { Text(stringResource(R.string.party_nearby_code_label)) },
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = address, onValueChange = { address = it.take(40) },
                singleLine = true, label = { Text(stringResource(R.string.party_nearby_address)) },
                modifier = Modifier.fillMaxWidth())
            val invalidAddress = stringResource(R.string.party_nearby_invalid_address)
            OutlinedButton(onClick = {
                val endpoint = manualNearbyEndpoint(code, address)
                if (endpoint == null) error = invalidAddress
                else {
                    busy = true; error = null
                    scope.launch {
                        try { ListenTogether.joinNearby(endpoint, name).onFailure { error = it.message } }
                        finally { busy = false }
                    }
                }
            }, enabled = !busy && name.isNotBlank() && code.length == 6 && address.isNotBlank(),
                modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.party_nearby_manual_join)) }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text(stringResource(R.string.party_nearby_audio_note), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        NearbyHistoryPanel()
    }
}

@Composable
internal fun NearbyApprovalDialog() {
    val approval by ListenTogether.nearbyApproval.collectAsStateWithLifecycle()
    approval?.let { request ->
        AlertDialog(
            onDismissRequest = { request.decision.complete(false) },
            title = { Text(stringResource(if (request.migration) R.string.party_nearby_handoff_accept else if (request.host) R.string.party_nearby_approve else R.string.party_nearby_confirm)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (request.migration) Text(stringResource(R.string.party_nearby_handoff_prompt, request.name))
                    else {
                        Text(stringResource(R.string.party_nearby_pair_help, request.name))
                        Text(request.code, style = MaterialTheme.typography.headlineLarge)
                        Text(stringResource(R.string.party_nearby_pair_warning), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = { Button(onClick = { request.decision.complete(true) }) { Text(stringResource(if (request.migration) R.string.party_nearby_handoff_accept else R.string.party_nearby_match)) } },
            dismissButton = { TextButton(onClick = { request.decision.complete(false) }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}

@Composable
internal fun NearbyInvitePanel(state: ListenTogether.State, send: () -> Unit) {
    if (state.you?.isHost != true) return
    val clipboard = LocalClipboardManager.current
    var open by remember(state.code) { mutableStateOf(false) }
    val addresses = remember(open, state.code, state.connection) { ListenTogether.nearbyInvites() }
    if (addresses.isEmpty()) return
    var selected by remember(addresses) { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.party_nearby_show_qr))
        }
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.party_nearby_show_qr)) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                QrCode(content = addresses[selected], size = 180.dp)
                Text(stringResource(R.string.party_nearby_qr_help))
                if (addresses.size > 1) addresses.forEachIndexed { index, link ->
                    TextButton(onClick = { selected = index }) {
                        Text((if (index == selected) "✓ " else "") + android.net.Uri.parse(link).getQueryParameter("address").orEmpty())
                    }
                }
                TextButton(onClick = { clipboard.setText(AnnotatedString(addresses[selected])) }) {
                    Text(stringResource(R.string.party_nearby_copy_invite))
                }
            }
        },
        confirmButton = { Button(onClick = send) { Text(stringResource(R.string.listen_together_invite_friends)) } },
        dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@Composable
internal fun NearbyAudioPanel(state: ListenTogether.State, scope: CoroutineScope) {
    if (!state.local || state.you?.isHost != true) return
    var working by remember(state.code) { mutableStateOf(false) }
    var error by remember(state.code) { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            working = true; error = null
            scope.launch {
                try { ListenTogether.shareNearbyAudio(uri).onFailure { error = it.message } }
                finally { working = false }
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(enabled = state.canSyncPlayback && !working, onClick = { confirm = true },
            modifier = Modifier.fillMaxWidth()) {
            if (working) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(stringResource(if (working) R.string.party_nearby_audio_preparing else R.string.party_nearby_share_audio))
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.party_nearby_share_audio)) },
        text = { Text(stringResource(R.string.party_nearby_share_audio_help)) },
        confirmButton = { Button(onClick = { confirm = false; pick.launch(arrayOf("audio/*")) }) {
            Text(stringResource(R.string.party_nearby_choose_audio))
        } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(android.R.string.cancel)) } })
}

@Composable
internal fun NearbyHandoffPanel(state: ListenTogether.State, scope: CoroutineScope) {
    if (!state.local || state.you?.isHost != true) return
    val candidates = state.members.filter { !it.isHost && it.connected }
    if (candidates.isEmpty()) return
    var open by remember(state.code) { mutableStateOf(false) }
    var working by remember(state.code) { mutableStateOf(false) }
    var error by remember(state.code) { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
        OutlinedButton(onClick = { open = true }, enabled = !working && state.canSyncPlayback, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (working) R.string.party_nearby_handoff_pending else R.string.party_nearby_handoff))
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    if (open) AlertDialog(onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.party_nearby_handoff)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.party_nearby_handoff_help))
            candidates.forEach { member ->
                OutlinedButton(onClick = {
                    open = false; working = true; error = null
                    scope.launch {
                        try { ListenTogether.transferNearbyHost(member.memberId).onFailure { error = it.message } }
                        finally { working = false }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(member.displayName) }
            }
        } },
        confirmButton = {}, dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(android.R.string.cancel)) } })
}

@Composable
private fun NearbyHistoryPanel() {
    val history by ListenTogether.nearbyHistory.collectAsStateWithLifecycle()
    if (history.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    TextButton(onClick = { expanded = !expanded }) { Text(stringResource(R.string.party_nearby_history)) }
    if (expanded) {
        history.forEach { entry ->
            Surface(shape = RoundedCornerShape(MidnightTokens.cardRadius), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(android.text.format.DateFormat.getMediumDateFormat(LocalContext.current).format(java.util.Date(entry.endedAtMs)),
                        style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.party_nearby_history_summary, entry.plays, entry.listeners, entry.elapsedMs / 60000),
                        style = MaterialTheme.typography.bodySmall)
                    entry.favourite?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
        TextButton(onClick = { clear = true }) { Text(stringResource(R.string.party_nearby_history_clear)) }
    }
    if (clear) AlertDialog(onDismissRequest = { clear = false },
        title = { Text(stringResource(R.string.party_nearby_history_clear)) },
        text = { Text(stringResource(R.string.party_nearby_history_clear_help)) },
        confirmButton = { Button(onClick = { ListenTogether.clearNearbyHistory(); clear = false }) {
            Text(stringResource(R.string.party_nearby_history_clear)) } },
        dismissButton = { TextButton(onClick = { clear = false }) { Text(stringResource(android.R.string.cancel)) } })
}

@Composable
internal fun NearbyDedicationPanel(state: ListenTogether.State) {
    if (!state.local || state.playback.track == null || !state.canMessage) return
    val people = state.members.filter { it.connected && it.memberId != state.you?.memberId }
    if (people.isEmpty()) return
    var open by remember(state.code) { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.party_nearby_dedicate))
    }
    if (open) AlertDialog(onDismissRequest = { open = false }, title = { Text(stringResource(R.string.party_nearby_dedicate)) },
        text = { Column { people.forEach { person ->
            TextButton(onClick = { ListenTogether.dedicateNearby(person.memberId); open = false }, modifier = Modifier.fillMaxWidth()) {
                Text(person.displayName)
            }
        } } }, confirmButton = {}, dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(android.R.string.cancel)) } })
}
