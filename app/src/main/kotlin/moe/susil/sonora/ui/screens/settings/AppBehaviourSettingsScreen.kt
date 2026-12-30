package moe.susil.sonora.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import moe.susil.sonora.R
import moe.susil.sonora.constants.AlbumsFromLikedSongsKey
import moe.susil.sonora.constants.DataSaverKey
import moe.susil.sonora.constants.DataSaverMobileOnlyKey
import moe.susil.sonora.constants.DisableAiFilterKey
import moe.susil.sonora.constants.HapticStrength
import moe.susil.sonora.constants.HapticStrengthKey
import moe.susil.sonora.constants.HapticsEnabledKey
import moe.susil.sonora.constants.HideUpdateNoticeKey
import moe.susil.sonora.constants.LarpLevelKey
import moe.susil.sonora.constants.LarpModeKey
import moe.susil.sonora.constants.LinkResolversKey
import moe.susil.sonora.constants.LocalSongAutoMetadataKey
import moe.susil.sonora.constants.OfflineModeKey
import moe.susil.sonora.constants.PauseSearchHistoryKey
import moe.susil.sonora.constants.ProxyEnabledKey
import moe.susil.sonora.constants.ProxyUrlKey
import moe.susil.sonora.constants.SYSTEM_DEFAULT
import moe.susil.sonora.constants.ShareToStreamingAppsKey
import moe.susil.sonora.constants.YtReportPlaysKey
import moe.susil.sonora.core.updater.saveUpdateNotificationsSetting
import moe.susil.sonora.i18n.AppLanguage
import moe.susil.sonora.i18n.activityOrNull
import moe.susil.sonora.linkresolver.ResolverConfigs
import moe.susil.sonora.ui.component.AppSwitch
import moe.susil.sonora.ui.component.HapticCue
import moe.susil.sonora.ui.component.LocalMochyHaptics
import moe.susil.sonora.ui.component.LocalZoomOutOverlayState
import moe.susil.sonora.ui.component.MochyHapticsConfig
import moe.susil.sonora.ui.component.PopupSheetHandle
import moe.susil.sonora.ui.component.PopupSheetState
import moe.susil.sonora.ui.component.SheetLabel
import moe.susil.sonora.ui.component.SheetOptionRow
import moe.susil.sonora.ui.component.sheetHandleRoom
import moe.susil.sonora.ui.screens.settings.appmanager.showSlotSheet
import moe.susil.sonora.ui.component.SettingsItem
import moe.susil.sonora.ui.component.SubSettingsScaffold
import moe.susil.sonora.ui.component.SubSettingsSearchBar
import moe.susil.sonora.ui.player.LarpLevel
import moe.susil.sonora.ui.utils.stableSystemBars
import moe.susil.sonora.utils.AiMusicFilter
import moe.susil.sonora.utils.BlockedArtists
import moe.susil.sonora.utils.AppProxy
import moe.susil.sonora.utils.rememberEnumPreference
import moe.susil.sonora.utils.rememberPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// settings > app behaviour: the app itself, its network and your library; playback and the player's looks have their own pages now
@Composable
fun AppBehaviourSettingsScreen(navController: NavController) {
    var query by remember { mutableStateOf("") }

    SubSettingsScaffold(
        title = stringResource(R.string.settings_app_behaviour),
        onBack = { navController.navigateUp() },
        searchBar = { SubSettingsSearchBar(query = query, onQueryChange = { query = it }) },
    ) {
        // larpaspriority
        SettingsSection(title = null, items = larpItems().matching(query))
        SettingsSection(stringResource(R.string.general_app_settings), generalItems().matching(query))
        SettingsSection(stringResource(R.string.settings_section_network), networkItems(navController).matching(query))
        SettingsSection(stringResource(R.string.settings_section_library_privacy), libraryItems().matching(query))
        SettingsSection(stringResource(R.string.settings_section_recommendations), recommendationItems().matching(query))
        SettingsSection(stringResource(R.string.settings_section_lyrics), lyricsItems(navController).matching(query))
        SettingsSection(stringResource(R.string.settings_section_streaming), streamingShareItems().matching(query))
        SettingsSection(stringResource(R.string.settings_section_logs), logItems().matching(query))
        SettingsSection(stringResource(R.string.settings_related), relatedItems(navController).matching(query))
        Spacer(Modifier.height(140.dp))
    }
}

// there's no limit to the larp
@Composable
private fun larpItems(): List<SettingsItem> {
    val (larping, setLarping) = rememberPreference(LarpModeKey, defaultValue = false)
    val (level, setLevel) = rememberEnumPreference(LarpLevelKey, defaultValue = LarpLevel.MAXXING)
    val overlay = LocalZoomOutOverlayState.current
    // the design's plain circle, nothing drawn in it
    val blank = remember { ColorPainter(Color.Transparent) }
    val openSheet = {
        overlay.showLarpSheet(current = level) { picked ->
            setLevel(picked)
            setLarping(true)
        }
    }
    val title = stringResource(R.string.larp_mode)
    return listOf(
        // the row opens the sheet to change level too, the switch only turns it off without asking
        SettingsItem(
            title = { Text(title) },
            highlightKey = "Larp mode",
            searchText = title,
            descriptionText = if (larping) stringResource(level.title) else null,
            icon = blank,
            iconShape = CircleShape,
            onClick = openSheet,
            trailingContent = {
                AppSwitch(checked = larping, onCheckedChange = { on -> if (on) openSheet() else setLarping(false) })
            },
        ),
    )
}

@Composable
private fun generalItems(): List<SettingsItem> {
    val context = LocalContext.current
    val overlay = LocalZoomOutOverlayState.current
    val haptics = LocalMochyHaptics.current
    val (hapticsEnabled, setHapticsEnabled) = rememberPreference(HapticsEnabledKey, defaultValue = true)
    val (preloadAnimations, setPreloadAnimations) = rememberPreference(moe.susil.sonora.constants.PreloadAnimationsKey, defaultValue = true)
    val (hapticStrength, setHapticStrength) = rememberEnumPreference(HapticStrengthKey, defaultValue = HapticStrength.GENTLE)
    val (noticeHidden, onNoticeHidden) = rememberPreference(HideUpdateNoticeKey, defaultValue = false)
    // the launch check's notification reads its own switch, so it follows this one too
    val setNoticeHidden = { hidden: Boolean ->
        onNoticeHidden(hidden)
        saveUpdateNotificationsSetting(context, !hidden)
    }
    return listOf(
        languageItem(),
        switchItem(
            key = "Preload mochy",
            title = stringResource(R.string.settings_preload_animations),
            description = stringResource(R.string.settings_preload_animations_desc),
            icon = painterResource(R.drawable.speed),
            checked = preloadAnimations,
            onCheckedChange = setPreloadAnimations,
        ),
        switchItem(
            key = "Haptics",
            title = stringResource(R.string.settings_haptics),
            description = stringResource(R.string.settings_haptics_desc),
            icon = rememberVectorPainter(Icons.Rounded.Vibration),
            checked = hapticsEnabled,
            onCheckedChange = { enabled ->
                MochyHapticsConfig.enabled = enabled
                setHapticsEnabled(enabled)
                if (enabled) haptics.preview(HapticCue.TOGGLE_ON, hapticStrength)
            },
        ),
        linkItem(
            key = "Haptic sensitivity",
            title = stringResource(R.string.settings_haptics_sensitivity),
            value = when (hapticStrength) {
                HapticStrength.GENTLE -> stringResource(R.string.settings_haptics_gentle)
                HapticStrength.STRONG -> stringResource(R.string.settings_haptics_strong)
            },
            icon = painterResource(R.drawable.sliders),
            onClick = {
                overlay.showHapticSensitivitySheet(selected = hapticStrength) { picked ->
                    MochyHapticsConfig.strength = picked
                    setHapticStrength(picked)
                    haptics.preview(HapticCue.PLAY, picked)
                }
            },
            visible = hapticsEnabled,
            isSubOption = true,
        ),
        switchItem(
            key = "Disable App Updates notice",
            title = stringResource(R.string.settings_updates_notice),
            icon = painterResource(R.drawable.update),
            checked = noticeHidden,
            onCheckedChange = setNoticeHidden,
        ),
    )
}

private fun PopupSheetState.showHapticSensitivitySheet(
    selected: HapticStrength,
    onSelect: (HapticStrength) -> Unit,
) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle {
        val navBottom = WindowInsets.stableSystemBars.asPaddingValues().calculateBottomPadding()
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = sheetHandleRoom(), bottom = 12.dp + navBottom),
        ) {
            SheetLabel(stringResource(R.string.settings_haptics_sensitivity), Modifier.padding(start = 4.dp, bottom = 4.dp))
            for (level in HapticStrength.entries) {
                val title = when (level) {
                    HapticStrength.GENTLE -> stringResource(R.string.settings_haptics_gentle)
                    HapticStrength.STRONG -> stringResource(R.string.settings_haptics_strong)
                }
                val subtitle = when (level) {
                    HapticStrength.GENTLE -> stringResource(R.string.settings_haptics_gentle_desc)
                    HapticStrength.STRONG -> stringResource(R.string.settings_haptics_strong_desc)
                }
                SheetOptionRow(
                    title = title,
                    subtitle = subtitle,
                    subtitleLines = 2,
                    onClick = {
                        onSelect(level)
                        sheet?.dismiss()
                    },
                    leading = { ChoiceMark(level == selected) },
                )
            }
        }
    }
}

// the app's own language, apart from the phone's; android 13+ keeps it in the system's per-app setting too
@Composable
private fun languageItem(): SettingsItem {
    val overlay = LocalZoomOutOverlayState.current
    val context = LocalContext.current
    val activity = remember(context) { context.activityOrNull() }
    val language = remember(context) { AppLanguage.selection(context) }
    val languageName = if (language == SYSTEM_DEFAULT) stringResource(R.string.system_default) else appLanguageNativeName(language)
    val failure = stringResource(R.string.app_language_update_failed)
    val scope = rememberCoroutineScope()
    val pick = { tag: String ->
        if (tag != language && activity != null) {
            scope.launch {
                try {
                    AppLanguage.select(activity, tag)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    Toast.makeText(context, failure, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    return SettingsItem(
        title = { Text(stringResource(R.string.app_language)) },
        highlightKey = "App language",
        descriptionText = languageName,
        searchText = stringResource(R.string.app_language),
        icon = painterResource(R.drawable.translate),
        iconShape = CircleShape,
        enabled = activity != null,
        onClick = { overlay.showAppLanguageSheet(selected = language, onSelect = { pick(it) }) },
    )
}

@Composable
private fun networkItems(navController: NavController): List<SettingsItem> {
    val (offlineMode, onOfflineModeChange) = rememberPreference(OfflineModeKey, defaultValue = false)
    val (dataSaver, onDataSaverChange) = rememberPreference(DataSaverKey, defaultValue = false)
    val (dataSaverMobileOnly, onDataSaverMobileOnlyChange) = rememberPreference(DataSaverMobileOnlyKey, defaultValue = true)
    val (proxyOn) = rememberPreference(ProxyEnabledKey, defaultValue = false)
    val (proxyAddress) = rememberPreference(ProxyUrlKey, defaultValue = "")
    return listOf(
        switchItem(
            key = "Offline mode",
            title = stringResource(R.string.settings_offline_mode),
            icon = painterResource(R.drawable.download),
            checked = offlineMode,
            onCheckedChange = onOfflineModeChange,
        ),
        // lighter streams and still covers, for metered plans; the second switch decides whether wi-fi counts too
        switchItem(
            key = "Data saver",
            title = stringResource(R.string.settings_data_saver),
            icon = rememberVectorPainter(Icons.Rounded.DataSaverOn),
            checked = dataSaver,
            onCheckedChange = onDataSaverChange,
        ),
        switchItem(
            key = "Data saver only on mobile data",
            title = stringResource(R.string.settings_data_saver_mobile),
            icon = rememberVectorPainter(Icons.Rounded.SignalCellularAlt),
            checked = dataSaverMobileOnly,
            onCheckedChange = onDataSaverMobileOnlyChange,
            subOptionOf = dataSaver,
        ),
        linkItem(
            key = "Proxy",
            title = stringResource(R.string.proxy),
            value = if (proxyOn && AppProxy.parseAddress(proxyAddress) != null) {
                stringResource(R.string.proxy_status_on, proxyAddress)
            } else {
                stringResource(R.string.proxy_status_off)
            },
            icon = painterResource(R.drawable.wifi_proxy),
            onClick = { navController.navigate(ProxySettingsRoute) },
        ),
    )
}

@Composable
private fun libraryItems(): List<SettingsItem> {
    val (albumsFromLikes, onAlbumsFromLikesChange) = rememberPreference(AlbumsFromLikedSongsKey, defaultValue = false)
    val (autoMetadata, onAutoMetadataChange) = rememberPreference(LocalSongAutoMetadataKey, defaultValue = true)
    val (pauseSearchHistory, onPauseSearchHistoryChange) = rememberPreference(PauseSearchHistoryKey, defaultValue = false)
    val (reportPlays, onReportPlaysChange) = rememberPreference(YtReportPlaysKey, defaultValue = true)
    return listOf(
        switchItem(
            key = "Albums from liked songs",
            title = stringResource(R.string.settings_albums_from_likes),
            icon = painterResource(R.drawable.album),
            checked = albumsFromLikes,
            onCheckedChange = onAlbumsFromLikesChange,
        ),
        switchItem(
            key = "Local song auto metadata",
            title = stringResource(R.string.settings_local_auto_metadata),
            icon = painterResource(R.drawable.cached),
            checked = autoMetadata,
            onCheckedChange = onAutoMetadataChange,
        ),
        switchItem(
            key = "Pause search history",
            title = stringResource(R.string.pause_search_history),
            icon = painterResource(R.drawable.history),
            checked = pauseSearchHistory,
            onCheckedChange = onPauseSearchHistoryChange,
        ),
        // the same switch as sync's youtube history one, signed out it still counts the play
        switchItem(
            key = "Count plays on YouTube views",
            title = stringResource(R.string.settings_youtube_plays),
            icon = painterResource(R.drawable.trending_up),
            checked = reportPlays,
            onCheckedChange = onReportPlaysChange,
        ),
    )
}

// what youtube suggests on its own (home, radio, autoplay) can leave out ai-made music, and the artists you marked as ai are listed to take back
@Composable
private fun recommendationItems(): List<SettingsItem> {
    // the setting stores the filter being switched off, so it's on until someone turns it off
    val (aiFilterOff, setAiFilterOff) = rememberPreference(DisableAiFilterKey, defaultValue = false)
    val overlay = LocalZoomOutOverlayState.current
    val changes by AiMusicFilter.changes.collectAsState()
    val markedCount = remember(changes) { AiMusicFilter.artists.size }
    val blockedChanges by BlockedArtists.changes.collectAsState()
    val blockedCount = remember(blockedChanges) { BlockedArtists.artists.size }
    val title = stringResource(R.string.settings_hide_ai_music)
    return listOf(
        SettingsItem(
            title = { Text(title) },
            highlightKey = "Hide AI music",
            searchText = title,
            descriptionText = stringResource(R.string.settings_hide_ai_music_desc),
            icon = painterResource(R.drawable.sparks),
            iconShape = CircleShape,
            onClick = { setAiFilterOff(!aiFilterOff) },
            trailingContent = { AppSwitch(checked = !aiFilterOff, onCheckedChange = { on -> setAiFilterOff(!on) }) },
        ),
        linkItem(
            key = "Artists you marked as AI",
            title = stringResource(R.string.settings_ai_artists),
            value = if (markedCount == 0) {
                stringResource(R.string.settings_ai_artists_none)
            } else {
                pluralStringResource(R.plurals.settings_ai_artists_count, markedCount, markedCount)
            },
            icon = painterResource(R.drawable.artist),
            onClick = { overlay.showAiArtistsSheet() },
            visible = !aiFilterOff,
            isSubOption = true,
        ),
        linkItem(
            key = "Blocked artists",
            title = stringResource(R.string.blocked_artists_title),
            value = if (blockedCount == 0) {
                stringResource(R.string.settings_ai_artists_none)
            } else {
                pluralStringResource(R.plurals.settings_ai_artists_count, blockedCount, blockedCount)
            },
            icon = painterResource(R.drawable.block),
            onClick = { overlay.showBlockedArtistsSheet() },
        ),
    )
}

// the "Share to streaming apps" row and the resolvers behind it; the resolvers row only shows while the feature is on
@Composable
private fun streamingShareItems(): List<SettingsItem> {
    val (enabled, setEnabled) = rememberPreference(ShareToStreamingAppsKey, defaultValue = false)
    val (stored, setStored) = rememberPreference(LinkResolversKey, defaultValue = "")
    val overlay = LocalZoomOutOverlayState.current
    val resolvers = remember(stored) { ResolverConfigs.decode(stored) }
    val title = stringResource(R.string.settings_share_streaming_title)
    val resolversTitle = stringResource(R.string.settings_link_resolvers_title)
    return listOf(
        SettingsItem(
            title = { Text(title) },
            highlightKey = "Share to streaming apps",
            searchText = title,
            descriptionText = stringResource(R.string.settings_share_streaming_desc),
            icon = painterResource(R.drawable.link),
            iconShape = CircleShape,
            onClick = { setEnabled(!enabled) },
            trailingContent = { AppSwitch(checked = enabled, onCheckedChange = setEnabled) },
        ),
        SettingsItem(
            title = { Text(resolversTitle) },
            highlightKey = "Link resolvers",
            searchText = resolversTitle,
            descriptionText = stringResource(R.string.settings_link_resolvers_desc, resolvers.count { it.enabled }, resolvers.size),
            icon = rememberVectorPainter(Icons.AutoMirrored.Rounded.Sort),
            iconShape = CircleShape,
            isVisible = enabled,
            isSubOption = true,
            onClick = { overlay.showLinkResolversSheet(resolvers) { setStored(ResolverConfigs.encode(it)) } },
        ),
    )
}

// the lyrics sources are the app graph's lyrics slot: the row opens its sheet, where the order and who wins are set
@Composable
private fun lyricsItems(navController: NavController): List<SettingsItem> {
    val appManager: moe.susil.sonora.viewmodels.AppManagerViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val slots by appManager.slots.collectAsState()
    val overlay = LocalZoomOutOverlayState.current
    val lyrics = slots[moe.susil.sonora.modules.graph.Slot.Lyrics]
    val title = stringResource(R.string.settings_lyrics_sources)
    return listOf(
        SettingsItem(
            title = { Text(title) },
            highlightKey = "Override lyrics sorting",
            searchText = title,
            descriptionText = lyrics?.rows?.firstOrNull { !it.paused }?.name,
            icon = rememberVectorPainter(Icons.AutoMirrored.Rounded.Sort),
            iconShape = CircleShape,
            onClick = {
                overlay.showSlotSheet(
                    moe.susil.sonora.modules.graph.Slot.Lyrics,
                    appManager,
                    onOpenModule = { id -> navController.navigate(moe.susil.sonora.ui.screens.settings.modules.moduleRoute(id)) },
                    onOpenGraph = { navController.navigate(moe.susil.sonora.ui.screens.settings.appmanager.appManagerRoute(moe.susil.sonora.modules.graph.Slot.Lyrics)) },
                )
            },
        ),
    )
}

// chy'logs opens in its own process, the same screen the launcher's long press opens
@Composable
private fun logItems(): List<SettingsItem> {
    val context = LocalContext.current
    return listOf(
        linkItem(
            key = "Chy'Logs",
            title = stringResource(R.string.chylog_title),
            icon = painterResource(R.drawable.shortcut_chylog),
            onClick = {
                context.startActivity(android.content.Intent(context, moe.susil.sonora.ui.screens.chylog.ChyLogsActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            },
        ),
    )
}

// most of what used to sit here moved to its own page, these keep it a tap away for anyone who still looks here
@Composable
private fun relatedItems(navController: NavController): List<SettingsItem> = listOf(
    linkItem(
        key = "Playback page",
        title = stringResource(R.string.settings_playback_category),
        icon = painterResource(R.drawable.play),
        onClick = { navController.navigate(PlaybackSettingsRoute) },
    ),
    linkItem(
        key = "Now playing page",
        title = stringResource(R.string.settings_now_playing),
        icon = painterResource(R.drawable.lyrics),
        onClick = { navController.navigate(NowPlayingSettingsRoute) },
    ),
)
