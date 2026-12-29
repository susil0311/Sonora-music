package moe.susil.sonora.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
            Voice.fromPreference(prefs(context).getString("voice", null)) == Voice.SONORA

    @Composable
    fun current(): Voice {
        val context = LocalContext.current
        val initial = remember(context) {
            val id = prefs(context).getString("voice", null)
            Voice.fromPreference(id)
        }
        return selected.collectAsStateWithLifecycle().value ?: initial
    }

    fun select(context: Context, voice: Voice) {
        prefs(context).edit().putString("voice", voice.preference).apply()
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
    Voice.FRIENDLY -> R.string.voice_friendly
    Voice.CHAOTIC -> R.string.voice_chaotic
    Voice.SONORA -> R.string.voice_sonora
    Voice.FLIRTY -> R.string.voice_crush
}

private val Voice.description get() = when (this) {
    Voice.CLASSIC -> R.string.voice_classic_description
    Voice.FRIENDLY -> R.string.voice_friendly_description
    Voice.CHAOTIC -> R.string.voice_chaotic_description
    Voice.SONORA -> R.string.voice_sonora_description
    Voice.FLIRTY -> R.string.voice_crush_description
}

@Composable
internal fun VoiceSetting() {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val selected = VoicePreferences.current()
    val active = LocalVoice.current != null
    var show by remember { mutableStateOf(false) }
    // Other app languages retain their translations. Let those listeners preview
    // styles without silently changing a preference that cannot take effect.
    var preview by remember { mutableStateOf(selected) }
    SettingsRow(
        icon = SfIcons.Apps,
        title = stringResource(R.string.voice_title),
        subtitle = stringResource(if (active) R.string.voice_description else R.string.voice_english),
        value = stringResource(if (active) selected.label else R.string.voice_preview_only),
        onClick = {
            preview = selected
            show = true
        },
    )
    if (show) {
        val shownVoice = if (active) selected else preview
        AlertDialog(
            onDismissRequest = { show = false },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(LocalDesignTokens.current.sheetRadius),
            title = { Text(stringResource(R.string.voice_title)) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!active) Text(
                        stringResource(R.string.voice_english),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Column(Modifier.selectableGroup()) {
                        Voice.entries.forEach { voice ->
                            val chosen = voice == shownVoice
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                                    selected = chosen,
                                    role = Role.RadioButton,
                                    onClick = {
                                        if (!chosen) {
                                            haptics.play(Haptic.Select)
                                            if (active) VoicePreferences.select(context, voice) else preview = voice
                                        }
                                    },
                                ).padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = chosen, onClick = null)
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(stringResource(voice.label), style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        stringResource(voice.description),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    val reduceMotion by moe.susil.sonora.data.settings.AppSettings.reduceAnimation.collectAsStateWithLifecycle()
                    val lightweight by moe.susil.sonora.data.settings.AppSettings.lightweightMotion.collectAsStateWithLifecycle()
                    if (reduceMotion || lightweight) VoiceSamplePreview(shownVoice)
                    else androidx.compose.animation.Crossfade(
                        targetState = shownVoice,
                        animationSpec = androidx.compose.animation.core.tween(LocalDesignTokens.current.quickMotionMs),
                        label = "Personality preview",
                    ) { VoiceSamplePreview(it) }
                }
            },
            confirmButton = { TextButton(onClick = { show = false }) { Text(stringResource(R.string.done)) } },
        )
    }
}

@Composable
private fun VoiceSamplePreview(voice: Voice) {
    val colors = MaterialTheme.colorScheme
    val name = stringResource(R.string.voice_example_name)
    var sample by remember(voice) { mutableIntStateOf(0) }
    val heart = if (voice == Voice.FLIRTY) " ♡" else ""
    val greeting = "${VoiceLine.MORNING.render(voice, seed = sample)}, $name$heart"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = LocalDesignTokens.current.cardShape,
        color = colors.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            VoicePreviewLine(stringResource(R.string.voice_preview_home), "$greeting\n${VoiceLine.QUOTE1.render(voice, seed = sample)}")
            VoicePreviewLine(stringResource(R.string.voice_preview_search), VoiceLine.SEARCH_NO_MATCHES.render(voice, seed = sample))
            VoicePreviewLine(stringResource(R.string.voice_preview_library), VoiceLine.LIBRARY_FIRST_PLAYLIST_HINT.render(voice, seed = sample))
            TextButton(onClick = { sample++ }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.voice_next_sample))
            }
        }
    }
}

@Composable
private fun VoicePreviewLine(label: String, message: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(message, style = MaterialTheme.typography.bodyMedium)
    }
}
