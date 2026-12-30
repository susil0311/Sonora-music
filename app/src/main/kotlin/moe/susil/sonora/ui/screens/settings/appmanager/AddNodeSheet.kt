// the sheet behind the plus button, a long press on empty canvas, or a wire let go on it: the nodes your modules could fill first, then every other slot

package moe.susil.sonora.ui.screens.settings.appmanager

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.susil.sonora.R
import moe.susil.sonora.modules.graph.Slot
import moe.susil.sonora.modules.graph.SlotView
import moe.susil.sonora.ui.component.PopupSheetHandle
import moe.susil.sonora.ui.component.PopupSheetState
import moe.susil.sonora.ui.component.SheetLabel
import moe.susil.sonora.ui.component.SheetOptionRow
import moe.susil.sonora.ui.component.sheetHandleRoom
import moe.susil.sonora.ui.screens.audiolab.LabColors
import moe.susil.sonora.ui.theme.CircleShape
import moe.susil.sonora.ui.theme.InterFontFamily
import moe.susil.sonora.ui.utils.stableSystemBars
import moe.susil.sonora.viewmodels.AppManagerViewModel

/** [only] narrows it to the one slot a dragged socket can feed; picking a slot adds or plugs in its node */
internal fun PopupSheetState.showAddNodeSheet(
    viewModel: AppManagerViewModel,
    only: Slot?,
    onPick: (Slot) -> Unit,
    onGetModules: () -> Unit,
) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle {
        AddNodeContent(viewModel, only, onPick = { slot -> onPick(slot); sheet?.dismiss() }, onGetModules = { sheet?.dismiss(); onGetModules() })
    }
}

@Composable
private fun AddNodeContent(viewModel: AppManagerViewModel, only: Slot?, onPick: (Slot) -> Unit, onGetModules: () -> Unit) {
    val slots by viewModel.slots.collectAsState()
    val navBottom = WindowInsets.stableSystemBars.asPaddingValues().calculateBottomPadding()
    val shown = (if (only != null) listOf(only) else Slot.entries).mapNotNull { slots[it] }
    // what's missing or unplugged that something installed could fill comes first
    val (recommended, rest) = shown.filterNot { it.placed && it.live }.partition { it.slot.switchOnly || it.rows.isNotEmpty() || it.addable.isNotEmpty() }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = sheetHandleRoom(), bottom = 12.dp + navBottom),
    ) {
        SheetLabel(stringResource(R.string.graph_add_node), Modifier.padding(start = 4.dp, bottom = 4.dp))
        if (recommended.isEmpty() && rest.isEmpty()) {
            Text(stringResource(R.string.graph_add_all_there), fontFamily = InterFontFamily, fontSize = 13.sp, color = LabColors.Secondary, modifier = Modifier.padding(start = 4.dp))
        }
        if (recommended.isNotEmpty()) GroupLabel(stringResource(R.string.graph_add_recommended))
        recommended.forEach { view -> SlotPickRow(view, onPick) }
        if (rest.isNotEmpty()) GroupLabel(stringResource(R.string.graph_add_other))
        rest.forEach { view -> SlotPickRow(view, onPick) }
        SheetOptionRow(
            title = stringResource(R.string.graph_get_modules),
            onClick = onGetModules,
            leading = { Box(Modifier.size(12.dp).clip(CircleShape).background(GraphColors.Soft)) },
        )
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = LabColors.Secondary, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
}

@Composable
private fun SlotPickRow(view: SlotView, onPick: (Slot) -> Unit) {
    val filler = (view.rows + view.addable).firstOrNull()?.name
    SheetOptionRow(
        title = stringResource(view.slot.title),
        subtitle = when {
            view.placed && !view.live -> stringResource(R.string.graph_add_plug_back)
            // a part like the banner or your picks has nothing to fill it, it just shows what it does
            view.slot.switchOnly -> stringResource(view.slot.hint)
            filler != null -> stringResource(R.string.graph_add_can_fill, filler)
            else -> stringResource(R.string.graph_add_nothing_yet)
        },
        onClick = { onPick(view.slot) },
        leading = { Box(Modifier.size(14.dp).clip(CircleShape).background(GraphColors.of(view.slot))) },
    )
}
