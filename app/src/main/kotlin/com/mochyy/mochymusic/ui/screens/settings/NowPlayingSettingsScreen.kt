package com.mochyy.mochymusic.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.SheetLabel
import com.mochyy.mochymusic.ui.component.SheetOptionRow
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import com.mochyy.mochymusic.constants.PlayerEndTimestamp
import com.mochyy.mochymusic.constants.PlayerEndTimestampKey
import com.mochyy.mochymusic.constants.PlayerStatusBarDefault
import com.mochyy.mochymusic.constants.PlayerStatusBarKey
import com.mochyy.mochymusic.constants.SonoraRemainingKey
import com.mochyy.mochymusic.constants.SonoraStatusKey
import com.mochyy.mochymusic.ui.player.PlayerAudioDisplay
import com.mochyy.mochymusic.ui.player.rememberSonoraAudioDisplay
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.CanvasBestQualityKey
import com.mochyy.mochymusic.constants.CanvasThumbnailAnimationKey
import com.mochyy.mochymusic.constants.CanvasWifiOnlyKey
import com.mochyy.mochymusic.constants.DisableVideoAutoplayKey
import com.mochyy.mochymusic.constants.KeepCanvasesKey
import com.mochyy.mochymusic.constants.IslandLyricsLeadKey
import com.mochyy.mochymusic.constants.NotificationLyricsKey
import com.mochyy.mochymusic.constants.LyricsHighBloomKey
import com.mochyy.mochymusic.constants.LyricsSoftLightKey
import com.mochyy.mochymusic.constants.LyricsMotionStyle
import com.mochyy.mochymusic.constants.LyricsMotionStyleKey
import com.mochyy.mochymusic.constants.LyricsRomanizeAsMainKey
import com.mochyy.mochymusic.constants.PlayVideoBackgroundKey
import com.mochyy.mochymusic.constants.ShowFormatBadgeKey
import com.mochyy.mochymusic.constants.ShowFormatSampleRateKey
import com.mochyy.mochymusic.constants.StudioForVideosKey
import com.mochyy.mochymusic.constants.SyncLyricsToVideoKey
import com.mochyy.mochymusic.constants.VideoQuality
import com.mochyy.mochymusic.constants.VideoQualityKey
import com.mochyy.mochymusic.constants.YouTubeCaptionTranslationKey
import com.mochyy.mochymusic.constants.YtVideoBackgroundLyricsSyncKey
import com.mochyy.mochymusic.floating.rememberFloatingLyricsSwitch
import com.mochyy.mochymusic.playback.islandLyricsSupported
import com.mochyy.mochymusic.playback.rememberIslandLyricsSwitch
import com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState
import com.mochyy.mochymusic.ui.screens.settings.appmanager.showSlotSheet
import com.mochyy.mochymusic.ui.component.DefaultPlayerSeekBarSlider
import com.mochyy.mochymusic.ui.component.SettingsHighlight
import com.mochyy.mochymusic.ui.component.SettingsItem
import com.mochyy.mochymusic.ui.component.SubSettingsScaffold
import com.mochyy.mochymusic.ui.component.SubSettingsSearchBar
import com.mochyy.mochymusic.ui.player.SoftLightSupported
import com.mochyy.mochymusic.ui.player.forgetKeptCanvases
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.utils.hyperIslandProtocol
import com.mochyy.mochymusic.constants.SonoraTheme
import com.mochyy.mochymusic.constants.SonoraThemeKey
import com.mochyy.mochymusic.constants.PlaylistStyle
import com.mochyy.mochymusic.constants.PlaylistStyleKey
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import kotlinx.coroutines.launch

const val NowPlayingSettingsRoute = "now_playing_settings"

// what customize answers to when a search or the related row asks for its top bar card
const val TopBarHighlightKey = "Top Bar on player"

// the same for its bottom bar card
const val BottomBarHighlightKey = "Bottom Bar on player"

const val LyricsSettingsRoute = "lyrics_settings"

@Composable
fun LyricsSettingsScreen(navController: NavController) {
    val (style) = rememberEnumPreference(com.mochyy.mochymusic.constants.PlayerStyleKey, com.mochyy.mochymusic.constants.PlayerStyle.FLAGSHIP)
    val sonora = !com.mochyy.mochymusic.ui.utils.isTvLayout() && style == com.mochyy.mochymusic.constants.PlayerStyle.SONORA
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    SubSettingsScaffold(
        title = stringResource(R.string.settings_section_lyrics),
        onBack = { navController.navigateUp() },
        searchBar = { SubSettingsSearchBar(query = query, onQueryChange = { query = it }) },
    ) {
        SettingsSection(title = null, items = lyricsSourceItems(navController).matching(query))
        if (sonora) SettingsSection(stringResource(R.string.sonora_style_name), (listOf(
            sonoraToggle(com.mochyy.mochymusic.constants.SonoraPreviewKey, true, R.string.sonora_preview, "SonoraPreviewKey"),
            sonoraToggle(com.mochyy.mochymusic.constants.SonoraLyricsKey, true, R.string.sonora_lyrics, "SonoraLyrics"),
        ) + sonoraReadingItems()).matching(query))
        SettingsSection(stringResource(R.string.settings_section_lyrics), lyricsItems(sonora, navController).matching(query))
        Spacer(Modifier.height(140.dp))
    }
}

// settings > now playing: what the open player shows around the song, its badge, lyrics, videos and canvas
@Composable
fun NowPlayingSettingsScreen(navController: NavController) {
    val (playerStyle) = rememberEnumPreference(com.mochyy.mochymusic.constants.PlayerStyleKey, com.mochyy.mochymusic.constants.PlayerStyle.FLAGSHIP)
    val sonora = !com.mochyy.mochymusic.ui.utils.isTvLayout() && playerStyle == com.mochyy.mochymusic.constants.PlayerStyle.SONORA
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }

    SubSettingsScaffold(
        title = stringResource(R.string.settings_now_playing),
        onBack = { navController.navigateUp() },
        searchBar = { SubSettingsSearchBar(query = query, onQueryChange = { query = it }) },
    ) {
        var previewOpen by remember { mutableStateOf(false) }
        val appearance = playerAppearanceLinks(navController) + if (sonora) {
            sonoraItems() + linkItem(
                key = "Sonora player preview",
                title = stringResource(R.string.preview),
                value = stringResource(R.string.sonora_style_name),
                icon = painterResource(R.drawable.play),
                onClick = { previewOpen = !previewOpen },
            )
        } else emptyList()
        val visibleAppearance = appearance.matching(query)
        SettingsSection(stringResource(R.string.sonora_appearance_section), visibleAppearance)
        if (previewOpen && visibleAppearance.any { it.highlightKey == "Sonora player preview" }) {
            SettingsPlayerPreview()
        }
        val controls = playerItems(navController) +
            (if (sonora) sonoraControls() else emptyList()) +
            (if (playerStyle.flagshipFamily) displayItems(sonora) else emptyList())
        SettingsSection(stringResource(R.string.sonora_controls_section), controls.matching(query))
        SettingsSection(stringResource(R.string.settings_section_videos), videoItems().matching(query))
        SettingsSection(stringResource(R.string.settings_section_canvas), canvasItems(navController).matching(query))
        SettingsSection(stringResource(R.string.settings_related), relatedItems(navController, playerStyle.flagshipFamily).matching(query))
        Spacer(Modifier.height(140.dp))
    }
}

// Compose the same still as Player Studio only while requested. The outer hit target
// lets vertical drags reach Settings without sending taps to the transport underneath.
@Composable
private fun SettingsPlayerPreview() {
    val connection = com.mochyy.mochymusic.LocalPlayerConnection.current
    val track = connection?.uiState?.trackInfo?.collectAsState()?.value
    if (track == null || track.mediaId.isNullOrBlank()) {
        Text(stringResource(R.string.customise_play_first), modifier = Modifier.padding(20.dp))
        return
    }
    val description = stringResource(R.string.preview) + " · " + track.title
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val width = 380.dp
        val height = 820.dp
        val scale = minOf(0.4f, maxWidth / width)
        Box(
            modifier = Modifier.size(width * scale, height * scale)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
                .clearAndSetSemantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.requiredSize(width, height).graphicsLayer {
                scaleX = scale
                scaleY = scale
            }) {
                com.mochyy.mochymusic.ui.player.studio.SonoraStylePreview()
            }
            Box(Modifier.matchParentSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent() }
            })
        }
    }
}

@Composable
private fun playerItems(navController: NavController): List<SettingsItem> {
    val (detailStyle) = rememberEnumPreference(PlaylistStyleKey, PlaylistStyle.CLASSIC)
    return listOf(
        linkItem(
            key = "Sonora full screen detail artwork",
            title = stringResource(R.string.sonora_detail_art),
            value = stringResource(detailStyle.labelRes),
            icon = painterResource(R.drawable.palette),
            onClick = {
                SettingsHighlight.pending = "Playlist styles"
                navController.navigate("customisation_settings")
            },
        ),
        sonoraToggle(com.mochyy.mochymusic.constants.KeepScreenOn, false, R.string.keep_screen_on_when_player_is_expanded, "SonoraKeepScreenOn"),
    )
}

@Composable
private fun displayItems(sonora: Boolean): List<SettingsItem> {
    val (formatSampleRate, onFormatSampleRateChange) = rememberPreference(ShowFormatSampleRateKey, defaultValue = true)
    val (formatBadge, onFormatBadgeChange) = rememberPreference(ShowFormatBadgeKey, defaultValue = true)
    val (display, setDisplay) = rememberSonoraAudioDisplay()
    val titleVisible = if (sonora) display == PlayerAudioDisplay.TITLE else formatBadge
    val (statusShown, setStatusShown) = rememberPreference(PlayerStatusBarKey, defaultValue = PlayerStatusBarDefault)
    val (timestamp, setTimestamp) = rememberEnumPreference(PlayerEndTimestampKey, defaultValue = PlayerEndTimestamp.END_TIME)
    return listOf(
        if (sonora) sonoraToggle(SonoraStatusKey, true, R.string.sonora_status, "SonoraStatusKey")
        else switchItem(
            key = TopBarHighlightKey,
            title = stringResource(R.string.sonora_status),
            icon = painterResource(R.drawable.tune),
            checked = !statusShown,
            onCheckedChange = { setStatusShown(!it) },
        ),
        if (sonora) sonoraToggle(SonoraRemainingKey, true, R.string.sonora_remaining, "SonoraRemainingKey")
        else switchItem(
            key = "Remaining time",
            title = stringResource(R.string.sonora_remaining),
            icon = painterResource(R.drawable.speed),
            checked = timestamp == PlayerEndTimestamp.TIME_LEFT,
            onCheckedChange = { setTimestamp(if (it) PlayerEndTimestamp.TIME_LEFT else PlayerEndTimestamp.END_TIME) },
        ),
        if (sonora) audioLocationItem(display, setDisplay) else switchItem(
            key = "Audio format badge",
            title = stringResource(R.string.appearance_format_badge),
            icon = painterResource(R.drawable.graphic_eq),
            checked = formatBadge,
            onCheckedChange = onFormatBadgeChange,
        ),
        switchItem(
            key = "Show sample rate",
            title = stringResource(R.string.appearance_sample_rate),
            icon = painterResource(R.drawable.speed),
            checked = formatSampleRate,
            onCheckedChange = onFormatSampleRateChange,
            visible = titleVisible,
            subOptionOf = titleVisible,
        ),
    )
}

private fun <T> PopupSheetState.showPlayerChoices(
    title: String,
    choices: Map<T, String>,
    selected: T,
    select: (T) -> Unit,
) {
    var handle: PopupSheetHandle? = null
    handle = showWithHandle(tag = "player-choice:$title") {
        val bottom = WindowInsets.stableSystemBars.asPaddingValues().calculateBottomPadding()
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(top = sheetHandleRoom(), bottom = 12.dp + bottom),
        ) {
            SheetLabel(title, Modifier.padding(start = 4.dp, bottom = 4.dp))
            choices.forEach { (option, label) ->
                SheetOptionRow(
                    title = label,
                    leading = { ChoiceMark(option == selected) },
                    onClick = {
                        select(option)
                        handle?.dismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun audioLocationItem(display: PlayerAudioDisplay, select: (PlayerAudioDisplay) -> Unit): SettingsItem {
    val overlay = LocalZoomOutOverlayState.current
    val context = LocalContext.current
    val label = stringResource(R.string.appearance_format_badge)
    return SettingsItem(
        title = { Text(label) },
        highlightKey = "Audio format badge",
        isSubOption = true,
        descriptionText = stringResource(display.label),
        searchText = label + " " + stringResource(R.string.sonora_stats),
        icon = painterResource(R.drawable.graphic_eq),
        iconShape = CircleShape,
        onClick = {
            val options = PlayerAudioDisplay.entries.associateWith { context.getString(it.label) }
            overlay.showPlayerChoices(label, options, display, select)
        },
    )
}

@Composable
private fun lyricChoice(
    key: String,
    title: String,
    preference: androidx.datastore.preferences.core.Preferences.Key<Int>,
    choices: Map<Int, String>,
): SettingsItem {
    val (value, change) = rememberPreference(preference, 0)
    val overlay = LocalZoomOutOverlayState.current
    return linkItem(
        key = key,
        title = title,
        value = choices[value] ?: choices.getValue(0),
        icon = painterResource(R.drawable.lyrics),
        onClick = { overlay.showPlayerChoices(title, choices, value, change) },
    )
}

@Composable
private fun sonoraReadingItems(): List<SettingsItem> {
    val (enabled) = rememberPreference(com.mochyy.mochymusic.constants.SonoraLyricsKey, true)
    if (!enabled) return emptyList()
    val (motion) = rememberPreference(com.mochyy.mochymusic.constants.SonoraMotionKey, true)
    val (words, changeWords) = rememberPreference(com.mochyy.mochymusic.constants.SonoraWordHighlightKey, true)
    val (backing, changeBacking) = rememberPreference(com.mochyy.mochymusic.constants.SonoraBackingHighlightKey, true)
    val animated = motion && com.mochyy.mochymusic.ui.utils.AppMotion.enabled
    return listOf(
        lyricChoice(
            "Active line position", stringResource(R.string.sonora_anchor_label),
            com.mochyy.mochymusic.constants.SonoraLyricAnchorPercentKey,
            mapOf(0 to stringResource(R.string.sonora_lyrics_auto), 18 to "18%", 25 to "25%", 33 to "33%", 40 to "40%"),
        ),
        lyricChoice(
            "Tamil lyric size", stringResource(R.string.sonora_tamil_size_label),
            com.mochyy.mochymusic.constants.SonoraTamilSizeDeltaKey,
            mapOf(-2 to "−2 sp", -1 to "−1 sp", 0 to stringResource(R.string.sonora_lyrics_standard), 1 to "+1 sp", 2 to "+2 sp"),
        ),
        switchItem(
            key = "Highlight each word",
            title = stringResource(R.string.sonora_words_label),
            icon = painterResource(R.drawable.lyrics),
            checked = words,
            onCheckedChange = changeWords,
            visible = animated,
        ),
        switchItem(
            key = "Highlight backing vocals",
            title = stringResource(R.string.sonora_backing_words_label),
            icon = painterResource(R.drawable.lyrics),
            checked = backing,
            onCheckedChange = changeBacking,
            visible = animated && words,
            subOptionOf = animated && words,
        ),
    )
}

@Composable
private fun lyricsItems(sonora: Boolean, navController: NavController): List<SettingsItem> {
    val (lyricsEnabled) = rememberPreference(com.mochyy.mochymusic.constants.SonoraLyricsKey, true)
    val (motion) = rememberPreference(com.mochyy.mochymusic.constants.SonoraMotionKey, true)
    val sonoraLyrics = sonora && lyricsEnabled
    val (words) = rememberPreference(com.mochyy.mochymusic.constants.SonoraWordHighlightKey, true)
    val (youtubeTranslations, onYoutubeTranslationsChange) = rememberPreference(YouTubeCaptionTranslationKey, defaultValue = true)
    val (syncLyricsToVideo, onSyncLyricsToVideoChange) = rememberPreference(SyncLyricsToVideoKey, defaultValue = true)
    val (romanizeAsMain, onRomanizeAsMainChange) = rememberPreference(LyricsRomanizeAsMainKey, defaultValue = false)
    val (blurInactive, changeBlurInactive) = rememberPreference(
        com.mochyy.mochymusic.constants.InactiveLyricsBlurKey, defaultValue = true,
    )
    val (highBloom, onHighBloomChange) = rememberPreference(LyricsHighBloomKey, defaultValue = true)
    val (softLight, onSoftLightChange) = rememberPreference(LyricsSoftLightKey, defaultValue = true)
    val (elementBlur) = rememberPreference(com.mochyy.mochymusic.constants.ElementBlurKey, true)
    val (lyricsStyle) = rememberEnumPreference(LyricsMotionStyleKey, defaultValue = LyricsMotionStyle.MOTION)
    val (floatingLyrics, onFloatingLyricsChange) = rememberFloatingLyricsSwitch()
    val (notificationLyrics, onNotificationLyricsChange) = rememberPreference(NotificationLyricsKey, defaultValue = false)
    val (islandLyrics, onIslandLyricsChange) = rememberIslandLyricsSwitch()
    val (islandLead, onIslandLeadChange) = rememberPreference(IslandLyricsLeadKey, defaultValue = 700)
    val hyperIsland = hyperIslandProtocol(LocalContext.current) >= 3
    val animated = sonoraLyrics && motion && com.mochyy.mochymusic.ui.utils.AppMotion.enabled
    return listOfNotNull(
        if (animated) null else linkItem(
            key = "Lyrics animation style",
            title = stringResource(R.string.appearance_lyrics_animation),
            icon = painterResource(R.drawable.lyrics),
            onClick = {
                SettingsHighlight.pending = "Lyrics animation"
                navController.navigate("customisation_settings")
            },
        ),
        switchItem(
            key = "Translations from YouTube",
            title = stringResource(R.string.settings_youtube_translations),
            icon = painterResource(R.drawable.translate),
            checked = youtubeTranslations,
            onCheckedChange = onYoutubeTranslationsChange,
        ),
        switchItem(
            key = "Sync lyrics to music videos",
            title = stringResource(R.string.settings_sync_lyrics_video),
            icon = painterResource(R.drawable.lyrics),
            checked = syncLyricsToVideo,
            onCheckedChange = onSyncLyricsToVideoChange,
        ),
        switchItem(
            key = "Romanisation as the main line",
            title = stringResource(R.string.settings_romanize_as_main),
            icon = painterResource(R.drawable.lyrics),
            checked = romanizeAsMain,
            onCheckedChange = onRomanizeAsMainChange,
        ),
        switchItem(
            key = "Blur inactive lyrics",
            title = stringResource(R.string.lyrics_blur_inactive_lines),
            icon = painterResource(R.drawable.lyrics),
            checked = blurInactive,
            onCheckedChange = changeBlurInactive,
            visible = elementBlur,
        ),
        // only the shaded lyric styles have a bloom to make softer
        switchItem(
            key = "High quality bloom",
            title = stringResource(R.string.appearance_bloom),
            icon = painterResource(R.drawable.sparks),
            checked = highBloom,
            onCheckedChange = onHighBloomChange,
            visible = if (sonoraLyrics) animated && words && elementBlur else lyricsStyle.shaded,
        ),
        // the blend needs android 10, older phones never see it
        switchItem(
            key = "Tinted lyrics",
            title = stringResource(R.string.appearance_lyrics_soft_light),
            icon = painterResource(R.drawable.palette),
            checked = softLight,
            onCheckedChange = onSoftLightChange,
            visible = !sonoraLyrics && SoftLightSupported,
        ),
        switchItem(
            key = "Floating lyrics overlay bubble",
            title = stringResource(R.string.settings_floating_lyrics),
            icon = painterResource(R.drawable.lyrics),
            checked = floatingLyrics,
            onCheckedChange = onFloatingLyricsChange,
        ),
        switchItem(
            key = "Lyrics in the notification",
            title = stringResource(R.string.settings_notification_lyrics),
            icon = painterResource(R.drawable.lyrics),
            checked = notificationLyrics,
            onCheckedChange = onNotificationLyricsChange,
        ),
        switchItem(
            key = "Lyrics on the island",
            title = stringResource(R.string.settings_island_lyrics),
            icon = painterResource(R.drawable.lyrics),
            checked = islandLyrics,
            onCheckedChange = onIslandLyricsChange,
            visible = islandLyricsSupported(LocalContext.current),
        ),
        // only hyperos's super island lags behind the song enough to need a head start
        SettingsItem(
            title = { ValueTitle(stringResource(R.string.settings_island_lyrics_lead), "$islandLead ms") },
            highlightKey = "Show island lines early",
            searchText = stringResource(R.string.settings_island_lyrics_lead),
            description = {
                DefaultPlayerSeekBarSlider(
                    value = islandLead.toFloat(),
                    onValueChange = { onIslandLeadChange(it.toInt()) },
                    valueRange = 0f..1500f,
                    steps = 14,
                    modifier = Modifier.padding(top = 8.dp),
                )
            },
            icon = painterResource(R.drawable.speed),
            iconShape = CircleShape,
            isVisible = hyperIsland && islandLyrics,
            isSubOption = true,
        ),
    )
}

@Composable
private fun videoItems(): List<SettingsItem> {
    val (playVideoBackground, onPlayVideoBackgroundChange) = rememberPreference(PlayVideoBackgroundKey, defaultValue = false)
    val (lyricsSync, onLyricsSyncChange) = rememberPreference(YtVideoBackgroundLyricsSyncKey, defaultValue = true)
    val (disableVideoAutoplay, onDisableVideoAutoplayChange) = rememberPreference(DisableVideoAutoplayKey, defaultValue = false)
    val (studioForVideos, onStudioForVideosChange) = rememberPreference(StudioForVideosKey, defaultValue = false)
    return listOf(
        switchItem(
            key = "Always enable Youtube background",
            title = stringResource(R.string.appearance_youtube_background),
            icon = painterResource(R.drawable.slow_motion_video),
            checked = playVideoBackground,
            onCheckedChange = onPlayVideoBackgroundChange,
        ),
        // right under the background switch it belongs to, a sub row only joins the row just above it
        switchItem(
            key = "Timestamp matching",
            title = stringResource(R.string.appearance_timestamp_matching),
            icon = painterResource(R.drawable.lyrics),
            checked = lyricsSync,
            onCheckedChange = onLyricsSyncChange,
            visible = playVideoBackground,
            subOptionOf = playVideoBackground,
        ),
        videoQualityItem(),
        switchItem(
            key = "Disable auto-playing YouTube video",
            title = stringResource(R.string.settings_disable_video_autoplay),
            icon = painterResource(R.drawable.slow_motion_video),
            checked = disableVideoAutoplay,
            onCheckedChange = onDisableVideoAutoplayChange,
        ),
        switchItem(
            key = "Studio version for music videos",
            title = stringResource(R.string.settings_studio_for_videos),
            icon = painterResource(R.drawable.music_note),
            checked = studioForVideos,
            onCheckedChange = onStudioForVideosChange,
        ),
    )
}

// how sharp youtube videos play, on the cover and in the full video mode
@Composable
private fun videoQualityItem(): SettingsItem {
    val (quality, onQuality) = rememberEnumPreference(VideoQualityKey, defaultValue = VideoQuality.AUTO)
    val overlay = LocalZoomOutOverlayState.current
    val title = stringResource(R.string.video_quality)
    return SettingsItem(
        title = { Text(title) },
        highlightKey = "Video quality",
        descriptionText = videoQualityName(quality),
        searchText = title,
        icon = rememberVectorPainter(Icons.Rounded.HighQuality),
        iconShape = CircleShape,
        onClick = { overlay.showVideoQualitySheet(selected = quality, onSelect = onQuality) },
    )
}

@Composable
private fun canvasItems(navController: NavController): List<SettingsItem> {
    val (canvasEnabled, onCanvasEnabledChange) = rememberPreference(CanvasThumbnailAnimationKey, defaultValue = true)
    val (canvasWifiOnly, onCanvasWifiOnlyChange) = rememberPreference(CanvasWifiOnlyKey, defaultValue = true)
    val (canvasBest, onCanvasBestChange) = rememberPreference(CanvasBestQualityKey, defaultValue = true)
    val (keepCanvases, onKeepCanvasesChange) = rememberPreference(KeepCanvasesKey, defaultValue = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // the canvas sources are the app graph's canvas slot, sorted and paused in its sheet
    val appManager: com.mochyy.mochymusic.viewmodels.AppManagerViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val slots by appManager.slots.collectAsState()
    val overlay = LocalZoomOutOverlayState.current
    val canvasRows = slots[com.mochyy.mochymusic.modules.graph.Slot.Canvas]?.rows.orEmpty()
    return listOf(
        switchItem(
            key = "Enable animated canvas",
            title = stringResource(R.string.appearance_canvas),
            icon = painterResource(R.drawable.sparks),
            checked = canvasEnabled,
            onCheckedChange = onCanvasEnabledChange,
        ),
        linkItem(
            key = "Canvas order",
            title = stringResource(R.string.canvas_providers),
            value = canvasRows.filterNot { it.paused }.joinToString(" → ") { it.name },
            icon = painterResource(R.drawable.sparks),
            onClick = {
                overlay.showSlotSheet(
                    com.mochyy.mochymusic.modules.graph.Slot.Canvas,
                    appManager,
                    onOpenModule = { id -> navController.navigate(com.mochyy.mochymusic.ui.screens.settings.modules.moduleRoute(id)) },
                    onOpenGraph = { navController.navigate(com.mochyy.mochymusic.ui.screens.settings.appmanager.appManagerRoute(com.mochyy.mochymusic.modules.graph.Slot.Canvas)) },
                )
            },
            visible = canvasEnabled,
            isSubOption = true,
        ),
        switchItem(
            key = "Canvas on Wi-Fi only",
            title = stringResource(R.string.appearance_canvas_wifi),
            icon = painterResource(R.drawable.wifi_proxy),
            checked = canvasWifiOnly,
            onCheckedChange = onCanvasWifiOnlyChange,
            visible = canvasEnabled,
            subOptionOf = canvasEnabled,
        ),
        switchItem(
            key = "Sharpest animated covers",
            title = stringResource(R.string.canvas_best_quality),
            icon = rememberVectorPainter(Icons.Rounded.HighQuality),
            checked = canvasBest,
            onCheckedChange = onCanvasBestChange,
            visible = canvasEnabled,
            subOptionOf = canvasEnabled,
        ),
        switchItem(
            key = "Keep animated covers",
            title = stringResource(R.string.canvas_keep),
            icon = painterResource(R.drawable.cached),
            checked = keepCanvases,
            onCheckedChange = { on ->
                onKeepCanvasesChange(on)
                // off frees the space at once instead of leaving the old covers behind
                if (!on) scope.launch { forgetKeptCanvases(context) }
            },
            visible = canvasEnabled,
            subOptionOf = canvasEnabled,
        ),
    )
}

// how the player looks lives in customize, these take people to the right card there
@Composable
private fun playerAppearanceLinks(navController: NavController): List<SettingsItem> {
    val open = { key: String ->
        SettingsHighlight.pending = key
        navController.navigate("customisation_settings")
    }
    return listOf(
        linkItem(
            key = "Player styles",
            title = stringResource(R.string.customise_player_styles),
            icon = painterResource(R.drawable.palette),
            onClick = { open("Player styles") },
        ),
        linkItem(
            key = "Cover rounding",
            title = stringResource(R.string.customise_rounding),
            icon = painterResource(R.drawable.album),
            onClick = { open("Cover rounding") },
        ),
    )
}

@Composable
private fun relatedItems(navController: NavController, hasDisplayItems: Boolean): List<SettingsItem> {
    val openCustomise = { key: String ->
        SettingsHighlight.pending = key
        navController.navigate("customisation_settings")
    }
    return listOfNotNull(
        linkItem(
            key = "Lyrics",
            title = stringResource(R.string.settings_section_lyrics),
            icon = painterResource(R.drawable.lyrics),
            onClick = { navController.navigate(LyricsSettingsRoute) },
        ),
        if (hasDisplayItems) null else linkItem(
            key = "Hide Top Bar status bar player",
            title = stringResource(R.string.settings_hide_top_bar),
            icon = painterResource(R.drawable.tune),
            onClick = { openCustomise(TopBarHighlightKey) },
        ),
        linkItem(
            key = "Hide Bottom Bar navigation bar player",
            title = stringResource(R.string.settings_hide_bottom_bar),
            icon = painterResource(R.drawable.tune),
            onClick = { openCustomise(BottomBarHighlightKey) },
        ),
    )
}

@Composable
private fun sonoraToggle(
    preference: androidx.datastore.preferences.core.Preferences.Key<Boolean>,
    defaultValue: Boolean,
    label: Int,
    searchKey: String,
    parent: Boolean? = null,
): SettingsItem {
    val (checked, change) = rememberPreference(preference, defaultValue = defaultValue)
    return switchItem(
        key = searchKey,
        title = stringResource(label),
        icon = painterResource(when (preference) {
            com.mochyy.mochymusic.constants.SonoraTogetherKey -> R.drawable.integration
            com.mochyy.mochymusic.constants.SonoraDeviceKey -> R.drawable.cast_connected
            com.mochyy.mochymusic.constants.SonoraMotionKey, SonoraRemainingKey -> R.drawable.speed
            com.mochyy.mochymusic.constants.SonoraLyricsKey,
            com.mochyy.mochymusic.constants.SonoraPreviewKey -> R.drawable.lyrics
            com.mochyy.mochymusic.constants.SonoraVolumeKey -> R.drawable.graphic_eq
            else -> R.drawable.tune
        }),
        checked = checked,
        onCheckedChange = change,
        visible = parent != false,
        subOptionOf = parent,
    )
}

@Composable
private fun sonoraItems(): List<SettingsItem> {
    val (theme, selectTheme) = rememberEnumPreference(SonoraThemeKey, SonoraTheme.DEFAULT)
    val sheet = LocalZoomOutOverlayState.current
    val themeTitle = stringResource(R.string.sonora_theme)
    val (fullWidth) = rememberPreference(com.mochyy.mochymusic.constants.SonoraFullBleedKey, defaultValue = false)
    return listOf(
        SettingsItem(
            title = { Text(themeTitle) },
            highlightKey = "SonoraPlayerTheme",
            isSubOption = true,
            descriptionText = stringResource(theme.title),
            searchText = themeTitle + " " + SonoraTheme.entries.map { stringResource(it.title) }.joinToString(" "),
            icon = painterResource(R.drawable.palette),
            iconShape = CircleShape,
            onClick = { sheet.showSonoraThemeSheet(theme, selectTheme) },
        ),
        sonoraToggle(com.mochyy.mochymusic.constants.SonoraFullBleedKey, false, R.string.sonora_fullbleed, "SonoraFullBleedKey"),
        sonoraToggle(com.mochyy.mochymusic.constants.SonoraPortraitKey, false, R.string.sonora_portrait, "SonoraPortraitKey", parent = fullWidth),
        sonoraToggle(com.mochyy.mochymusic.constants.SonoraDisableBlendKey, false, R.string.sonora_disable_blend_effects, "Disable blend effects"),
        sonoraToggle(com.mochyy.mochymusic.constants.SonoraReduceBlurKey, false, R.string.sonora_reduceblur, "SonoraReduceBlurKey"),
        sonoraToggle(com.mochyy.mochymusic.constants.SonoraMotionKey, true, R.string.sonora_motion, "SonoraMotion"),
    )
}

@Composable
private fun sonoraControls(): List<SettingsItem> =
    listOf(
        sonoraToggle(com.mochyy.mochymusic.constants.SonoraOriginKey, true, R.string.sonora_origin, "SonoraOriginKey"),
        sonoraToggle(com.mochyy.mochymusic.constants.SonoraTogetherKey, true, R.string.sonora_together, "SonoraTogether"),
        sonoraToggle(com.mochyy.mochymusic.constants.SonoraVolumeKey, true, R.string.sonora_volume, "SonoraVolumeKey"),
        sonoraToggle(com.mochyy.mochymusic.constants.SonoraHandleKey, true, R.string.sonora_handle, "SonoraHandleKey"),
        sonoraToggle(com.mochyy.mochymusic.constants.SonoraDeviceKey, true, R.string.sonora_device, "SonoraDeviceKey"),
        sonoraToggle(com.mochyy.mochymusic.constants.SonoraHistoryKey, false, R.string.sonora_history, "SonoraQueueHistory"),
    )

// Snapshot the same dependencies as the rows before filtering the cached index off the UI thread.
private val sonoraOnlyRows = setOf(
    "Sonora player preview",
    "SonoraPlayerTheme",
    "SonoraFullBleedKey",
    "SonoraPortraitKey",
    "SonoraOriginKey",
    "SonoraTogether",
    "SonoraVolumeKey",
    "SonoraHandleKey",
    "SonoraDeviceKey",
    "Disable blend effects",
    "SonoraReduceBlurKey",
    "SonoraQueueHistory",
    "SonoraStatusKey",
    "SonoraRemainingKey",
    "SonoraPreviewKey",
    "SonoraLyrics",
    "SonoraMotion",
)

@Composable
internal fun hiddenSettings(): Set<String> {
    val (style) = rememberEnumPreference(com.mochyy.mochymusic.constants.PlayerStyleKey, com.mochyy.mochymusic.constants.PlayerStyle.FLAGSHIP)
    val sonora = !com.mochyy.mochymusic.ui.utils.isTvLayout() && style == com.mochyy.mochymusic.constants.PlayerStyle.SONORA
    val (fullWidth) = rememberPreference(com.mochyy.mochymusic.constants.SonoraFullBleedKey, false)
    val (lyrics) = rememberPreference(com.mochyy.mochymusic.constants.SonoraLyricsKey, true)
    val (motion) = rememberPreference(com.mochyy.mochymusic.constants.SonoraMotionKey, true)
    val (elementBlur) = rememberPreference(com.mochyy.mochymusic.constants.ElementBlurKey, true)
    val (lyricsStyle) = rememberEnumPreference(LyricsMotionStyleKey, LyricsMotionStyle.MOTION)
    val (badge) = rememberPreference(ShowFormatBadgeKey, true)
    val (display) = rememberSonoraAudioDisplay()
    val (video) = rememberPreference(PlayVideoBackgroundKey, false)
    val (canvas) = rememberPreference(CanvasThumbnailAnimationKey, true)
    val (island) = rememberPreference(com.mochyy.mochymusic.constants.IslandLyricsKey, false)
    val context = LocalContext.current
    val supportsIsland = remember(context) { islandLyricsSupported(context) }
    val hyperIsland = remember(context) { hyperIslandProtocol(context) >= 3 }
    val (words) = rememberPreference(com.mochyy.mochymusic.constants.SonoraWordHighlightKey, true)
    val animated = sonora && lyrics && motion && com.mochyy.mochymusic.ui.utils.AppMotion.enabled
    return buildSet {
        if (!sonora) addAll(sonoraOnlyRows)
        if (!fullWidth) add("SonoraPortraitKey")
        if (style.flagshipFamily) add(TopBarHighlightKey)
        if (sonora || !style.flagshipFamily) {
            add("Remaining time")
            add("Flagship status")
        }
        if (!style.flagshipFamily) add("Audio format badge")
        if (!style.flagshipFamily || (if (sonora) display != PlayerAudioDisplay.TITLE else !badge)) add("Show sample rate")
        if (!video) add("Timestamp matching")
        if (!canvas) {
            add("Canvas order")
            add("Canvas on Wi-Fi only")
            add("Sharpest animated covers")
            add("Keep animated covers")
        }
        if (!sonora || !lyrics) {
            add("Active line position")
            add("Tamil lyric size")
        }
        if (!animated) add("Highlight each word")
        if (!animated || !words) add("Highlight backing vocals")
        if (animated) add("Lyrics animation")
        if (!elementBlur) add("Blur inactive lyrics")
        val bloomAvailable = if (sonora && lyrics) animated && words && elementBlur else lyricsStyle.shaded
        if (!bloomAvailable) add("High quality bloom")
        if ((sonora && lyrics) || !SoftLightSupported) add("Tinted lyrics")
        if (!supportsIsland) add("Lyrics on the island")
        if (!supportsIsland || !hyperIsland || !island) add("Show island lines early")
    }
}
