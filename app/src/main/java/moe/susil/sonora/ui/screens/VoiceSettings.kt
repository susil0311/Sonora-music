package moe.susil.sonora.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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

/** Preview the same greeting used on the Ready page without saving the draft name. */
@Composable
internal fun OnboardingVoicePicker(name: String, enabled: Boolean) {
    val selected = LocalVoice.current ?: return
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val haptics = rememberHaptics()
    val colors = MaterialTheme.colorScheme
    val tokens = LocalDesignTokens.current
    val accent = tokens.brandAccent(colors.background)
    val previewName = name.trim().ifEmpty { stringResource(R.string.voice_example_name) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.voice_onboarding_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            VoiceLine.SOUNDPRINT_READY_TITLE.render(selected, previewName),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = accent,
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val optionWidth = 54.dp + 114.dp * LocalDensity.current.fontScale
            val columns = if (maxWidth < optionWidth * 2 + 8.dp) 1 else 2
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Voice.entries.chunked(columns).forEach { options ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        options.forEach { option ->
                            val chosen = selected == option
                            Row(
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    .clip(tokens.fieldShape)
                                    .border(if (chosen) 2.dp else 1.dp,
                                        if (chosen) accent else colors.outlineVariant, tokens.fieldShape)
                                    .selectable(
                                        selected = chosen,
                                        enabled = enabled,
                                        role = Role.RadioButton,
                                        onClick = {
                                            focus.clearFocus()
                                            if (!chosen) {
                                                haptics.play(Haptic.Select)
                                                VoicePreferences.select(context, option)
                                            }
                                        },
                                    ).padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                RadioButton(selected = chosen, enabled = enabled, onClick = null,
                                    colors = RadioButtonDefaults.colors(selectedColor = accent))
                                Text(stringResource(option.label), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.voice_change_later), style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
