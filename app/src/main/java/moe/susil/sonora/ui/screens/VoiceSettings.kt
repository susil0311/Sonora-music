package moe.susil.sonora.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import moe.susil.sonora.R
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.ui.personality.*
import moe.susil.sonora.ui.theme.LocalDesignTokens

internal object VoicePreferences {
    private val selected = MutableStateFlow<Voice?>(null)
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("sonora_personality", Context.MODE_PRIVATE)

    fun usesMeme(context: Context): Boolean =
        context.resources.configuration.locales[0].language == "en" &&
            prefs(context).getString("voice", null) == Voice.MEME.name

    @Composable
    fun current(): Voice {
        val context = LocalContext.current
        val initial = remember(context) {
            val id = prefs(context).getString("voice", null)
            Voice.entries.find { it.name == id } ?: Voice.PLAYFUL
        }
        return selected.collectAsState().value ?: initial
    }

    fun select(context: Context, voice: Voice) {
        prefs(context).edit().putString("voice", voice.name).apply()
        selected.value = voice
    }
}

@Composable
internal fun appVoice(): Voice? {
    val language = LocalConfiguration.current.locales[0].language
    return if (language == "en") VoicePreferences.current() else null
}

private val Voice.label get() = when (this) {
    Voice.CLASSIC -> R.string.voice_classic
    Voice.PLAYFUL -> R.string.voice_playful
    Voice.MEME -> R.string.voice_meme
    Voice.FLIRTY -> R.string.voice_flirty
}

@Composable
internal fun VoiceSetting() {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val selected = VoicePreferences.current()
    var show by remember { mutableStateOf(false) }
    SettingsRow(
        icon = SfIcons.Apps,
        title = stringResource(R.string.voice_title),
        subtitle = stringResource(if (LocalVoice.current == null) R.string.voice_english else R.string.voice_description),
        value = stringResource(selected.label),
        onClick = { show = true },
    )
    if (show) AlertDialog(
        onDismissRequest = { show = false },
        shape = androidx.compose.foundation.shape.RoundedCornerShape(LocalDesignTokens.current.sheetRadius),
        title = { Text(stringResource(R.string.voice_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                Voice.entries.forEach { voice ->
                    Row(
                        modifier = Modifier.fillMaxWidth().selectable(
                            selected = voice == selected,
                            role = Role.RadioButton,
                            onClick = {
                                haptics.play(Haptic.Select)
                                VoicePreferences.select(context, voice)
                            },
                        ).padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = voice == selected, onClick = null)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(stringResource(voice.label), style = MaterialTheme.typography.titleMedium)
                            Text(VoiceLine.NO_LYRICS_EMPTY_HINT.render(voice), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (LocalVoice.current == null) Text(stringResource(R.string.voice_english))
            }
        },
        confirmButton = { TextButton(onClick = { show = false }) { Text(stringResource(R.string.done)) } },
    )
}
