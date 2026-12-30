// LinkOutputs.kt

package moe.susil.sonora.ui.player.menu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import moe.susil.sonora.R
import moe.susil.sonora.link.phone.PairedDevice
import moe.susil.sonora.ui.screens.devices.DevicesLink
import moe.susil.sonora.ui.screens.devices.icon

// the paired devices around right now that this phone may steer, the ones the change playback sheet can move the song to
@Composable
internal fun rememberLinkOutputs(link: DevicesLink): List<PairedDevice> {
    val hostStarted by moe.susil.sonora.link.phone.PhoneLinkHost.instantiated.collectAsState()
    val host = remember(link, hostStarted) { link.hostOrNull } ?: return emptyList()
    val live by host.live.collectAsState()
    val devices by host.devices.collectAsState()
    return remember(live, devices) {
        host.liveDevices().mapNotNull { around -> devices.firstOrNull { it.id == around.id && it.remoteControl } }
    }
}

// one paired device as a place to play: picking it moves what plays here over there and this phone steers it, the one already steered shows as picked
@Composable
internal fun LinkOutputRow(link: DevicesLink, device: PairedDevice, steered: Boolean) {
    DeviceRow(
        label = device.name,
        detail = stringResource(if (steered) R.string.ps_device_link_playing_there else R.string.ps_device_link_play_there),
        icon = device.kind.icon,
        selected = steered,
        onClick = {
            if (!steered) {
                link.remote.start(device, handOver = true)
            }
        },
    )
}
