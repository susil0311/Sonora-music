package moe.susil.sonora.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.R
import moe.susil.sonora.data.MusicTastePreferences
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.ui.onboarding.FavouriteArtistPicker
import moe.susil.sonora.ui.onboarding.MusicLanguagePicker
import moe.susil.sonora.ui.theme.LocalDesignTokens

@Composable
internal fun MusicTasteSetting() {
    val taste by MusicTastePreferences.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var artists by remember { mutableStateOf(false) }
    SettingsRow(
        icon = SfIcons.Apps,
        title = stringResource(R.string.taste_settings),
        subtitle = stringResource(R.string.taste_settings_summary, taste.languages.size, taste.artists.size),
        onClick = { open = true; artists = false },
    )
    if (open) AlertDialog(
        shape = RoundedCornerShape(LocalDesignTokens.current.sheetRadius),
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.taste_settings)) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.55f).dp)) {
                Row {
                    TextButton(onClick = { artists = false }, enabled = artists) { Text(stringResource(R.string.taste_languages_tab)) }
                    TextButton(onClick = { artists = true }, enabled = !artists) { Text(stringResource(R.string.taste_artists_tab)) }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (artists) FavouriteArtistPicker(true, showHeading = false)
                    else MusicLanguagePicker(true, showHeading = false)
                }
            }
        },
        dismissButton = {
            if (!taste.isEmpty) TextButton(onClick = { MusicTastePreferences.clear() }) {
                Text(stringResource(R.string.clear))
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.done)) } },
    )
}
