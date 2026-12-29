package moe.susil.sonora.playback.audio

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.settings.BitPerfectMode
import moe.susil.sonora.playback.AudioOutputStatus
import moe.susil.sonora.playback.audio.bitperfect.BitPerfectOutput
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.theme.LocalDesignTokens
import java.util.Locale

private enum class StudioTab(val title: String) {
    PRESETS("Presets"), FAVORITES("Favorites"), DISCOVER("Discover")
}

@Composable
internal fun StudioDialog(close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val state by SoundStudio.state.collectAsStateWithLifecycle()
    val mode by AppSettings.bitPerfectMode.collectAsStateWithLifecycle()
    val direct by BitPerfectOutput.status.collectAsStateWithLifecycle()
    val output by AudioOutputStatus.current.collectAsStateWithLifecycle()
    var runtime by remember { mutableStateOf(StudioRuntime.IDLE) }
    var playing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(StudioTab.PRESETS) }
    var catalog by remember { mutableStateOf(emptyList<StudioListing>()) }
    var address by remember { mutableStateOf("") }
    var pendingRemove by remember { mutableStateOf<StudioModule?>(null) }
    val route = output.routeKind.toString() + ":" + output.deviceName
    val requested = mode != BitPerfectMode.OFF
    val bypass = requested || direct.active
    val status = SoundStudio.statusText(state,requested,direct.active,runtime,playing)
    val module = state.module
    val cardShape = RoundedCornerShape(LocalDesignTokens.current.sheetRadius)

    LaunchedEffect(Unit) {
        try {
            withContext(Dispatchers.IO) { SoundStudio.load(context) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            message = "Could not load Sound Studio settings."
        }
        while (isActive) {
            runtime = SoundStudio.runtime
            playing = SoundStudio.playing
            delay(300)
        }
    }
    DisposableEffect(Unit) { onDispose { SoundStudio.endComparison() } }

    fun work(action: () -> String) {
        if (busy) return
        busy = true
        message = ""
        haptics.play(Haptic.Select)
        scope.launch {
            try {
                message = runInterruptible(Dispatchers.IO) { action() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = "Could not complete this action. Check the module format, version, checksum or URL."
            } finally { busy = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) work {
            val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { StudioModules.read(it) }
            SoundStudio.install(bytes)
            "Module installed. Select it in Presets."
        }
    }
    pendingRemove?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            title = { Text("Remove ${item.name}?") },
            text = { Text("Its saved controls and favorite will be removed.") },
            confirmButton = { TextButton(onClick = {
                pendingRemove = null
                work { SoundStudio.remove(item.id); "Module removed." }
            }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { pendingRemove = null }) { Text("Cancel") } },
        )
    }

    var page by rememberSaveable { mutableStateOf(LabPage.HOME) }
    val ready by BitPerfectOutput.ready.collectAsStateWithLifecycle()
    val locked = ready || direct.active
    val spatial by AppSettings.spatialAudio.collectAsStateWithLifecycle()
    val reverb by AppSettings.reverbEnabled.collectAsStateWithLifecycle()
    val normalize by AppSettings.loudnessNormalization.collectAsStateWithLifecycle()
    val device = output.deviceName.ifBlank { "System output" }
    fun navigate(next: LabPage) {
        if (page == LabPage.MODULES) SoundStudio.endComparison()
        page = next
    }
    fun back() {
        when (page) {
            LabPage.HOME -> close()
            LabPage.CURVES -> navigate(LabPage.EQ)
            LabPage.MODULES -> navigate(LabPage.FX)
            else -> navigate(LabPage.HOME)
        }
    }

    Dialog(onDismissRequest=::back, properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        Surface(
            modifier=Modifier.fillMaxSize(),
            color=MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=12.dp),
                    verticalAlignment=Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(page.title,style=MaterialTheme.typography.headlineSmall)
                        Text(output.deviceName.ifBlank { "System output" },
                            style=MaterialTheme.typography.bodySmall,
                            color=MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    TextButton(onClick=::back) { Text(if (page == LabPage.HOME) "Done" else "Back") }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (message.isNotBlank()) {
                    Surface(color=MaterialTheme.colorScheme.secondaryContainer,
                        shape=cardShape,modifier=Modifier.padding(horizontal=20.dp,vertical=4.dp).fillMaxWidth()) {
                        Row(Modifier.padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text(message,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,
                                color=MaterialTheme.colorScheme.onSecondaryContainer)
                            TextButton(onClick={ message="" }) { Text("Dismiss") }
                        }
                    }
                }
                if (locked && page != LabPage.OUTPUT) {
                    Text("Bit-perfect output bypasses sound processing.",
                        Modifier.padding(horizontal=20.dp, vertical=6.dp), style=MaterialTheme.typography.bodySmall)
                }
                Crossfade(targetState=page, modifier=Modifier.weight(1f).fillMaxWidth(),
                    animationSpec=tween(210), label="Studio page") { current ->
                    when (current) {
                        LabPage.HOME -> {
                            val count = listOf(state.enabled && !bypass, reverb, spatial, normalize).count { it }
                            StudioHub(
                                effects=when {
                                    locked -> "Bypassed"
                                    count == 0 -> "Off"
                                    else -> "$count enabled"
                                },
                                effectsOn=count > 0 && !locked, device=device, direct=direct.active, locked=locked,
                                open={ haptics.play(Haptic.Select); navigate(it) },
                            )
                        }
                        LabPage.EQ -> if (locked) {
                            Text("Change the output mode in Audio Output settings to edit the equalizer.",
                                Modifier.padding(20.dp))
                        } else {
                            moe.susil.sonora.ui.screens.EqualizerScreen(contentPadding=PaddingValues(0.dp),
                                onOpenPresets={ navigate(LabPage.CURVES) })
                        }
                        LabPage.CURVES -> if (!locked) {
                            moe.susil.sonora.ui.screens.EqualizerPresetPage(
                                onChosen={ navigate(LabPage.EQ) }, contentPadding=PaddingValues(0.dp))
                        } else Text("Presets are bypassed.", Modifier.padding(20.dp))
                        LabPage.MODULES -> Column(Modifier.fillMaxSize()) {
                            if (module == null) {
                                Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                                    if (message.isBlank()) CircularProgressIndicator()
                                    else Text("Sound Studio is unavailable.")
                                }
                            } else {
                                LazyColumn(
                                    modifier=Modifier.weight(1f),
                                    contentPadding=PaddingValues(start=20.dp,end=20.dp,top=4.dp,bottom=28.dp),
                                    verticalArrangement=Arrangement.spacedBy(10.dp),
                                ) {
                                    item("current") {
                                        Surface(shape=cardShape,color=MaterialTheme.colorScheme.surfaceVariant) {
                                            Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                                Row(verticalAlignment=Alignment.CenterVertically) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(module.name,style=MaterialTheme.typography.headlineSmall)
                                                        Text(module.about.ifBlank { "Sound module" },style=MaterialTheme.typography.bodyMedium)
                                                        if (module.author.isNotBlank()) Text(module.author,style=MaterialTheme.typography.bodySmall,
                                                            color=MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                    Switch(checked=state.enabled,enabled=!busy,onCheckedChange={ value ->
                                                        work { SoundStudio.setEnabled(value); "" }
                                                    })
                                                }
                                                Text(status,style=MaterialTheme.typography.labelLarge,
                                                    color=if (runtime==StudioRuntime.ACTIVE && !bypass && playing)
                                                        MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                                if (bypass) Text("Turn off bit-perfect mode in Audio Output to use effects.",
                                                    style=MaterialTheme.typography.bodySmall)
                                                Row(verticalAlignment=Alignment.CenterVertically) {
                                                    Text("Intensity",Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                                                    Text("${(state.amount*100).toInt()}%",style=MaterialTheme.typography.labelLarge)
                                                }
                                                Slider(value=state.amount,
                                                    onValueChange={ SoundStudio.preview(it) },
                                                    onValueChangeFinished={ work { SoundStudio.change { it }; "" } },
                                                    enabled=!busy)
                                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                                    FilterChip(selected=state.comparing,onClick={
                                                        haptics.play(Haptic.Select); SoundStudio.compare(true)
                                                    },label={ Text("Original") },modifier=Modifier.weight(1f),
                                                        enabled=state.enabled && !bypass && !busy)
                                                    FilterChip(selected=!state.comparing,onClick={
                                                        haptics.play(Haptic.Select); SoundStudio.compare(false)
                                                    },label={ Text("Studio") },modifier=Modifier.weight(1f),
                                                        enabled=state.enabled && !bypass && !busy)
                                                }
                                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text("Match A/B levels",style=MaterialTheme.typography.titleSmall)
                                                        Text("Approximate RMS matching for a fairer comparison.",
                                                            style=MaterialTheme.typography.bodySmall)
                                                    }
                                                    Switch(checked=state.matchLevel,enabled=!busy,onCheckedChange={ value ->
                                                        work { SoundStudio.setMatchLevel(value); "" }
                                                    })
                                                }
                                                if (state.comparing) Text("Only Studio is bypassed. EQ, reverb and other settings remain active.",
                                                    style=MaterialTheme.typography.bodySmall)
                                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                                                    TextButton(enabled=!busy,onClick={ work { SoundStudio.favorite(module.id); "" } }) {
                                                        Text(if (module.id in state.favorites) "★ Favorite" else "☆ Favorite")
                                                    }
                                                    TextButton(enabled=!busy,onClick={ work { SoundStudio.reset(); "" } }) { Text("Reset") }
                                                }
                                            }
                                        }
                                    }
                                    if (module.presets.isNotEmpty()) {
                                        item("module-presets") {
                                            Text("Module presets",style=MaterialTheme.typography.titleMedium)
                                            module.presets.forEach { (name,values) ->
                                                TextButton(enabled=!busy,onClick={ work { SoundStudio.applyPreset(values); "" } }) {
                                                    Text(name)
                                                }
                                            }
                                        }
                                    }
                                    if (module.controls.isNotEmpty()) {
                                        item("control-title") { Text("Sound controls",style=MaterialTheme.typography.titleMedium) }
                                        items(module.controls,key={ "control-${module.id}-${it.id}" }) { control ->
                                            val initial = state.values[control.id] ?: control.initial
                                            var current by remember(module.id,control,initial) { mutableFloatStateOf(initial) }
                                            Column {
                                                Row(verticalAlignment=Alignment.CenterVertically) {
                                                    Text(control.label,Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                                                    Text(String.format(Locale.getDefault(),"%.2f",current)+
                                                        if(control.unit.isBlank()) "" else " ${control.unit}",
                                                        style=MaterialTheme.typography.labelLarge)
                                                }
                                                Slider(value=current,valueRange=control.min..control.max,
                                                    onValueChange={ current=it },onValueChangeFinished={
                                                        val value=current
                                                        work { SoundStudio.adjust(control.id,value); "" }
                                                    },enabled=!busy)
                                            }
                                        }
                                    }
                                    item("profile") {
                                        Surface(shape=cardShape,color=MaterialTheme.colorScheme.surfaceVariant) {
                                            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                                Text("Output profile",style=MaterialTheme.typography.titleMedium)
                                                Text("Save or restore settings for ${output.deviceName}. Effects never switch automatically.",
                                                    style=MaterialTheme.typography.bodySmall)
                                                Row {
                                                    TextButton(enabled=!busy,onClick={ work { SoundStudio.saveProfile(route); "Output profile saved." } }) {
                                                        Text("Save")
                                                    }
                                                    TextButton(enabled=!busy,onClick={ work {
                                                        if(SoundStudio.restoreProfile(route)) "Output profile restored." else "No saved profile for this output."
                                                    } }) { Text("Restore") }
                                                }
                                            }
                                        }
                                    }
                                    item("tabs") {
                                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                            StudioTab.entries.forEach { entry ->
                                                FilterChip(selected=tab==entry,onClick={ tab=entry; message="" },
                                                    label={ Text(entry.title,maxLines=1) },modifier=Modifier.weight(1f))
                                            }
                                        }
                                    }
                                    if (tab==StudioTab.DISCOVER) {
                                        item("discover") {
                                            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                                Text("Sound modules",style=MaterialTheme.typography.titleMedium)
                                                Text("Import compatible JSON or .lwp packages. Unsupported graphs are rejected; no scripts or native code run.",
                                                    style=MaterialTheme.typography.bodySmall)
                                                OutlinedButton(enabled=!busy,onClick={ work {
                                                    fun asset(name: String) = context.assets.open("studio/"+name).use { StudioModules.read(it) }
                                                    val item = StudioModules.catalog(asset("sounds.json")).single()
                                                    SoundStudio.install(asset("sound.json"),item)
                                                    "Blue Hour installed."
                                                } },modifier=Modifier.fillMaxWidth()) { Text("Install Blue Hour demo") }
                                                OutlinedTextField(value=address,onValueChange={ address=it.take(1024) },
                                                    label={ Text("Raw GitHub URL") },modifier=Modifier.fillMaxWidth(),
                                                    singleLine=true,enabled=!busy)
                                                Button(enabled=!busy && address.isNotBlank(),onClick={
                                                    val url=address.trim()
                                                    if (url.substringBefore('?').endsWith("sounds.json")) {
                                                        busy=true; catalog=emptyList(); message=""
                                                        scope.launch {
                                                            try {
                                                                catalog=runInterruptible(Dispatchers.IO) { StudioModules.catalog(SoundStudio.download(url)) }
                                                                message="Choose a module to validate and install."
                                                            } catch (e: CancellationException) { throw e }
                                                            catch (_: Exception) { message="Could not load the catalog." }
                                                            finally { busy=false }
                                                        }
                                                    } else work { SoundStudio.install(SoundStudio.download(url)); "Module installed." }
                                                },modifier=Modifier.fillMaxWidth()) { Text("Load from GitHub") }
                                                TextButton(enabled=!busy,onClick={ picker.launch(arrayOf("*/*")) }) { Text("Import .lwp or sound.json") }
                                            }
                                        }
                                        items(catalog,key={ "listing-${it.id}-${it.version}" }) { listing ->
                                            val old=state.installed.find { it.id==listing.id }
                                            val available=old==null || (!SoundStudio.builtIn(listing.id) && StudioModules.newer(listing.version,old.version))
                                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(listing.name,style=MaterialTheme.typography.titleSmall)
                                                    Text("Version ${listing.version}",style=MaterialTheme.typography.bodySmall)
                                                }
                                                TextButton(enabled=!busy && available,onClick={ work {
                                                    SoundStudio.install(SoundStudio.download(listing.url),listing)
                                                    "Installed ${listing.name}."
                                                } }) { Text(if (old==null) "Install" else if (available) "Update" else "Installed") }
                                            }
                                        }
                                    } else {
                                        val entries=state.installed.filter { tab!=StudioTab.FAVORITES || it.id in state.favorites }
                                        if (entries.isEmpty()) item("empty") { Text("No favorites yet. Star a sound to keep it here.") }
                                        items(entries,key={ "module-${it.id}" }) { item ->
                                            val selected=item.id==state.selected
                                            Surface(shape=cardShape,color=if(selected) MaterialTheme.colorScheme.secondaryContainer
                                                else MaterialTheme.colorScheme.surfaceVariant) {
                                                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                                        Column(Modifier.weight(1f)) {
                                                            Text(item.name,style=MaterialTheme.typography.titleMedium)
                                                            Text(item.about,style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                                                            if (!SoundStudio.builtIn(item.id)) Text("v${item.version}"+if(item.author.isBlank()) "" else " · ${item.author}",
                                                                style=MaterialTheme.typography.labelSmall)
                                                        }
                                                        TextButton(enabled=!busy,onClick={ work { SoundStudio.select(item.id); "" } }) {
                                                            Text(if(selected) "Selected" else "Select")
                                                        }
                                                    }
                                                    Row {
                                                        TextButton(enabled=!busy,onClick={ work { SoundStudio.favorite(item.id); "" } }) {
                                                            Text(if(item.id in state.favorites) "★ Favorite" else "☆ Favorite")
                                                        }
                                                        if (!SoundStudio.builtIn(item.id)) TextButton(enabled=!busy,onClick={ pendingRemove=item }) { Text("Remove") }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                            verticalArrangement=Arrangement.spacedBy(12.dp)) {
                            when (current) {
                                LabPage.FX -> {
                                    LabCard(LabPage.MODULES, module?.name ?: "Presets and discovery",
                                        state.enabled && !bypass, Modifier, { navigate(it) }) { PassSketch(state.enabled && !bypass) }
                                    Text(status, style=MaterialTheme.typography.bodySmall)
                                    LabToggle("Spatial audio", spatial, !locked, AppSettings::setSpatialAudio)
                                    LabToggle("Reverb", reverb, !locked, AppSettings::setReverbEnabled)
                                    if (reverb && !locked) {
                                        val settings by AppSettings.reverbSettings.collectAsStateWithLifecycle()
                                        moe.susil.sonora.ui.components.ReverbControls(settings=settings,
                                            onChange=AppSettings::setReverbSettings, modifier=Modifier.fillMaxWidth())
                                    }
                                    LabToggle("Loudness normalization", normalize, !locked, AppSettings::setLoudnessNormalization)
                                    if (normalize) {
                                        val skip by AppSettings.loudnessOffOnSpeaker.collectAsStateWithLifecycle()
                                        LabToggle("Skip on phone speaker", skip, !locked, AppSettings::setLoudnessOffOnSpeaker)
                                    }
                                }
                                LabPage.MIX -> {
                                    val auto by AppSettings.smartFadeEnabled.collectAsStateWithLifecycle()
                                    val seconds by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()
                                    LabToggle("Automix", auto, !locked, AppSettings::setSmartFadeEnabled)
                                    Text(if (auto) "Automix chooses the transition for each pair of songs."
                                        else "Choose how long the two tracks overlap.")
                                    Text(if (auto) "Fallback crossfade" else "Crossfade", style=MaterialTheme.typography.titleMedium)
                                    Text(if (seconds == 0) "Off" else "${seconds}s", style=MaterialTheme.typography.headlineMedium)
                                    Slider(value=seconds.toFloat().coerceIn(0f,12f), enabled=!locked, valueRange=0f..12f,
                                        steps=11, onValueChange={ AppSettings.setCrossfadeSeconds(it.roundToInt()) })
                                }
                                LabPage.OUTPUT -> {
                                    Text(device, style=MaterialTheme.typography.headlineSmall)
                                    Text("${output.sink} · ${AudioOutputStatus.encodingLabel(output)}")
                                    output.actualSampleRateHz?.let { Text("${it / 1000.0} kHz") }
                                    Text(when {
                                        direct.active -> "Bit-perfect output active"
                                        ready -> "Bit-perfect output ready"
                                        requested -> "Bit-perfect mode requested"
                                        else -> "System mixer"
                                    })
                                    HorizontalDivider()
                                    Text("Studio profile", style=MaterialTheme.typography.titleMedium)
                                    Text("Save or recall your Studio settings for this output.")
                                    Button(enabled=!busy && module != null, onClick={
                                        work { SoundStudio.saveProfile(route); "Output profile saved." }
                                    }) { Text("Save profile") }
                                    OutlinedButton(enabled=!busy && module != null, onClick={
                                        work { if (SoundStudio.restoreProfile(route)) "Profile restored." else "No profile saved for this output." }
                                    }) { Text("Restore profile") }
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}

// Hub layout and connector/crossfade sketches adapted from realidkroo/Mochy-Music
// ui/screens/audiolab/AudioLabScreen.kt (GPL-3.0).
private enum class LabPage(val title: String) {
    HOME("Sound Studio"), EQ("Equalizer"), CURVES("Presets"), FX("Audio effects"),
    MODULES("Studio modules"), MIX("Transitions"), OUTPUT("Audio output")
}

@Composable
private fun StudioHub(
    effects: String, effectsOn: Boolean, device: String, direct: Boolean, locked: Boolean,
    open: (LabPage) -> Unit,
) {
    val eq by AppSettings.equalizerEnabled.collectAsStateWithLifecycle()
    val mode by AppSettings.equalizerMode.collectAsStateWithLifecycle()
    val bands by AppSettings.equalizerBands.collectAsStateWithLifecycle()
    val x by AppSettings.equalizerToneX.collectAsStateWithLifecycle()
    val y by AppSettings.equalizerToneY.collectAsStateWithLifecycle()
    val auto by AppSettings.smartFadeEnabled.collectAsStateWithLifecycle()
    val seconds by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()
    val gap = Arrangement.spacedBy(12.dp)
    val large: @Composable (Modifier) -> Unit = { mod ->
        LabCard(LabPage.EQ, if (locked) "Bypassed" else if (!eq) "Off" else mode.name.lowercase(), eq && !locked, mod, open) {
            val manual = mode == moe.susil.sonora.data.settings.EqualizerMode.MANUAL
            val values = if (manual) bands else listOf(-x.toFloat(), y.toFloat(), x.toFloat())
            val range = if (manual) moe.susil.sonora.playback.EqLayout.MANUAL_RANGE_DB.toFloat()
                else moe.susil.sonora.playback.EqLayout.TONE_STEPS.toFloat()
            Canvas(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.30f).padding(12.dp)) {
                repeat(3) { i ->
                    val v = values.getOrNull(i * values.lastIndex / 2) ?: 0f
                    val px = size.width * (i + .5f) / 3
                    val py = size.height * (.5f - .30f * (v / range).coerceIn(-1f, 1f))
                    drawLine(Sketch, Offset(px, 0f), Offset(px, size.height), 3.dp.toPx())
                    drawCircle(if (eq) Color.White else Sketch, 7.dp.toPx(), Offset(px, py))
                    drawCircle(Color.Black, 4.dp.toPx(), Offset(px, py))
                }
            }
        }
    }
    val fx: @Composable (Modifier) -> Unit = { mod ->
        LabCard(LabPage.FX, effects, effectsOn, mod, open) {
            val strength by animateFloatAsState(if (effectsOn) 1f else .3f, tween(350), label="fx")
            Canvas(Modifier.align(Alignment.CenterEnd).fillMaxWidth(.29f).fillMaxHeight().padding(10.dp)) {
                repeat(15) { i ->
                    val px = size.width * (i + .5f) / 15
                    val h = size.height * (.06f + .36f * strength * kotlin.math.abs(kotlin.math.sin(i * .7f)))
                    drawLine(Sketch, Offset(px, center.y-h), Offset(px, center.y+h), 3.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
    val mix: @Composable (Modifier) -> Unit = { mod ->
        LabCard(LabPage.MIX, when { locked -> "Bypassed"; auto -> "Automix"; seconds > 0 -> "Crossfade · ${seconds}s"; else -> "Off" },
            !locked && (auto || seconds > 0), mod, open) { TransitionSketch(!locked && (auto || seconds > 0)) }
    }
    val out: @Composable (Modifier) -> Unit = { mod ->
        LabCard(LabPage.OUTPUT, device, direct, mod, open) { PassSketch(direct) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 560.dp
        Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement=gap) {
            if (wide) {
                Row(horizontalArrangement=gap) { large(Modifier.weight(1f)); fx(Modifier.weight(1f)) }
                Row(horizontalArrangement=gap) { mix(Modifier.weight(1f)); out(Modifier.weight(1f)) }
            } else {
                large(Modifier)
                fx(Modifier)
                mix(Modifier)
                out(Modifier)
            }
        }
    }
}

@Composable
private fun LabCard(page: LabPage, status: String, active: Boolean, modifier: Modifier,
                    open: (LabPage) -> Unit, sketch: @Composable BoxScope.() -> Unit) {
    val big = page == LabPage.EQ || page == LabPage.FX
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val zoom by animateFloatAsState(if (pressed) .965f else 1f, spring(stiffness=550f), label="press")
    val dot by animateColorAsState(if (active) Color(0xFF8BE07A) else Sketch, tween(300), label="dot")
    Surface(onClick={ open(page) }, interactionSource=interactions,
        modifier=modifier.fillMaxWidth().graphicsLayer { scaleX=zoom; scaleY=zoom },
        color=Color(0xFF19191D), contentColor=Color.White,
        shape=RoundedCornerShape(if (big) 26.dp else 20.dp)) {
        Box(Modifier.heightIn(min=if (big) 128.dp else 80.dp)) {
            Box(Modifier.matchParentSize(), content=sketch)
            Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.69f).padding(start=20.dp,top=16.dp,bottom=16.dp)) {
                if (!big) Text(page.title, style=MaterialTheme.typography.titleMedium)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(dot, CircleShape))
                    Text(status, Modifier.padding(start=8.dp), color=Color(0xFFBCBCC4),
                        fontFamily=FontFamily.Monospace, fontSize=11.sp, maxLines=2, overflow=TextOverflow.Ellipsis)
                }
                if (big) {
                    Spacer(Modifier.height(26.dp))
                    Text(page.title, fontWeight=FontWeight.Bold, fontSize=27.sp, lineHeight=30.sp)
                }
            }
        }
    }
}

@Composable
private fun LabToggle(label: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, enabled=enabled, role=Role.Switch, onValueChange=change)
        .padding(vertical=6.dp), verticalAlignment=Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked=checked, enabled=enabled, onCheckedChange=null)
    }
}

private val Sketch = Color(0xFF6A6A70)
@Composable
private fun BoxScope.PassSketch(plugged: Boolean) {
    val on = animateFloatAsState(if (plugged) 1f else 0.4f, tween(400), label = "plug")
    val density = androidx.compose.ui.platform.LocalDensity.current
    val headStroke = remember(density) { Stroke(with(density) { 1.6.dp.toPx() }) }
    val bodyStroke = remember(density) { Stroke(with(density) { 2.dp.toPx() }) }
    Canvas(Modifier.fillMaxHeight().width(72.dp).align(Alignment.CenterEnd).padding(end = 14.dp, top = 20.dp, bottom = 20.dp)) {
        val mid = size.height / 2f
        val color = Sketch.copy(alpha = on.value)
        val head = Size(size.width * 0.18f, size.height * 0.36f)
        drawRoundRect(color, Offset(0f, mid - head.height / 2f), head, CornerRadius(1.5.dp.toPx()), style = headStroke)
        val body = Size(size.width * 0.42f, size.height * 0.62f)
        drawRoundRect(color, Offset(head.width, mid - body.height / 2f), body, CornerRadius(4.dp.toPx()), style = bodyStroke)
        drawLine(color, Offset(head.width + body.width, mid), Offset(size.width, mid), 2.dp.toPx(), StrokeCap.Round)
    }
}

/** two songs' volumes crossing */
@Composable
private fun BoxScope.TransitionSketch(active: Boolean) {
    val on by animateFloatAsState(if (active) 1f else 0.4f, tween(400), label = "t")
    Canvas(Modifier.fillMaxHeight().width(56.dp).align(Alignment.CenterEnd).padding(end = 14.dp, top = 18.dp, bottom = 18.dp)) {
        val w = size.width
        val h = size.height
        val out = Path().apply { moveTo(0f, 0f); cubicTo(w * 0.5f, 0f, w * 0.5f, h, w, h) }
        val inn = Path().apply { moveTo(0f, h); cubicTo(w * 0.5f, h, w * 0.5f, 0f, w, 0f) }
        drawPath(out, Sketch.copy(alpha = on), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        drawPath(inn, Sketch.copy(alpha = on), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

