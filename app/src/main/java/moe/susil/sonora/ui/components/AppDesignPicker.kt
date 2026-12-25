package moe.susil.sonora.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.susil.sonora.R
import moe.susil.sonora.ui.theme.AppDesign
import moe.susil.sonora.ui.theme.appDesignShape

/** A live visual choice; both cards preview their own geometry and accent. */
@Composable
internal fun AppDesignPicker(
    selected: AppDesign,
    onSelect: (AppDesign) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth().selectableGroup()) {
        val stacked = maxWidth < 310.dp || LocalDensity.current.fontScale >= 1.3f
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppDesign.entries.forEach { design ->
                    AppDesignOption(design, selected == design, onSelect, Modifier.fillMaxWidth())
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppDesign.entries.forEach { design ->
                    AppDesignOption(design, selected == design, onSelect, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AppDesignOption(
    design: AppDesign,
    selected: Boolean,
    onSelect: (AppDesign) -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val outerShape = appDesignShape(14.dp)
    val label = stringResource(if (design == AppDesign.MIDNIGHT) R.string.app_design_midnight else R.string.app_design_brutalist)
    val description = stringResource(if (design == AppDesign.MIDNIGHT) R.string.app_design_midnight_description else R.string.app_design_brutalist_description)
    Column(
        modifier
            .clip(outerShape)
            .background(colors.surfaceContainerLow)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant, outerShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(design) })
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DesignPreview(design)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = colors.primary)
        }
        Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun DesignPreview(design: AppDesign) {
    val brutal = design == AppDesign.BRUTALIST
    val light = MaterialTheme.colorScheme.background.luminance() > .5f
    val background = if (light) Color(0xFFF4F3E9) else Color(0xFF10110F)
    val ink = if (light) Color(0xFF151610) else Color(0xFFF5F4E9)
    val surface = if (light) Color(0xFFE4E2D8) else Color(0xFF292A24)
    val accent = design.accent(background)
    val frame = RoundedCornerShape(design.radius(12.dp))
    val tile = RoundedCornerShape(design.radius(8.dp))
    Column(
        Modifier.fillMaxWidth().height(112.dp).clearAndSetSemantics {}.clip(frame).background(background)
            .border(if (brutal) 1.dp else .5.dp, ink.copy(alpha = if (brutal) .65f else .16f), frame)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Sonora", color = ink, style = MaterialTheme.typography.labelLarge,
                fontWeight = if (brutal) FontWeight.ExtraBold else FontWeight.SemiBold,
                modifier = Modifier.weight(1f), maxLines = 1)
            Box(Modifier.size(9.dp).background(accent, tile))
        }
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight().background(accent, tile))
            Box(Modifier.weight(1f).fillMaxHeight().background(surface, tile)
                .then(if (brutal) Modifier.border(1.dp, ink.copy(alpha = .6f), tile) else Modifier))
        }
        Row(Modifier.fillMaxWidth().height(18.dp).background(surface, frame).padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).fillMaxHeight().background(accent, tile))
            Box(Modifier.weight(1f).height(3.dp).background(ink.copy(alpha = .35f), tile))
            Box(Modifier.weight(1f).height(3.dp).background(ink.copy(alpha = .35f), tile))
        }
    }
}
