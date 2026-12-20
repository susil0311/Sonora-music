package moe.susil.sonora.ui.screens

import androidx.compose.foundation.layout.*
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
import moe.susil.sonora.data.listentogether.manualNearbyEndpoint
import moe.susil.sonora.ui.theme.MidnightTokens

@Composable
internal fun NearbyPartyLanding(scope: CoroutineScope) {
    val context = LocalContext.current.applicationContext
    var generation by remember { mutableIntStateOf(0) }
    val discovery = remember(context, generation) { NearbyDiscovery(context) }
    DisposableEffect(discovery) { onDispose { discovery.close() } }
    val rooms by discovery.rooms.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf(ListenTogether.nickname()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.party_nearby_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.party_nearby_description), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            Text(stringResource(R.string.party_nearby_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    }
}

@Composable
internal fun NearbyApprovalDialog() {
    val approval by ListenTogether.nearbyApproval.collectAsStateWithLifecycle()
    approval?.let { request ->
        AlertDialog(
            onDismissRequest = { request.decision.complete(false) },
            title = { Text(stringResource(if (request.host) R.string.party_nearby_approve else R.string.party_nearby_confirm)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.party_nearby_pair_help, request.name))
                    Text(request.code, style = MaterialTheme.typography.headlineLarge)
                    Text(stringResource(R.string.party_nearby_pair_warning), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { Button(onClick = { request.decision.complete(true) }) { Text(stringResource(R.string.party_nearby_match)) } },
            dismissButton = { TextButton(onClick = { request.decision.complete(false) }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}
