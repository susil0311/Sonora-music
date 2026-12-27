package moe.susil.sonora.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import moe.susil.sonora.R
import moe.susil.sonora.playback.ReverbPreset
import moe.susil.sonora.playback.ReverbSettings
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReverbControls(settings: ReverbSettings, onChange: (ReverbSettings) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (preset in ReverbPreset.entries) {
                val label = when (preset) {
                    ReverbPreset.ROOM -> R.string.sonora_reverb_room
                    ReverbPreset.HALL -> R.string.sonora_reverb_hall
                    ReverbPreset.PLATE -> R.string.sonora_reverb_plate
                    ReverbPreset.CATHEDRAL -> R.string.sonora_reverb_cathedral
                }
                FilterChip(selected = settings.preset == preset,
                    onClick = { onChange(settings.withPreset(preset)) },
                    label = { Text(stringResource(label)) })
            }
        }
        ReverbParameter(R.string.sonora_reverb_decay, settings.decayMs.toFloat(), 200f..6000f, "${settings.decayMs} ms") {
            onChange(settings.copy(decayMs = (it / 100).roundToInt() * 100))
        }
        ReverbParameter(R.string.sonora_reverb_predelay, settings.preDelayMs.toFloat(), 0f..200f, "${settings.preDelayMs} ms") {
            onChange(settings.copy(preDelayMs = it.roundToInt()))
        }
        ReverbParameter(R.string.sonora_reverb_damping, settings.dampingHz.toFloat(), 1000f..16000f, "${settings.dampingHz} Hz") {
            onChange(settings.copy(dampingHz = (it / 100).roundToInt() * 100))
        }
        ReverbParameter(R.string.sonora_reverb_mix, settings.mix, 0f..1f, "${(settings.mix * 100).roundToInt()}%") {
            onChange(settings.copy(mix = it))
        }
        ReverbParameter(R.string.sonora_reverb_width, settings.width, 0f..1f, "${(settings.width * 100).roundToInt()}%") {
            onChange(settings.copy(width = it))
        }
        TextButton(enabled = settings != ReverbSettings.DEFAULT, onClick = { onChange(ReverbSettings.DEFAULT) }) {
            Text(stringResource(R.string.sonora_reverb_reset))
        }
    }
}

@Composable
private fun ReverbParameter(label: Int, value: Float, range: ClosedFloatingPointRange<Float>, display: String, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(label),
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(display, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
