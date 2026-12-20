package moe.susil.sonora.ui.canvas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import moe.susil.sonora.R
import java.util.Locale

@Composable
internal fun StudioChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(13.dp))
            .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
            .border(1.dp, if (selected) colors.primary else colors.outlineVariant, RoundedCornerShape(13.dp))
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
            color = (if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant)
                .copy(alpha = if (enabled) 1f else 0.45f), maxLines = 2)
    }
}

@Composable
internal fun StudioColorControls(
    mode: PlaylistColorMode,
    argb: Int,
    artworkSwatches: List<Int>,
    onModeSelect: (PlaylistColorMode) -> Unit,
    onColorChange: (Int, Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.sonora_canvas_color_mode_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PlaylistColorMode.entries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { option ->
                        StudioChoice(stringResource(when (option) {
                            PlaylistColorMode.ARTWORK -> R.string.sonora_canvas_color_artwork
                            PlaylistColorMode.SONORA_THEME -> R.string.sonora_canvas_color_theme
                            PlaylistColorMode.DARK -> R.string.sonora_canvas_color_dark
                            PlaylistColorMode.LIGHT -> R.string.sonora_canvas_color_light
                            PlaylistColorMode.MONOCHROME -> R.string.sonora_canvas_color_monochrome
                            PlaylistColorMode.CUSTOM -> R.string.sonora_canvas_color_custom
                        }), option == mode, { onModeSelect(option) }, Modifier.weight(1f))
                    }
                }
            }
        }
        if (artworkSwatches.isNotEmpty()) {
            Text(stringResource(R.string.sonora_canvas_derived_swatches), style = MaterialTheme.typography.labelLarge)
            StudioSwatches(artworkSwatches, argb.takeIf { mode == PlaylistColorMode.CUSTOM }) { onColorChange(it, false) }
        }
        if (mode == PlaylistColorMode.CUSTOM) {
            val initial = argbToHsl(argb)
            var hue by remember { mutableFloatStateOf(initial[0]) }
            var saturation by remember { mutableFloatStateOf(initial[1]) }
            var lightness by remember { mutableFloatStateOf(initial[2]) }
            var dragging by remember { mutableStateOf(false) }
            LaunchedEffect(argb, dragging) {
                if (!dragging) {
                    val hsl = argbToHsl(argb)
                    hue = hsl[0]; saturation = hsl[1]; lightness = hsl[2]
                }
            }
            fun update(live: Boolean) {
                dragging = live
                onColorChange(hslToArgb(hue, saturation, lightness), live)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.sonora_canvas_custom_color_label), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Text(String.format(Locale.ROOT, "#%06X", argb and 0xFFFFFF), style = MaterialTheme.typography.labelMedium)
            }
            StudioSwatches(listOf(0xFFFA2D48, 0xFF6366F1, 0xFF0EA5E9, 0xFF10B981, 0xFFF59E0B, 0xFFEC4899, 0xFF8B5CF6, 0xFF1E293B, 0xFFEDE9E3).map { it.toInt() }, argb) { onColorChange(it, false) }
            Text(stringResource(R.string.studio_hue), style = MaterialTheme.typography.labelMedium)
            Slider(hue, { hue = it; update(true) }, valueRange = 0f..360f, onValueChangeFinished = { update(false) })
            Text(stringResource(R.string.studio_saturation), style = MaterialTheme.typography.labelMedium)
            Slider(saturation, { saturation = it; update(true) }, valueRange = 0f..1f, onValueChangeFinished = { update(false) })
            Text(stringResource(R.string.studio_lightness), style = MaterialTheme.typography.labelMedium)
            Slider(lightness, { lightness = it; update(true) }, valueRange = 0f..1f, onValueChangeFinished = { update(false) })
        }
    }
}

@Composable
private fun StudioSwatches(colors: List<Int>, selected: Int?, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        colors.distinct().forEach { argb ->
            val active = selected == argb
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Color(argb))
                    .border(if (active) 2.dp else 1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    .semantics { contentDescription = String.format(Locale.ROOT, "#%06X", argb and 0xFFFFFF) }
                    .selectable(active, role = Role.RadioButton, onClick = { onSelect(argb) }),
                contentAlignment = Alignment.Center,
            ) {
                if (active) Icon(Icons.Rounded.Check, null, tint = if (relativeLuminance(argb) > 0.45) Color.Black else Color.White)
            }
        }
    }
}
