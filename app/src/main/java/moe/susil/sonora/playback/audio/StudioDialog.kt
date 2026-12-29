package moe.susil.sonora.playback.audio

import android.media.AudioFormat
import android.media.AudioAttributes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import moe.susil.sonora.data.NerdStats
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.settings.AudioQuality
import moe.susil.sonora.data.settings.BitPerfectMode
import moe.susil.sonora.playback.audio.bitperfect.BitPerfectOutput
import moe.susil.sonora.ui.components.ReverbControls
import java.util.Locale
import kotlin.math.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudioDialog(close: () -> Unit) {
    val context = LocalContext.current
    var loaded by remember { mutableStateOf(false) }
    val s by SoundStudio.state.collectAsStateWithLifecycle()
    val exact by AppSettings.bitPerfectMode.collectAsStateWithLifecycle()
    val direct by BitPerfectOutput.status.collectAsStateWithLifecycle()
    val blocked = exact != BitPerfectMode.OFF || direct.active
    val baseEq by AppSettings.equalizerEnabled.collectAsStateWithLifecycle()
    val baseSpatial by AppSettings.spatialAudio.collectAsStateWithLifecycle()
    val stats by NerdStats.current.collectAsStateWithLifecycle()
    val wifi by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
    val mobile by AppSettings.audioQualityCellular.collectAsStateWithLifecycle()
    val speed by AppSettings.playbackSpeed.collectAsStateWithLifecycle()
    val skip by AppSettings.skipSilence.collectAsStateWithLifecycle()
    val normalize by AppSettings.loudnessNormalization.collectAsStateWithLifecycle()
    val reverb by AppSettings.reverbEnabled.collectAsStateWithLifecycle()
    val room by AppSettings.reverbSettings.collectAsStateWithLifecycle()
    var spotlight by remember { mutableStateOf<Scene?>(null) }
    var fitting by remember { mutableStateOf(false) }
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lightweight by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    LaunchedEffect(blocked) {
        if (blocked) { spotlight = null; fitting = false }
    }
    var treble by remember { mutableStateOf("Idle") }
    var status by remember { mutableStateOf("Loading…") }
    LaunchedEffect(context) {
        withContext(Dispatchers.IO) { SoundStudio.load(context) }
        loaded = true
    }
    LaunchedEffect(s, exact, direct.active) {
        while (isActive) {
            status = SoundStudio.statusText(s, exact != BitPerfectMode.OFF, direct.active)
            treble = if (SoundStudio.playing && SoundStudio.runtime == StudioRuntime.ACTIVE)
                SoundStudio.treble else "Idle"
            delay(500)
        }
    }
    DisposableEffect(Unit) {
        onDispose { if (loaded) SoundStudio.change { it.copy(comparing = false) } }
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        if (!blocked) {
            spotlight?.let { scene ->
                ProfileReveal(scene, reduced || lightweight, status) { spotlight = null }
            }
            if (fitting) HeadFit(s[Dial.HEAD], onDismiss = { fitting = false }) { width ->
                SoundStudio.adjust(Dial.HEAD, width)
                fitting = false
                spotlight = Scene.BINAURAL
            }
        }
        Column(Modifier.fillMaxWidth().fillMaxHeight(.94f).padding(horizontal = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sound Studio", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                TextButton(onClick = close) { Text("Done") }
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            if (!loaded) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LazyColumn(contentPadding = PaddingValues(top = 14.dp, bottom = 44.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item {
                    Panel("Streaming quality") {
                        Text(listOfNotNull(NerdStats.codecLabel(stats?.mimeType) ?: stats?.mimeType,
                            stats?.encodedBitrateLabel).joinToString(" · ").ifBlank { "No active stream details" })
                        Quality("Wi-Fi", wifi, AppSettings::setAudioQualityWifi)
                        Quality("Mobile data", mobile, AppSettings::setAudioQualityCellular)
                        Hint("Quality is a ceiling. Actual playback depends on the source and account.")
                    }
                }
                item {
                    Panel("Studio effects") {
                        Toggle("Enable processing", s.enabled, !blocked) { on ->
                            SoundStudio.change { it.copy(enabled = on, comparing = false) }
                        }
                        Row {
                            TextButton(enabled = !blocked && s.enabled, onClick = {
                                SoundStudio.change(false) { it.copy(comparing = !it.comparing) }
                            }) { Text(if (s.comparing) "Resume effects" else "Bypass effects") }
                            TextButton(onClick = { SoundStudio.change { StudioState() } }) { Text("Reset effects") }
                        }
                        Toggle("Global equalizer", baseEq, !blocked, AppSettings::setEqualizerEnabled)
                        Toggle("Global spatial widening", baseSpatial, !blocked, AppSettings::setSpatialAudio)
                        Hint("Compare or reset Studio effects and pitch. Global playback, EQ, widening and reverb settings stay unchanged.")
                    }
                }
                if (!blocked) {
                    item {
                        Panel("Spatial audio") {
                            Scene.entries.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { scene ->
                                        val selected = s.scene == scene
                                        Surface(
                                            selected = selected,
                                            onClick = {
                                                SoundStudio.change { it.copy(scene = scene, comparing = false) }
                                                spotlight = scene
                                            },
                                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                                            shape = RoundedCornerShape(16.dp),
                                            border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, scene.tint) else null,
                                            color = if (selected) scene.tint.copy(alpha = .18f) else MaterialTheme.colorScheme.surface,
                                        ) {
                                            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                                                Canvas(Modifier.size(32.dp)) { profileArt(scene, .65f) }
                                                Text(scene.title, style = MaterialTheme.typography.labelLarge)
                                            }
                                        }
                                    }
                                }
                            }
                            Hint(s.scene.detail)
                            if (android.os.Build.VERSION.SDK_INT >= 33) {
                                HeadsetStatus(stats?.playbackSampleRateHz ?: stats?.sampleRateHz, stats?.channels)
                            }
                            if (s.scene == Scene.BINAURAL) {
                                CameraTrackingControl(s)
                                ResponsePicker(stats?.playbackSampleRateHz ?: stats?.sampleRateHz)
                                Control(s, Dial.HEAD)
                                OutlinedButton(onClick = { HeadMotion.stop(); fitting = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Fit to my head")
                                }
                                Hint("Optional front-camera estimate or manual width. Only the width is saved.")
                            }
                        }
                    }
                    item {
                        Panel("3D audio") {
                            SoundField(s)
                            Toggle("Lock position", s[Dial.LOCK] > .5f) { SoundStudio.adjust(Dial.LOCK, if (it) 1f else 0f) }
                            if (s[Dial.LOCK] < .5f) {
                                Toggle("Orbit", s[Dial.ORBIT] > .5f) { SoundStudio.adjust(Dial.ORBIT, if (it) 1f else 0f) }
                                if (s[Dial.ORBIT] < .5f) Control(s, Dial.AZIMUTH)
                                Control(s, Dial.ELEVATION)
                                Control(s, Dial.DISTANCE)
                                TextButton(onClick = { SoundStudio.change { it.matchField() } }) { Text("Match to my EQ") }
                                TextButton(onClick = { SoundStudio.change { it.copy(controls = it.controls -
                                    listOf(Dial.AZIMUTH, Dial.ELEVATION, Dial.DISTANCE, Dial.ORBIT, Dial.WIDTH)) } }) { Text("Reset to centre") }
                            }
                            Hint("Drag for left/right placement and tonal height. Use headphones for the stereo simulation.")
                        }
                    }
                    item { Panel("Equalizer") { GraphicEq(s) } }
                    item {
                        Panel("Precision EQ") {
                            Control(s, Dial.FREQ)
                            Control(s, Dial.Q)
                            Control(s, Dial.PEAK)
                        }
                    }
                    item {
                        Panel("Bass & width") {
                            Control(s, Dial.BASS); Control(s, Dial.WIDTH); Control(s, Dial.WARMTH)
                        }
                    }
                    item {
                        Panel("Clarity") {
                            Control(s, Dial.DEESS); Control(s, Dial.AIR); Control(s, Dial.SUB)
                            Control(s, Dial.DETAIL)
                            Hint(when {
                                s[Dial.DETAIL] == 0f -> "Treble enhancement is off"
                                !s.active -> "Studio processing is paused"
                                stats?.isLossless == true -> "Resting on lossless audio"
                                else -> treble
                            })
                        }
                    }
                    item {
                        Panel("Room") {
                            Control(s, Dial.DEPTH)
                            if (s[Dial.DEPTH] > 0f || s.scene == Scene.RESONANCE) {
                                Control(s, Dial.SPACE); Control(s, Dial.HEIGHT); Control(s, Dial.TAIL)
                            }
                            Control(s, Dial.PUNCH)
                            Toggle("Global reverb", reverb, action = AppSettings::setReverbEnabled)
                            if (reverb) ReverbControls(room, AppSettings::setReverbSettings)
                        }
                    }
                    item {
                        Panel("Playback") {
                            Parameter("Speed", speed, .5f..2f, "%.2f×".format(Locale.ROOT, speed), AppSettings::setPlaybackSpeed)
                            Control(s, Dial.PITCH); Control(s, Dial.GAIN)
                            Toggle("Skip silence", skip, action = AppSettings::setSkipSilence)
                            Toggle("Normalize volume", normalize, action = AppSettings::setLoudnessNormalization)
                        }
                    }
                    item {
                        Panel("Headphones") {
                            Control(s, Dial.CROSS)
                            Toggle("Mono", s[Dial.MONO] > .5f) { SoundStudio.adjust(Dial.MONO, if (it) 1f else 0f) }
                        }
                    }
                    item {
                        Panel("Vocals & ambience") {
                            Control(s, Dial.VOICE)
                            Hint("Reduces centred vocals and other centred instruments. Use Karaoke for stem control.")
                            Choices(Bed.entries.map { it.name.lowercase() }, s.bed.ordinal) { index ->
                                SoundStudio.change { it.copy(bed = Bed.entries[index]) }
                            }
                            if (s.bed != Bed.OFF) Control(s, Dial.NOISE)
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Panel(title: String, body: @Composable ColumnScope.() -> Unit) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = body)
    }
}

@Composable private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable private fun Toggle(title: String, checked: Boolean, enabled: Boolean = true, action: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = action, enabled = enabled,
            modifier = Modifier.semantics { contentDescription = title })
    }
}

@Composable private fun Choices(labels: List<String>, selected: Int, choose: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { i, title ->
            FilterChip(selected = i == selected, onClick = { choose(i) }, label = { Text(title) })
        }
    }
}

@Composable private fun Quality(label: String, current: AudioQuality, set: (AudioQuality) -> Unit) {
    Text(label, style = MaterialTheme.typography.titleSmall)
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
        Column {
            AudioQuality.entries.forEach { option ->
                val chosen = current == option
                Row(Modifier.fillMaxWidth()
                    .background(if (chosen) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { set(option) }.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(option.name.lowercase().replace('_',' ').replaceFirstChar { it.uppercase() }, Modifier.weight(1f))
                    RadioButton(selected = chosen, onClick = { set(option) })
                }
            }
        }
    }
}

@Composable private fun Parameter(title: String, value: Float, range: ClosedFloatingPointRange<Float>,
    readout: String, change: (Float) -> Unit, finish: (() -> Unit)? = null) {
    Row { Text(title, Modifier.weight(1f)); Text(readout, color = MaterialTheme.colorScheme.primary) }
    Slider(value = value, onValueChange = change, valueRange = range, onValueChangeFinished = finish,
        modifier = Modifier.semantics { contentDescription = title })
}

@Composable private fun Control(s: StudioState, d: Dial) {
    val value = s[d]
    val label = when (d) {
        Dial.GAIN, Dial.PEAK -> "%.1f dB".format(Locale.ROOT, value)
        Dial.PITCH -> "%.2f×".format(Locale.ROOT, value)
        Dial.HEAD -> "%.1f cm".format(Locale.ROOT, value)
        Dial.FREQ -> "${value.roundToInt()} Hz"
        Dial.Q -> "%.2f".format(Locale.ROOT, value)
        else -> "${(value * 100).roundToInt()}%"
    }
    Parameter(d.label, value, d.min..d.max, label, { SoundStudio.adjust(d, it, false) }, { SoundStudio.change { it } })
}

private val curves = linkedMapOf(
    "Flat" to List(10) { 0f },
    "Voice" to listOf(-2f,-2f,-1f,0f,1f,2f,3f,2f,0f,-1f),
    "Dance" to listOf(3f,3f,1f,0f,-1f,-1f,0f,1f,2f,2f),
    "Classical" to listOf(1f,1f,0f,0f,-1f,0f,1f,1f,2f,2f),
)

@Composable private fun GraphicEq(s: StudioState) {
    var selected by remember { mutableIntStateOf(4) }
    val accent = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.outlineVariant
    fun update(index: Int, value: Float) {
        selected = index
        SoundStudio.change(false) { state ->
            state.copy(eq = state.eq.toMutableList().apply { set(index, value.coerceIn(-9f, 9f)) })
        }
    }
    Canvas(Modifier.fillMaxWidth().height(162.dp).pointerInput(Unit) {
        var band = 0
        detectDragGestures(
            onDragStart = { band = (it.x * 10 / size.width).toInt().coerceIn(0, 9) },
            onDragEnd = { SoundStudio.change { it } },
            onDragCancel = { SoundStudio.change { it } },
        ) { change, _ ->
            change.consume()
            update(band, 9f - 18f * change.position.y / size.height)
        }
    }) {
        val dx = size.width / 10
        var previous: Offset? = null
        s.eq.forEachIndexed { i, gain ->
            val x = (i + .5f) * dx
            val point = Offset(x, size.height * (.5f - gain / 18f))
            drawLine(line, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
            previous?.let { drawLine(accent, it, point, 2.dp.toPx()) }
            drawCircle(accent, if (selected == i) 7.dp.toPx() else 4.dp.toPx(), point)
            previous = point
        }
    }
    Row {
        frequencies.forEachIndexed { index, hz ->
            Text(if (hz < 1000) hz.toString() else "${hz / 1000}k",
                Modifier.weight(1f).clickable { selected = index }.padding(vertical = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 10.sp,
                color = if (selected == index) accent else MaterialTheme.colorScheme.onSurface)
        }
    }
    Parameter("${frequencies[selected]} Hz", s.eq[selected], -9f..9f, "%.1f dB".format(Locale.ROOT, s.eq[selected]),
        { update(selected, it) }, { SoundStudio.change { it } })
    Choices(curves.keys.toList(), curves.values.indexOf(s.eq)) { i ->
        SoundStudio.change { it.copy(eq = curves.values.elementAt(i)) }
    }
}

@Composable private fun SoundField(s: StudioState) {
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val locked = s[Dial.LOCK] > .5f
    val orbiting = s[Dial.ORBIT] > .5f
    Canvas(Modifier.fillMaxWidth().height(220.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
        .pointerInput(locked, orbiting) {
            if (!locked && !orbiting) detectDragGestures(
                onDragEnd = { SoundStudio.change { it } },
                onDragCancel = { SoundStudio.change { it } },
            ) { change, _ ->
                change.consume()
                val radius = min(size.width, size.height) * .43f
                val offset = change.position - Offset(size.width / 2f, size.height / 2f)
                val scale = max(radius, offset.getDistance())
                SoundStudio.change(false) { it.copy(controls = it.controls + mapOf(
                    Dial.AZIMUTH to offset.x / scale, Dial.ELEVATION to -offset.y / scale)) }
            }
        }) {
        val radius = size.minDimension * .43f
        repeat(4) { drawCircle(ink.copy(alpha = .13f), radius * (it + 1) / 4, style = Stroke(1.dp.toPx())) }
        repeat(96) {
            val angle = it * 2 * PI / 96
            drawCircle(ink.copy(alpha = .42f), 1.dp.toPx(),
                center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * radius)
        }
        val offset = Offset(s[Dial.AZIMUTH], -s[Dial.ELEVATION])
        val marker = center + offset * (radius / max(1f, offset.getDistance()))
        drawCircle(accent.copy(alpha = .18f), 19.dp.toPx(), marker)
        drawCircle(accent, (10f - 4f * s[Dial.DISTANCE]).dp.toPx(), marker)
    }
}

@Composable private fun ResponsePicker(rate: Int?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile by SoundStudio.response.collectAsStateWithLifecycle()
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val bytes = ByteArray(32769)
                    var count = 0
                    requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                        while (count < bytes.size) {
                            val read = input.read(bytes, count, bytes.size-count)
                            if (read <= 0) break
                            count += read
                        }
                    }
                    require(count < bytes.size)
                    SoundStudio.install(String(bytes, 0, count, Charsets.UTF_8))
                }
                error = false
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                error = true
            } finally {
                busy = false
            }
        }
    }
    OutlinedButton(enabled = !busy, onClick = {
        runCatching { picker.launch(arrayOf("application/json","text/plain")) }.onFailure { error = true }
    }) { Text("Import measured HRIR") }
    if (error) Hint("Couldn’t load profile. Use a four-path JSON file up to 32 KB.")
    profile?.let { h ->
        Hint("Saved locally · ${h.rate} Hz · ${h.ll.size} taps per path. " +
            if (rate == h.rate) "Applied at matching stereo rates." else "Other rates use simulated ears.")
        TextButton(enabled = !busy, onClick = { SoundStudio.install(null) }) { Text("Remove profile") }
    }
}

@androidx.annotation.RequiresApi(33)
@Composable private fun HeadsetStatus(rate: Int?, channels: Int?) {
    val context = LocalContext.current
    val status by produceState("Checking headphone tracking…", rate, channels, context) {
        while (true) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                runCatching {
                    val system = requireNotNull(context.getSystemService(android.media.AudioManager::class.java)).spatializer
                    val mask = when (channels) {
                        2 -> AudioFormat.CHANNEL_OUT_STEREO
                        6 -> AudioFormat.CHANNEL_OUT_5POINT1
                        8 -> AudioFormat.CHANNEL_OUT_7POINT1_SURROUND
                        else -> null
                    }
                    when {
                        !system.isAvailable -> "Android spatial audio unavailable on this output."
                        !system.isEnabled -> "Android spatial audio is off."
                        !system.isHeadTrackerAvailable -> "No Android head tracker available."
                        mask == null || rate == null -> "Head tracker available. Format unknown."
                        system.canBeSpatialized(
                            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
                            AudioFormat.Builder().setChannelMask(mask).setSampleRate(rate)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
                        ) -> "Head tracker available. Android controls tracking for eligible playback."
                        else -> "Head tracker available. This PCM format is ineligible."
                    }
                }.getOrDefault("Couldn't query Android spatial audio.")
            }
            kotlinx.coroutines.delay(3000)
        }
    }
    Hint(status)
    TextButton(onClick = {
        runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)) }
            .onFailure { android.widget.Toast.makeText(context,"Sound settings unavailable",android.widget.Toast.LENGTH_SHORT).show() }
    }) { Text("Android sound settings") }
}
