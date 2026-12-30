package moe.susil.sonora.ui.screens.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.res.pluralStringResource
import kotlin.math.roundToInt
import androidx.navigation.NavController
import moe.susil.sonora.R
import moe.susil.sonora.constants.DontSkipOnFailureKey
import moe.susil.sonora.constants.MixWithOtherAppsKey
import moe.susil.sonora.constants.PauseOnMute
import moe.susil.sonora.constants.PreloadModulesKey
import moe.susil.sonora.constants.PreloadAheadKey
import moe.susil.sonora.constants.PreloadSecondsKey
import moe.susil.sonora.constants.PreloadSecondsDefault
import moe.susil.sonora.constants.PreloadSecondsMin
import moe.susil.sonora.constants.PreloadSecondsMax
import moe.susil.sonora.constants.PreloadAheadMax
import moe.susil.sonora.constants.PreloadWholeSong
import moe.susil.sonora.constants.PreloadWholeSongKey
import moe.susil.sonora.constants.PersistentQueueKey
import moe.susil.sonora.constants.PersistentShuffleAcrossQueuesKey
import moe.susil.sonora.constants.ResumeOnBluetoothConnectKey
import moe.susil.sonora.constants.SkipSilenceKey
import moe.susil.sonora.constants.StopPlaybackOnTaskRemovedKey
import moe.susil.sonora.constants.StreamFailureTimeoutKey
import moe.susil.sonora.ui.component.DefaultPlayerSeekBarSlider
import moe.susil.sonora.ui.screens.audiolab.LabSegmented
import moe.susil.sonora.ui.component.SettingsItem
import moe.susil.sonora.ui.component.LazySubSettingsScaffold
import moe.susil.sonora.ui.component.SettingsHighlight
import moe.susil.sonora.ui.component.SubSettingsSearchBar
import moe.susil.sonora.ui.screens.settings.appmanager.showSlotSheet
import moe.susil.sonora.ui.theme.CircleShape
import moe.susil.sonora.utils.rememberEnumPreference
import moe.susil.sonora.utils.rememberPreference

const val PlaybackSettingsRoute = "playback_settings"

// settings > playback: how music keeps going, shares the speaker, and what happens when a song won't load
@Composable
fun PlaybackSettingsScreen(navController: NavController) {
    var query by remember { mutableStateOf("") }

    // search links need the requested row laid out immediately so it can scroll into view
    val revealRow = remember { SettingsHighlight.pending != null }
    LazySubSettingsScaffold(
        title = stringResource(R.string.settings_playback_category),
        onBack = { navController.navigateUp() },
        searchBar = { SubSettingsSearchBar(query = query, onQueryChange = { query = it }) },
    ) {
        //main playback settings.
        item("listening") {
            SettingsSection(stringResource(R.string.settings_section_listening), (listeningItems() + upNextItems(navController)).matching(query))
            if (revealRow) PlaybackExtras(navController, query)
        }
        if (!revealRow) item("extras") { PlaybackExtras(navController, query) }
        item("footer") { Spacer(Modifier.height(140.dp)) }
    }
}

@Composable
private fun PlaybackExtras(navController: NavController, query: String) {
    SettingsSection(stringResource(R.string.settings_section_preload), preloadItems().matching(query))
    SettingsSection(stringResource(R.string.settings_section_failures), failureItems().matching(query))
    SettingsSection(stringResource(R.string.settings_related), relatedItems(navController).matching(query))
}

// where up next comes from once the queue runs out: the app graph's queue slot, in its sheet
@Composable
private fun upNextItems(navController: NavController): List<SettingsItem> {
    val appManager: moe.susil.sonora.viewmodels.AppManagerViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val slots by appManager.slots.collectAsState()
    val overlay = moe.susil.sonora.ui.component.LocalZoomOutOverlayState.current
    val queue = slots[moe.susil.sonora.modules.graph.Slot.Queue]
    val queueMoodsSupported by moe.susil.sonora.backend.CatalogBackend.queueMoodsSupported.collectAsState()
    val queueMoodsEnabled by moe.susil.sonora.backend.CatalogBackend.queueMoodsEnabled.collectAsState()
    return buildList {
        add(
            linkItem(
                key = "Up next from",
                title = stringResource(R.string.settings_up_next_from),
                value = if (queue?.live == false) stringResource(R.string.stack_off) else queue?.rows?.firstOrNull { !it.paused && it.usable }?.name.orEmpty(),
                icon = painterResource(R.drawable.queue_music),
                onClick = {
                    overlay.showSlotSheet(
                        moe.susil.sonora.modules.graph.Slot.Queue,
                        appManager,
                        onOpenModule = { id -> navController.navigate(moe.susil.sonora.ui.screens.settings.modules.moduleRoute(id)) },
                        onOpenGraph = { navController.navigate(moe.susil.sonora.ui.screens.settings.appmanager.appManagerRoute(moe.susil.sonora.modules.graph.Slot.Queue)) },
                    )
                },
            ),
        )
        if (queueMoodsSupported) {
            add(
                switchItem(
                    key = "Queue moods",
                    title = stringResource(R.string.playback_queue_moods),
                    description = stringResource(R.string.playback_queue_moods_desc),
                    icon = painterResource(R.drawable.discover_tune),
                    checked = queueMoodsEnabled,
                    onCheckedChange = { moe.susil.sonora.backend.CatalogBackend.setQueueMoodsEnabled(it) },
                ),
            )
        }
    }
}

@Composable
private fun listeningItems(): List<SettingsItem> {
    val (stopOnTaskRemoved, onStopOnTaskRemoved) = rememberPreference(StopPlaybackOnTaskRemovedKey, defaultValue = false)
    val (mixWithOtherApps, onMixWithOtherAppsChange) = rememberPreference(MixWithOtherAppsKey, defaultValue = false)
    val (resumeOnBluetooth, onResumeOnBluetoothChange) = rememberPreference(ResumeOnBluetoothConnectKey, defaultValue = false)
    val (pauseOnMute, onPauseOnMuteChange) = rememberPreference(PauseOnMute, defaultValue = false)
    val (persistentQueue, onPersistentQueueChange) = rememberPreference(PersistentQueueKey, defaultValue = true)
    val (persistentShuffle, onPersistentShuffleChange) = rememberPreference(PersistentShuffleAcrossQueuesKey, defaultValue = true)
    val (skipSilence, onSkipSilenceChange) = rememberPreference(SkipSilenceKey, defaultValue = false)
    val context = LocalContext.current
    val batteryScope = rememberCoroutineScope()
    // asked again on the way back from android's prompt, so the row leaves once it's allowed
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        batteryScope.launch { refreshPlaybackBatteryStatus(context) }
    }
    return listOf(
        switchItem(
            key = "Keep playing even when closed",
            title = stringResource(R.string.playback_keep_playing),
            icon = painterResource(R.drawable.clear_all),
            checked = !stopOnTaskRemoved,
            onCheckedChange = { onStopOnTaskRemoved(!it) },
        ),
        // realme, oppo and xiaomi close a swiped away app even mid song unless it's let off battery optimisation
        linkItem(
            key = "Let Mochy run in the background",
            title = stringResource(R.string.playback_run_in_background),
            value = stringResource(R.string.playback_run_in_background_desc),
            icon = rememberVectorPainter(Icons.Rounded.BatteryChargingFull),
            onClick = { askToRunInBackground(context) },
            visible = !stopOnTaskRemoved && !batteryUnrestricted,
            isSubOption = true,
        ),
        switchItem(
            key = "Play alongside other apps",
            title = stringResource(R.string.playback_mix_other_apps),
            icon = painterResource(R.drawable.volume_up),
            checked = mixWithOtherApps,
            onCheckedChange = onMixWithOtherAppsChange,
        ),
        switchItem(
            key = "Resume on Bluetooth connection",
            title = stringResource(R.string.playback_resume_bluetooth),
            icon = painterResource(R.drawable.bluetooth),
            checked = resumeOnBluetooth,
            onCheckedChange = onResumeOnBluetoothChange,
        ),
        switchItem(
            key = "Pause when muted",
            title = stringResource(R.string.pause_music_when_media_is_muted),
            icon = painterResource(R.drawable.volume_off),
            checked = pauseOnMute,
            onCheckedChange = onPauseOnMuteChange,
        ),
        switchItem(
            key = "Save Player's last state",
            title = stringResource(R.string.playback_save_state),
            icon = painterResource(R.drawable.cached),
            checked = persistentQueue,
            onCheckedChange = onPersistentQueueChange,
        ),
        // shuffle stays on from one playlist to the next, like spotify, until it's turned off
        switchItem(
            key = "Keep shuffle on",
            title = stringResource(R.string.settings_persistent_shuffle),
            icon = painterResource(R.drawable.shuffle),
            checked = persistentShuffle,
            onCheckedChange = onPersistentShuffleChange,
        ),
        switchItem(
            key = "Skip Silence",
            title = stringResource(R.string.playback_skip_silence),
            icon = painterResource(R.drawable.skip_next),
            checked = skipSilence,
            onCheckedChange = onSkipSilenceChange,
        ),
    )
}

// check from the settings grid so the battery row doesn't push other rows down mid transition
private var batteryUnrestricted by mutableStateOf(true)

internal suspend fun refreshPlaybackBatteryStatus(context: Context) {
    batteryUnrestricted = withContext(Dispatchers.IO) {
        context.getSystemService<PowerManager>()?.isIgnoringBatteryOptimizations(context.packageName) != false
    }
}

// android's own allow prompt first, then the battery list or the app's page on phones that hide it
@SuppressLint("BatteryLife")
private fun askToRunInBackground(context: Context) {
    val app = Uri.parse("package:${context.packageName}")
    val tries = listOf(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app),
    )
    for (intent in tries) {
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}

// getting the next songs ready ahead of time, docs/notes/preloading.md has how it works; mobile data takes one song and half the seconds by itself
@Composable
private fun preloadItems(): List<SettingsItem> {
    val (modules, onModulesChange) = rememberPreference(PreloadModulesKey, defaultValue = true)
    val (wholeSong, onWholeSongChange) = rememberEnumPreference(PreloadWholeSongKey, defaultValue = PreloadWholeSong.OFF)
    val (songs, onSongsChange) = rememberPreference(PreloadAheadKey, defaultValue = 1)
    val (seconds, onSecondsChange) = rememberPreference(PreloadSecondsKey, defaultValue = PreloadSecondsDefault)
    return listOf(
        switchItem(
            key = "Preload from modules",
            title = stringResource(R.string.settings_preload_modules),
            icon = painterResource(R.drawable.download),
            checked = modules,
            onCheckedChange = onModulesChange,
        ),
        SettingsItem(
            title = { Text(stringResource(R.string.settings_preload_whole)) },
            highlightKey = "Whole next song",
            searchText = stringResource(R.string.settings_preload_whole),
            description = {
                LabSegmented(
                    options = listOf(
                        stringResource(R.string.settings_preload_whole_off),
                        stringResource(R.string.settings_preload_whole_wifi),
                        stringResource(R.string.settings_preload_whole_always),
                    ),
                    selectedIndex = wholeSong.ordinal,
                    onSelect = { onWholeSongChange(PreloadWholeSong.entries[it]) },
                    modifier = Modifier.padding(top = 8.dp),
                )
            },
            icon = painterResource(R.drawable.music_note),
            iconShape = CircleShape,
        ),
        SettingsItem(
            title = { ValueTitle(stringResource(R.string.settings_preload_ahead), pluralStringResource(R.plurals.settings_blend_ahead_value, songs, songs)) },
            highlightKey = "Songs ahead",
            searchText = stringResource(R.string.settings_preload_ahead),
            description = {
                DefaultPlayerSeekBarSlider(
                    value = songs.toFloat(),
                    onValueChange = { onSongsChange(it.roundToInt().coerceIn(1, PreloadAheadMax)) },
                    valueRange = 1f..PreloadAheadMax.toFloat(),
                    steps = PreloadAheadMax - 2,
                    modifier = Modifier.padding(top = 8.dp),
                )
            },
            icon = painterResource(R.drawable.queue_music),
            iconShape = CircleShape,
        ),
        SettingsItem(
            title = { ValueTitle(stringResource(R.string.settings_preload_seconds), stringResource(R.string.settings_seconds_short, seconds)) },
            highlightKey = "Seconds ahead",
            searchText = stringResource(R.string.settings_preload_seconds),
            description = {
                DefaultPlayerSeekBarSlider(
                    value = seconds.toFloat(),
                    onValueChange = { onSecondsChange((it / 5f).roundToInt() * 5) },
                    valueRange = PreloadSecondsMin.toFloat()..PreloadSecondsMax.toFloat(),
                    steps = (PreloadSecondsMax - PreloadSecondsMin) / 5 - 1,
                    modifier = Modifier.padding(top = 8.dp),
                )
            },
            icon = painterResource(R.drawable.speed),
            iconShape = CircleShape,
        ),
    )
}

@Composable
private fun failureItems(): List<SettingsItem> {
    val (dontSkipOnFailure, onDontSkipOnFailureChange) = rememberPreference(DontSkipOnFailureKey, defaultValue = false)
    val (failureTimeout, onFailureTimeoutChange) = rememberPreference(StreamFailureTimeoutKey, defaultValue = 6)
    return listOf(
        switchItem(
            key = "Don't skip on failure",
            title = stringResource(R.string.settings_dont_skip_failure),
            icon = painterResource(R.drawable.skip_next),
            checked = dontSkipOnFailure,
            onCheckedChange = onDontSkipOnFailureChange,
        ),
        SettingsItem(
            title = { ValueTitle(stringResource(R.string.settings_skip_timeout), stringResource(R.string.settings_seconds_short, failureTimeout)) },
            highlightKey = "Skip timeout failure",
            searchText = stringResource(R.string.settings_skip_timeout),
            description = {
                DefaultPlayerSeekBarSlider(
                    value = failureTimeout.toFloat(),
                    onValueChange = { onFailureTimeoutChange(it.toInt()) },
                    valueRange = 5f..20f,
                    steps = 14,
                    modifier = Modifier.padding(top = 8.dp),
                )
            },
            icon = painterResource(R.drawable.speed),
            iconShape = CircleShape,
            isVisible = !dontSkipOnFailure,
            isSubOption = true,
        ),
    )
}

// the sound side of playback lives in audio lab, these take people there
@Composable
private fun relatedItems(navController: NavController): List<SettingsItem> = listOf(
    linkItem(
        key = "Transition crossfade",
        title = stringResource(R.string.transition_title),
        icon = painterResource(R.drawable.linear_scale),
        onClick = { navController.navigate("crossmix_settings") },
    ),
    linkItem(
        key = "Audio Pass output usb dac",
        title = stringResource(R.string.audiopass_hub_title),
        icon = rememberVectorPainter(Icons.Rounded.GraphicEq),
        onClick = { navController.navigate("audio_pass") },
    ),
)
