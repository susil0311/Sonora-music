package moe.susil.sonora.ui.screens

import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Person
import moe.susil.sonora.data.listentogether.NearbyEndpoint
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
import androidx.compose.ui.unit.sp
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NearbyPartyLanding(scope: CoroutineScope, onBusy: (Boolean) -> Unit = {}) {
    val context = LocalContext.current.applicationContext
    val colors = MaterialTheme.colorScheme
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
    val roomResources = androidx.compose.ui.platform.LocalContext.current.resources
    val scanFailed = stringResource(R.string.party_nearby_scan_failed)
    var name by remember { mutableStateOf(ListenTogether.nickname()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var codeOpen by remember { mutableStateOf(false) }
    var filterCode by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var invite by remember { mutableStateOf<NearbyEndpoint?>(null) }
    var help by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var manualCode by remember { mutableStateOf("") }
    val visibleRooms = rooms.distinctBy { it.code to it.name }
        .filter { filterCode.isBlank() || it.code == filterCode }

    fun join(endpoint: NearbyEndpoint) {
        if (busy) return
        if (name.isBlank()) { error = roomResources.getString(R.string.party_nearby_name_required); return }
        busy = true; onBusy(true); error = null; scanError = null
        scope.launch {
            try {
                ListenTogether.setNickname(name.trim())
                ListenTogether.joinNearby(endpoint, name.trim()).onFailure {
                    error = roomResources.getString(R.string.party_nearby_join_failed)
                }
            } finally { busy = false; onBusy(false) }
        }
    }
    fun createRoom() {
        if (busy || name.isBlank() || !networkReady) return
        busy = true; onBusy(true); error = null; scanError = null
        scope.launch {
            try {
                ListenTogether.setNickname(name.trim())
                ListenTogether.createNearby(name.trim()).onFailure {
                    error = roomResources.getString(R.string.party_nearby_create_failed)
                }
            } finally { busy = false; onBusy(false) }
        }
    }
    fun findCode(value: String) {
        val normalized = value.trim().uppercase()
        if (!normalized.matches(Regex("[A-F0-9]{6}"))) { scanError = roomResources.getString(R.string.party_nearby_code_error); return }
        code = normalized; filterCode = normalized; codeOpen = false; invite = null; scanError = null
        if (rooms.none { it.code == normalized }) generation++
    }
    fun loadInvite(payload: String) {
        // Accept old address-bearing QR invitations as well as plain room
        // codes and Sonora's friendly share text. Never display a raw endpoint.
        val parsed = NearbyInvite.parse(payload)
        if (parsed != null) {
            invite = parsed; filterCode = ""; scanError = null; return
        }
        val raw = payload.trim()
        val shared = Regex("(?i)Sonora nearby room ([A-F0-9]{6})").find(raw)?.groupValues?.get(1)
        val candidate = shared ?: raw.takeIf { it.matches(Regex("(?i)[A-F0-9]{6}")) }
        if (candidate != null) findCode(candidate) else scanError = scanFailed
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
        val heroShape = RoundedCornerShape(MidnightTokens.sheetRadius)
        Column(Modifier.fillMaxWidth().clip(heroShape).background(Brush.verticalGradient(listOf(
            lerp(colors.surfaceContainerHigh, colors.primary, .16f), colors.surfaceContainer)))
            .border(1.dp, colors.outlineVariant.copy(alpha = .5f), heroShape).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(54.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Wifi, null, Modifier.size(27.dp), tint = colors.onPrimaryContainer)
                }
                Spacer(Modifier.weight(1f))
                Surface(shape = CircleShape, color = colors.surface) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(if (networkReady) colors.primary else colors.error, CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Text(if (networkReady) stringResource(R.string.party_nearby_network_ready) else stringResource(R.string.party_nearby_network_required),
                            style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                    }
                }
            }
            Text(stringResource(R.string.party_nearby_title), style = MaterialTheme.typography.headlineMedium,
                color = colors.onSurface, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.party_nearby_instructions),
                style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            Text(stringResource(R.string.party_nearby_account_note), style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant)
        }
        OutlinedTextField(value = name, onValueChange = { name = it.take(80); error = null },
            leadingIcon = { Icon(Icons.Rounded.Person, null) }, label = { Text(stringResource(R.string.party_nearby_name)) }, singleLine = true,
            enabled = !busy, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(MidnightTokens.chromeRadius))
        Button(onClick = { createRoom() }, enabled = !busy && networkReady && name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(MidnightTokens.chromeRadius)) {
            Icon(Icons.Rounded.GroupAdd, null, Modifier.size(21.dp))
            Spacer(Modifier.width(9.dp))
            Text(stringResource(R.string.party_nearby_create), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { codeOpen = true }, enabled = !busy, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                shape = RoundedCornerShape(MidnightTokens.fieldRadius)) { Icon(Icons.Rounded.Search, null, Modifier.size(19.dp)); Spacer(Modifier.width(7.dp)); Text(stringResource(R.string.party_nearby_code_label)) }
            OutlinedButton(onClick = { runCatching { scan.launch(null) }.onFailure { scanError = scanFailed } },
                enabled = !busy, modifier = Modifier.weight(1f).heightIn(min = 52.dp), shape = RoundedCornerShape(MidnightTokens.fieldRadius)) {
                Icon(Icons.Rounded.QrCodeScanner, null, Modifier.size(19.dp)); Spacer(Modifier.width(7.dp)); Text(stringResource(R.string.party_nearby_scan))
            }
        }
        TextButton(onClick = { loadInvite(clipboard.getText()?.text.orEmpty()) }, enabled = !busy,
            modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Icon(Icons.Rounded.ContentPaste, null, Modifier.size(17.dp)); Spacer(Modifier.width(7.dp)); Text(stringResource(R.string.party_nearby_paste))
        }
        invite?.let { endpoint ->
            Surface(shape = RoundedCornerShape(MidnightTokens.cardRadius), color = colors.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.party_nearby_invite_ready), style = MaterialTheme.typography.titleMedium, color = colors.onPrimaryContainer)
                    Text(stringResource(R.string.party_nearby_compare_room, endpoint.code),
                        color = colors.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { join(endpoint) }, enabled = !busy && name.isNotBlank(), modifier = Modifier.weight(1f)) { Text(stringResource(R.string.party_nearby_manual_join)) }
                        TextButton(onClick = { invite = null }) { Text(stringResource(R.string.cancel), color = colors.onPrimaryContainer) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (filterCode.isBlank()) stringResource(R.string.party_nearby_rooms) else stringResource(R.string.party_nearby_searching_code, filterCode),
                    style = MaterialTheme.typography.titleLarge, color = colors.onSurface, fontWeight = FontWeight.SemiBold)
                Text(if (filterCode.isBlank()) stringResource(R.string.party_nearby_on_network) else stringResource(R.string.party_nearby_keep_open),
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
            IconButton(onClick = { generation++ }, enabled = !busy && networkReady) {
                Icon(Icons.Rounded.Refresh, stringResource(R.string.party_nearby_refresh_rooms),
                    tint = if (!busy && networkReady) colors.onSurface else colors.onSurfaceVariant)
            }
            if (filterCode.isNotBlank()) IconButton(onClick = { filterCode = ""; code = "" }) {
                Icon(Icons.Rounded.Close, stringResource(R.string.party_nearby_show_all), tint = colors.onSurface)
            }
        }
        if (visibleRooms.isEmpty()) Surface(shape = RoundedCornerShape(MidnightTokens.cardRadius), color = colors.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (networkReady && !rememberMixtapeReduceMotion()) CircularProgressIndicator(Modifier.size(23.dp), strokeWidth = 2.dp)
                else Icon(Icons.Rounded.Wifi, null, tint = colors.onSurfaceVariant)
                Text(if (!networkReady) stringResource(R.string.party_nearby_connect_network) else if (filterCode.isBlank()) stringResource(R.string.party_nearby_searching) else stringResource(R.string.party_nearby_searching_room),
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Text(
                    if (!networkReady) stringResource(R.string.party_nearby_network_help)
                    else stringResource(R.string.party_nearby_scan_help),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
                if (!networkReady) TextButton(onClick = {
                    runCatching {
                        context.startActivity(Intent(AndroidSettings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.onFailure { help = true }
                }) { Text(stringResource(R.string.party_nearby_wifi_settings)) }
            }
        }
        visibleRooms.forEach { room ->
            Surface(onClick = { join(room) }, enabled = !busy && name.isNotBlank(), modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(MidnightTokens.cardRadius), color = colors.surfaceContainerHigh) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(46.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                        Text(room.name.trim().take(1).uppercase().ifBlank { "♪" }, color = colors.onPrimaryContainer,
                            style = MaterialTheme.typography.titleLarge)
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(if (room.name.isBlank()) stringResource(R.string.party_nearby_room_label) else room.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.party_nearby_room_number, room.code), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Text(stringResource(R.string.listen_together_join_action), style = MaterialTheme.typography.labelLarge, color = colors.primary)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.ArrowForward, null, Modifier.size(18.dp), tint = colors.primary)
                }
            }
        }
        if (busy) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(stringResource(R.string.party_nearby_preparing))
        }
        scanError?.let { Text(it, color = colors.error) }
        error?.let { Text(it, color = colors.error) }
        TextButton(onClick = { help = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.party_nearby_help))
        }
        NearbyHistoryPanel()
    }
    if (codeOpen) AlertDialog(onDismissRequest = { codeOpen = false },
        title = { Text(stringResource(R.string.party_nearby_join_code)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.party_nearby_code_hint))
            OutlinedTextField(value = code, onValueChange = { code = it.uppercase().filter { c -> c in 'A'..'F' || c in '0'..'9' }.take(6) },
                singleLine = true, label = { Text(stringResource(R.string.party_nearby_code_label)) }, modifier = Modifier.fillMaxWidth())
        } },
        confirmButton = { Button(enabled = code.length == 6, onClick = { findCode(code) }) { Text(stringResource(R.string.party_nearby_find_room)) } },
        dismissButton = { TextButton(onClick = { codeOpen = false }) { Text(stringResource(R.string.cancel)) } })
    if (help) PartySheetFrame(onDismissRequest = { help = false; advanced = false },
        title = { Text(stringResource(R.string.party_nearby_help)) }, confirmButton = { TextButton(onClick = { help = false; advanced = false }) { Text(stringResource(R.string.done)) } },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.party_nearby_steps))
            diagnostic?.let {
                Text(stringResource(R.string.party_nearby_discovery_failed),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (NearbyBluetooth.permissions().isNotEmpty() && !NearbyBluetooth.allowed(context)) {
                OutlinedButton(onClick = { bluetoothPermission.launch(NearbyBluetooth.permissions()) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Bluetooth, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.party_nearby_enable_bluetooth))
                }
            }
            TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) stringResource(R.string.party_nearby_hide_advanced) else stringResource(R.string.party_nearby_advanced)) }
            if (advanced) {
                Text(stringResource(R.string.party_nearby_manual_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = manualCode, onValueChange = { manualCode = it.uppercase().filter { c -> c in 'A'..'F' || c in '0'..'9' }.take(6) },
                    label = { Text(stringResource(R.string.party_nearby_code_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it.take(40) }, label = { Text(stringResource(R.string.party_nearby_address)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                val invalidAddress = stringResource(R.string.party_nearby_invalid_address)
                Button(enabled = !busy && name.isNotBlank() && manualCode.length == 6 && address.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(), onClick = {
                        val endpoint = manualNearbyEndpoint(manualCode, address)
                        if (endpoint == null) scanError = invalidAddress
                        else { help = false; advanced = false; join(endpoint) }
                    }) { Text(stringResource(R.string.party_nearby_connect)) }
                scanError?.let { Text(it, color = colors.error) }
            }
        } })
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
                        Surface(shape = RoundedCornerShape(MidnightTokens.chromeRadius), color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()) {
                            Text(request.code, Modifier.padding(20.dp), textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer, letterSpacing = 4.sp)
                        }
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
internal fun NearbyInviteSheet(state: ListenTogether.State, send: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme
    val code = state.code.orEmpty()
    val addresses by produceState(ListenTogether.nearbyInvites(), state.code, state.connection) {
        while (true) {
            value = ListenTogether.nearbyInvites()
            delay(3000)
        }
    }
    var selected by remember(addresses) { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.party_nearby_invite_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.party_nearby_invite_hint),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        Surface(shape = RoundedCornerShape(MidnightTokens.cardRadius), color = colors.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.party_nearby_code_label), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Text(code, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp)
                TextButton(onClick = { clipboard.setText(AnnotatedString(code)) }) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(7.dp)); Text(stringResource(R.string.copy_code))
                }
                if (addresses.isNotEmpty()) {
                    Surface(shape = RoundedCornerShape(MidnightTokens.artworkRadius), color = androidx.compose.ui.graphics.Color(0xFFFCFAF7)) {
                        Box(Modifier.padding(12.dp)) { QrCode(content = addresses[selected.coerceIn(addresses.indices)], size = 172.dp) }
                    }
                    Text(stringResource(R.string.party_nearby_scan_path), style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                    if (addresses.size > 1) TextButton(onClick = { selected = (selected + 1) % addresses.size }) {
                        Text(stringResource(R.string.party_nearby_qr_retry))
                    }
                } else Text(stringResource(R.string.party_nearby_share_hint),
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Button(onClick = send, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(MidnightTokens.chromeRadius)) {
            Icon(Icons.Rounded.Share, null); Spacer(Modifier.width(9.dp)); Text(stringResource(R.string.party_nearby_share_invite))
        }
        Text(stringResource(R.string.party_nearby_compare_hint), style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
    }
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

