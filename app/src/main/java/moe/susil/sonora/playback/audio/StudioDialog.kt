package moe.susil.sonora.playback.audio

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

    Dialog(onDismissRequest=close, properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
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
                        Text("Sound Studio",style=MaterialTheme.typography.headlineSmall)
                        Text(output.deviceName.ifBlank { "System output" },
                            style=MaterialTheme.typography.bodySmall,
                            color=MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    TextButton(onClick=close) { Text("Done") }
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
        }
    }
}
