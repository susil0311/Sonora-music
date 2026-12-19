package moe.susil.sonora.ui.rooms

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.R
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.TopPickMood
import moe.susil.sonora.playback.audio.bitperfect.BitPerfectOutput
import kotlin.math.roundToInt

internal enum class SonoraRoom(
    @StringRes val title: Int,
    @StringRes val description: Int,
    @StringRes val ambience: Int,
    @RawRes val sound: Int,
    val mood: TopPickMood,
    val colors: List<Color>,
) {
    RAIN(R.string.room_rain, R.string.room_rain_desc, R.string.room_rain_sound, R.raw.room_rain, TopPickMood.RELAX,
        listOf(Color(0xFF101D2D), Color(0xFF344B62), Color(0xFF99C1D2))),
    FOCUS(R.string.room_focus, R.string.room_focus_desc, R.string.room_focus_sound, R.raw.room_focus, TopPickMood.FOCUS,
        listOf(Color(0xFF152329), Color(0xFF31524F), Color(0xFFA1D5B9))),
    OCEAN(R.string.room_ocean, R.string.room_ocean_desc, R.string.room_ocean_sound, R.raw.room_ocean, TopPickMood.WELLBEING,
        listOf(Color(0xFF102837), Color(0xFF235B70), Color(0xFF8AC8C7))),
    FIRE(R.string.room_fire, R.string.room_fire_desc, R.string.room_fire_sound, R.raw.room_fire, TopPickMood.EVENING,
        listOf(Color(0xFF2A181C), Color(0xFF784131), Color(0xFFE5AD75))),
}

@Composable
internal fun RoomsHomeEntry(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .clickable(role = Role.Button, onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(SonoraRoom.RAIN.colors)),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Waves, null, tint = Color.White)
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.sonora_rooms), fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.rooms_home_subtitle), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SonoraRoomsPage(
    contentPadding: PaddingValues,
    visible: Boolean,
    song: Song?,
    musicPlaying: Boolean,
    inParty: Boolean,
    canStartMix: Boolean,
    onPlayMood: (TopPickMood, String) -> Unit,
) {
    var room by rememberSaveable { mutableStateOf(SonoraRoom.RAIN) }
    var enabled by rememberSaveable { mutableStateOf(false) }
    var volume by rememberSaveable { mutableStateOf(0.16f) }
    var failed by rememberSaveable { mutableStateOf(false) }
    val exclusiveReady by BitPerfectOutput.ready.collectAsStateWithLifecycle()
    val exclusiveStatus by BitPerfectOutput.status.collectAsStateWithLifecycle()
    val exclusiveOutput = exclusiveReady || exclusiveStatus.active
    val active = shouldPlayRoomAmbience(enabled, visible, musicPlaying, exclusiveOutput, inParty, volume) && !failed
    RoomAmbienceEffect(room.sound, active, volume) { failed = true }
    val title = stringResource(room.title)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(contentPadding).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(28.dp))) {
            RoomScene(room)
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
                .padding(20.dp)) {
                Text(title, style = MaterialTheme.typography.headlineLarge, color = Color.White, fontWeight = FontWeight.Bold)
                Text(stringResource(room.description), color = Color.White.copy(alpha = 0.86f),
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SonoraRoom.entries.forEach { item ->
                val chosen = room == item
                Column(
                    Modifier.width(116.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (chosen) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .semantics { selected = chosen }
                        .clickable(role = Role.Button) { room = item; failed = false }
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.fillMaxWidth().height(65.dp).clip(RoundedCornerShape(10.dp))) { RoomScene(item) }
                    Text(stringResource(item.title), style = MaterialTheme.typography.labelMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)).padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.rooms_ambience), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(room.ambience), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it; failed = false },
                    enabled = !exclusiveOutput && !inParty)
            }
            if (enabled) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.rooms_volume), modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium)
                    Text(stringResource(R.string.rooms_percent, (volume * 100).roundToInt()),
                        style = MaterialTheme.typography.labelMedium)
                }
                Slider(value = roomVolume(volume), onValueChange = { volume = it },
                    valueRange = 0f..MAX_ROOM_VOLUME, enabled = !exclusiveOutput && !inParty)
            }
            val status = when {
                exclusiveOutput -> R.string.rooms_exclusive
                inParty -> R.string.rooms_party
                failed -> R.string.rooms_audio_failed
                enabled && active -> R.string.rooms_audio_active
                enabled && musicPlaying && volume <= 0f -> R.string.rooms_muted
                enabled -> R.string.rooms_waiting
                else -> R.string.rooms_audio_hint
            }
            Text(stringResource(status), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.rooms_music), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(song?.let { "${it.title} · ${it.artist}" } ?: stringResource(R.string.rooms_nothing_playing),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Button(onClick = { onPlayMood(room.mood, title) }, enabled = canStartMix && !inParty,
                modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.rooms_start_mix))
            }
            Text(stringResource(R.string.rooms_mix_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** Original, static scenic artwork: no remote images, animation clock or video decoder. */
@Composable
private fun RoomScene(room: SonoraRoom) {
    Canvas(Modifier.fillMaxSize().background(Brush.verticalGradient(room.colors))) {
        val w = size.width
        val h = size.height
        val light = room.colors.last()
        when (room) {
            SonoraRoom.RAIN -> {
                drawCircle(light.copy(alpha = 0.22f), w * 0.15f, Offset(w * 0.74f, h * 0.21f))
                repeat(42) { i ->
                    val x = ((i * 73) % 101) / 101f * w
                    val y = ((i * 37) % 107) / 107f * h
                    drawLine(light.copy(alpha = 0.22f + (i % 3) * 0.07f), Offset(x, y),
                        Offset(x - w * 0.014f, y + h * 0.09f), strokeWidth = 1.4.dp.toPx())
                }
                // Window mullions, with the landscape showing through.
                drawLine(Color(0xFF15202B), Offset(w * 0.48f, 0f), Offset(w * 0.48f, h), w * 0.026f)
                drawLine(Color(0xFF15202B), Offset(0f, h * 0.62f), Offset(w, h * 0.62f), h * 0.025f)
            }
            SonoraRoom.FOCUS -> {
                repeat(6) { i ->
                    drawCircle(light.copy(alpha = 0.035f + i * 0.015f), w * (0.52f - i * 0.07f),
                        Offset(w * 0.6f, h * 0.32f))
                }
                drawLine(light.copy(alpha = 0.35f), Offset(w * 0.18f, h * 0.58f), Offset(w * 0.82f, h * 0.58f), 1.dp.toPx())
            }
            SonoraRoom.OCEAN -> {
                drawCircle(light.copy(alpha = 0.85f), w * 0.10f, Offset(w * 0.74f, h * 0.25f))
                repeat(4) { i ->
                    val y = h * (0.42f + i * 0.12f)
                    val wave = Path().apply {
                        moveTo(0f, y)
                        cubicTo(w * 0.24f, y - h * 0.13f, w * 0.36f, y + h * 0.10f, w * 0.56f, y)
                        cubicTo(w * 0.73f, y - h * 0.08f, w * 0.85f, y + h * 0.07f, w, y - h * 0.03f)
                        lineTo(w, h); lineTo(0f, h); close()
                    }
                    drawPath(wave, room.colors.first().copy(alpha = 0.24f + i * 0.1f))
                }
            }
            SonoraRoom.FIRE -> {
                repeat(5) { i ->
                    drawCircle(light.copy(alpha = 0.06f + i * 0.025f), w * (0.48f - i * 0.07f), Offset(w * 0.5f, h * 0.59f))
                }
                repeat(18) { i ->
                    drawCircle(light.copy(alpha = 0.3f + (i % 4) * 0.12f), (1 + i % 3).dp.toPx(),
                        Offset(w * (0.18f + ((i * 19) % 63) / 100f), h * (0.08f + ((i * 13) % 47) / 100f)))
                }
            }
        }
    }
}
