package com.mochyy.mochymusic.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.SonoraTheme
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.SheetLabel
import com.mochyy.mochymusic.ui.component.SheetOptionRow
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import com.mochyy.mochymusic.ui.component.sheetHandleRoom

fun PopupSheetState.showSonoraThemeSheet(selected: SonoraTheme, onSelect: (SonoraTheme) -> Unit) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle {
        SonoraThemePicker(selected) { picked ->
            onSelect(picked)
            sheet?.dismiss()
        }
    }
}

@Composable
private fun SonoraThemePicker(selected: SonoraTheme, onPick: (SonoraTheme) -> Unit) {
    // the list reaches the screen's bottom edge, so its last row clears the gesture bar
    val navBottom = WindowInsets.stableSystemBars.asPaddingValues().calculateBottomPadding()
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = sheetHandleRoom(), bottom = 12.dp + navBottom),
    ) {
        SheetLabel(stringResource(R.string.sonora_theme), Modifier.padding(start = 4.dp, bottom = 4.dp))
        for (theme in SonoraTheme.entries) {
            SheetOptionRow(
                title = stringResource(theme.title),
                subtitle = stringResource(theme.description),
                subtitleLines = 2,
                onClick = { onPick(theme) },
                leading = { ChoiceMark(theme == selected) },
            )
        }
    }
}
