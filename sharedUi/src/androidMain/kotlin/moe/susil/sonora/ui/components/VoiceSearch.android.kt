package moe.susil.sonora.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.first
import moe.susil.sonora.data.search.MicrophoneCaptureGate
import moe.susil.sonora.data.search.VoiceSearchPolicy
import moe.susil.sonora.sharedui.resources.*
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import java.util.Locale

/**
 * Own one recognizer and one microphone lease per foreground session.
 * The recognizer's callbacks are delivered on the application main thread.
 * Intermediate text stays here; only a valid final result enters the app's
 * existing search pipeline. No raw audio is stored or handled by Sonora.
 */
class VoiceSearchState internal constructor(
    private val context: Context,
    private val onResult: (String) -> Unit,
    private val acquirePlaybackPause: () -> (() -> Unit)?,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var microphone: MicrophoneCaptureGate.Lease? = null
    private var releasePlayback: (() -> Unit)? = null
    private val watchdog = Runnable { fail(Res.string.voice_search_timeout) }

    var active by mutableStateOf(false)
        private set
    var processing by mutableStateOf(false)
        private set
    var previewText by mutableStateOf<String?>(null)
        private set
    var notice by mutableStateOf<StringResource?>(null)
        private set

    fun clearNotice() { notice = null }
    fun fail(message: StringResource) {
        cancel()
        notice = message
    }

    fun start(language: String?) {
        if (active) return
        clearNotice()
        if (!runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)) {
            fail(Res.string.voice_search_unavailable)
            return
        }
        microphone = MicrophoneCaptureGate.shared.tryAcquire()
        if (microphone == null) {
            fail(Res.string.voice_search_busy)
            return
        }
        try {
            val speech = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = speech
            active = true
            processing = false
            previewText = ""
            releasePlayback = acquirePlaybackPause()
            speech.setRecognitionListener(object : RecognitionListener {
                private fun current() = recognizer === speech

                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
                override fun onEndOfSpeech() {
                    if (current()) processing = true
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    if (current()) {
                        previewText = bestText(partialResults) ?: previewText
                    }
                }
                override fun onResults(results: Bundle?) {
                    if (!current()) return
                    val query = bestText(results)
                    if (query == null) {
                        fail(Res.string.voice_search_no_match)
                        return
                    }
                    cancel()
                    onResult(query)
                }
                override fun onError(error: Int) {
                    if (!current()) return
                    fail(when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Res.string.voice_search_permission
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> Res.string.voice_search_busy
                        SpeechRecognizer.ERROR_NO_MATCH -> Res.string.voice_search_no_match
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Res.string.voice_search_timeout
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            Res.string.voice_search_network
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                            Res.string.voice_search_language_unavailable
                        else -> Res.string.voice_search_unavailable
                    })
                }
            })
            val deviceTag = Locale.getDefault().toLanguageTag()
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, VoiceSearchPolicy.primaryLanguage(language, deviceTag))
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                if (Build.VERSION.SDK_INT >= 34 && language == null) {
                    putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
                    putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
                        ArrayList(VoiceSearchPolicy.candidates(null, deviceTag)))
                }
            }
            handler.postDelayed(watchdog, 20_000L)
            speech.startListening(intent)
        } catch (_: SecurityException) {
            fail(Res.string.voice_search_permission)
        } catch (_: Exception) {
            fail(Res.string.voice_search_unavailable)
        }
    }

    fun finishOrCancel() {
        if (!active || processing) {
            cancel()
            return
        }
        processing = true
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
            fail(Res.string.voice_search_unavailable)
        }
    }

    fun cancel() {
        handler.removeCallbacks(watchdog)
        // Invalidate callbacks before asking the service to cancel or destroy.
        val old = recognizer
        recognizer = null
        active = false
        processing = false
        previewText = null
        runCatching { old?.cancel() }
        runCatching { old?.destroy() }
        microphone?.close()
        microphone = null
        val release = releasePlayback
        releasePlayback = null
        runCatching { release?.invoke() }
    }

    private fun bestText(bundle: Bundle?): String? =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstNotNullOfOrNull(VoiceSearchPolicy::query)
}

@Composable
fun rememberVoiceSearchState(
    sessionKey: Any? = Unit,
    acquirePlaybackPause: () -> (() -> Unit)? = { null },
    onResult: (String) -> Unit,
): VoiceSearchState {
    val context = LocalContext.current
    val result by rememberUpdatedState(onResult)
    val pause by rememberUpdatedState(acquirePlaybackPause)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state = remember(context, sessionKey) {
        VoiceSearchState(context.applicationContext, { result(it) }, { pause() })
    }
    DisposableEffect(state, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) state.cancel()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            state.cancel()
        }
    }
    return state
}

/** Theme-aware microphone button, long press for a persistent language choice. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VoiceSearchButton(
    state: VoiceSearchState,
    modifier: Modifier = Modifier,
    showLabel: Boolean = false,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val keyboard = LocalSoftwareKeyboardController.current
    val haptics = rememberHaptics()
    val prefs = remember(context) { context.getSharedPreferences("voice_search", Context.MODE_PRIVATE) }
    var language by remember(prefs) { mutableStateOf(VoiceSearchPolicy.validLanguage(prefs.getString("language", null))) }
    var disclosure by remember(state) { mutableStateOf(false) }
    var languagesOpen by remember(state) { mutableStateOf(false) }
    var pendingStart by remember(state) { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingStart = true else state.fail(Res.string.voice_search_permission)
    }
    fun requestStart() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            pendingStart = true
        } else {
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(pendingStart, state, lifecycle) {
        if (pendingStart) {
            lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            pendingStart = false
            state.start(language)
        }
    }
    DisposableEffect(state) { onDispose { state.cancel() } }
    val notice = state.notice
    if (notice != null) {
        val message = stringResource(notice)
        LaunchedEffect(notice) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            state.clearNotice()
        }
    }

    val description = stringResource(when {
        state.processing -> Res.string.voice_search_cancel
        state.active -> Res.string.voice_search_stop
        else -> Res.string.voice_search_action
    })
    val label = stringResource(when {
        state.processing -> Res.string.voice_search_processing
        state.active -> Res.string.voice_search_listening
        else -> Res.string.voice_search_action
    })
    val languageLabel = stringResource(Res.string.voice_search_language)
    val colors = MaterialTheme.colorScheme
    val shape = LocalDesignTokens.current.fieldShape
    Box(modifier) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .onFocusChanged { focused = it.isFocused }
                .clip(shape)
                .background(if (state.active || focused) colors.primaryContainer else colors.surface.copy(alpha = 0f))
                .then(if (focused) Modifier.border(2.dp, colors.primary, shape) else Modifier)
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = description,
                    onLongClickLabel = languageLabel,
                    onClick = {
                        keyboard?.hide()
                        haptics.play(Haptic.Tap)
                        if (state.active) state.finishOrCancel()
                        else if (prefs.getBoolean("disclosed", false)) requestStart()
                        else disclosure = true
                    },
                    onLongClick = {
                        pendingStart = false
                        state.cancel()
                        languagesOpen = true
                    },
                )
                .padding(horizontal = if (showLabel) 14.dp else 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                when {
                    state.processing -> Icons.Rounded.Close
                    state.active -> Icons.Rounded.Stop
                    else -> Icons.Rounded.Mic
                },
                contentDescription = description,
                modifier = Modifier.size(21.dp),
                tint = if (state.active || focused) colors.onPrimaryContainer else colors.onSurfaceVariant,
            )
            if (showLabel) {
                Spacer(Modifier.width(8.dp))
                Text(label, color = if (state.active || focused) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge)
            }
        }
        DropdownMenu(expanded = languagesOpen, onDismissRequest = { languagesOpen = false }) {
            DropdownMenuItem(text = { Text(stringResource(Res.string.voice_search_auto)) }, onClick = {
                language = null
                haptics.play(Haptic.Select)
                prefs.edit().remove("language").apply()
                languagesOpen = false
            })
            VoiceSearchPolicy.languages.forEach { (tag, name) ->
                DropdownMenuItem(text = { Text(if (language == tag) "✓ $name" else name) }, onClick = {
                    language = tag
                    haptics.play(Haptic.Select)
                    prefs.edit().putString("language", tag).apply()
                    languagesOpen = false
                })
            }
        }
    }
    if (disclosure) {
        AlertDialog(
            onDismissRequest = { disclosure = false },
            title = { Text(stringResource(Res.string.voice_search_privacy_title)) },
            text = { Text(stringResource(Res.string.voice_search_privacy_body)) },
            confirmButton = {
                TextButton(onClick = {
                    disclosure = false
                    prefs.edit().putBoolean("disclosed", true).apply()
                    requestStart()
                }) { Text(stringResource(Res.string.voice_search_continue)) }
            },
            dismissButton = {
                TextButton(onClick = { disclosure = false }) {
                    Text(stringResource(Res.string.voice_search_cancel))
                }
            },
        )
    }
}

@Composable
fun VoiceEnabledSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onVoiceResult: (String) -> Unit,
    focusRequester: FocusRequester,
    placeholder: String,
    sessionKey: Any? = Unit,
    acquirePlaybackPause: () -> (() -> Unit)? = { null },
) {
    val voice = rememberVoiceSearchState(sessionKey, acquirePlaybackPause, onVoiceResult)
    // A suggestion, history item or external search must win over late speech callbacks.
    LaunchedEffect(query) { voice.cancel() }
    SearchField(
        query = voice.previewText ?: query,
        onQueryChange = { voice.cancel(); onQueryChange(it) },
        onSubmit = { if (voice.active) voice.finishOrCancel() else onSubmit() },
        focusRequester = focusRequester,
        placeholder = when {
            voice.processing -> stringResource(Res.string.voice_search_processing)
            voice.active -> stringResource(Res.string.voice_search_listening)
            else -> placeholder
        },
        trailingContent = { VoiceSearchButton(voice) },
    )
}

/** TV can request transient system focus without taking over cast/party controls. */
fun requestVoiceAudioFocus(context: Context): (() -> Unit)? {
    val manager = context.getSystemService(AudioManager::class.java) ?: return null
    val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setOnAudioFocusChangeListener { }
        .build()
    if (manager.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return null
    return { manager.abandonAudioFocusRequest(request) }
}
