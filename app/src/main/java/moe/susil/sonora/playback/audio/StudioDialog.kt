package moe.susil.sonora.playback.audio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.settings.BitPerfectMode
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.theme.LocalDesignTokens

@Composable
internal fun StudioDialog(close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val state by SoundStudio.state.collectAsStateWithLifecycle()
    val mode by AppSettings.bitPerfectMode.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var discover by remember { mutableStateOf(false) }
    var catalog by remember { mutableStateOf(emptyList<StudioListing>()) }
    var address by remember { mutableStateOf("") }
    var overload by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { SoundStudio.load(context) }
        while (isActive) { overload = SoundStudio.overloaded; delay(500) }
    }
    DisposableEffect(Unit) {
        onDispose { SoundStudio.endComparison() }
    }
    fun work(action: () -> String) {
        if (busy) return
        busy = true
        haptics.play(Haptic.Select)
        scope.launch {
            try {
                message = withContext(Dispatchers.IO) { action() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = "Could not load this sound. Check its format, version, checksum and GitHub URL."
            } finally { busy = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) work {
            val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { StudioModules.read(it) }
            SoundStudio.install(bytes)
            "Installed. Select it under Installed."
        }
    }
    AlertDialog(
        onDismissRequest=close,
        shape=RoundedCornerShape(LocalDesignTokens.current.sheetRadius),
        title={ Text("Sound Studio") },
        confirmButton={ TextButton(onClick=close) { Text("Done") } },
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                val module = state.module
                if (module != null) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                        Text(module.name, Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                        Switch(checked=state.enabled,onCheckedChange={ enabled ->
                            haptics.play(Haptic.Select)
                            SoundStudio.change { it.copy(enabled=enabled,comparing=false) }
                        })
                    }
                    val accent = MaterialTheme.colorScheme.primary
                    Canvas(Modifier.fillMaxWidth().height(32.dp)) {
                        val step = size.width / 48
                        for (i in 0 until 48) {
                            val height = size.height * (0.1f + 0.38f *
                                kotlin.math.abs(kotlin.math.sin(i * 0.32f + module.id.length)))
                            val x = (i + 0.5f) * step
                            drawLine(accent,Offset(x,center.y-height),Offset(x,center.y+height),step*0.48f)
                        }
                    }
                    Text(module.about)
                    module.presets.forEach { (name,values) ->
                        TextButton(enabled=!busy,onClick={ work { SoundStudio.applyPreset(values); name } }) { Text(name) }
                    }
                    if (mode != BitPerfectMode.OFF) Text("Bypassed for bit-perfect output")
                    else if (overload) Text("Bypassed due to processing load")
                    else Text("Local stereo PCM · 16–96 kHz")
                    Text("Effect mix · "+(state.amount*100).toInt()+"%")
                    Slider(value=state.amount,onValueChange={ value -> SoundStudio.preview(value) },
                        onValueChangeFinished={ SoundStudio.change { it } })
                    module.controls.forEach { control ->
                        val initial = state.values[control.id] ?: control.initial
                        var current by remember(module.id,control,initial) { mutableFloatStateOf(initial) }
                        Text(control.id+" · "+current)
                        Slider(value=current,valueRange=control.min..control.max,onValueChange={ current=it },
                            onValueChangeFinished={
                                val value=current
                                work { SoundStudio.adjust(control.id,value); "" }
                            },enabled=!busy)
                    }
                    Row {
                        TextButton(enabled=state.enabled && mode==BitPerfectMode.OFF,onClick={
                            haptics.play(Haptic.Select)
                            SoundStudio.compare()
                        }) { Text(if (state.comparing) "B · Studio" else "A · Bypass Studio") }
                        TextButton(onClick={ work { SoundStudio.reset(); "" } }) { Text("Reset") }
                    }
                    if (state.comparing) Text("Studio bypassed. Other audio settings remain active.")
                    HorizontalDivider()
                    Row {
                        TextButton(onClick={ discover=false }) { Text("Installed") }
                        TextButton(onClick={ discover=true }) { Text("Discover") }
                    }
                    if (busy) LinearProgressIndicator()
                    if (message.isNotBlank()) Text(message)
                    AnimatedVisibility(visible=discover) {
                        Column {
                            TextButton(enabled=!busy,onClick={
                                work {
                                    fun asset(name: String) = context.assets.open("studio/"+name).use { StudioModules.read(it) }
                                    val item = StudioModules.catalog(asset("sounds.json")).single()
                                    SoundStudio.install(asset("sound.json"),item)
                                    "Blue Hour installed"
                                }
                            }) { Text("Install Blue Hour · Sonora demo") }
                            Text("Compatible subset only. Use a raw GitHub sounds.json or a direct GitHub module URL.")
                            OutlinedTextField(value=address,onValueChange={ address=it.take(1024) },
                                label={ Text("GitHub URL") })
                            TextButton(enabled=!busy,onClick={
                                val url=address.trim()
                                if (url.endsWith("sounds.json")) {
                                    scope.launch {
                                        busy=true
                                        catalog=emptyList()
                                        try {
                                            catalog=withContext(Dispatchers.IO) { StudioModules.catalog(SoundStudio.download(url)) }
                                            message="Choose a module to validate and install. Only compact graphs are supported."
                                        } catch (_: Exception) { message="Could not load catalog" }
                                        finally { busy=false }
                                    }
                                } else work { SoundStudio.install(SoundStudio.download(url)); "Installed" }
                            }) { Text("Load from GitHub") }
                            TextButton(enabled=!busy,onClick={ picker.launch(arrayOf("*/*")) }) { Text("Import .lwp or sound.json") }
                            catalog.forEach { item ->
                                val old = state.installed.find { it.id==item.id }
                                val available = old==null || (!SoundStudio.builtIn(item.id) && StudioModules.newer(item.version,old.version))
                                TextButton(enabled=!busy && available,onClick={
                                    work { SoundStudio.install(SoundStudio.download(item.url),item); "Installed "+item.name }
                                }) { Text(item.name+" v"+item.version+if(old!=null && available) " · Update" else "") }
                            }
                        }
                    }
                    if (!discover) state.installed.forEach { item ->
                        Row {
                            TextButton(modifier=Modifier.weight(1f),enabled=!busy,onClick={
                                work { SoundStudio.select(item.id); "" }
                            }) { Text((if (item.id==module.id) "✓ " else "")+item.name+" · "+item.version) }
                            if (!SoundStudio.builtIn(item.id)) TextButton(enabled=!busy,onClick={
                                work { SoundStudio.remove(item.id); "Removed" }
                            }) { Text("Remove") }
                        }
                    }
                }
            }
        }
    )
}
