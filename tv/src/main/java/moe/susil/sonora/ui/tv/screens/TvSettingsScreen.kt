package moe.susil.sonora.ui.tv.screens

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import moe.susil.sonora.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import moe.susil.sonora.BuildConfig
import moe.susil.sonora.data.AppUpdateChecker
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.settings.TvSettings
import moe.susil.sonora.ui.MainViewModel
import moe.susil.sonora.ui.tv.audio.TvSpatialAudioEngine
import moe.susil.sonora.ui.tv.components.TvChromePinned
import moe.susil.sonora.ui.tv.components.TvListHeader
import moe.susil.sonora.ui.tv.components.TvListRow
import moe.susil.sonora.ui.tv.dialogs.TvAboutDialog
import moe.susil.sonora.ui.tv.dialogs.TvEqualizerDialog
import moe.susil.sonora.ui.tv.dialogs.TvLyricsSourcesDialog
import moe.susil.sonora.ui.tv.dialogs.TvRefreshRateDialog
import moe.susil.sonora.ui.tv.dialogs.TvScrobbleDialog
import moe.susil.sonora.data.settings.TvPlayerStyle
import moe.susil.sonora.ui.tv.dialogs.TvThemeDialog
import moe.susil.sonora.ui.tv.dialogs.TvUpdateDialog
import moe.susil.sonora.ui.tv.display.TvRefreshRateController
import moe.susil.sonora.ui.tv.personalization.AppThemeOption
import moe.susil.sonora.ui.tv.theme.TvDimensions
import moe.susil.sonora.ui.tv.theme.TvGlass
import moe.susil.sonora.ui.tv.theme.TvType

// Discord Rich Presence is hidden on TV for now; TvDiscordDialog is kept for when it returns.
private enum class SettingsSheet { Theme, RefreshRate, Equalizer, Scrobbling, LyricsSources, Update, About }

private const val DefaultBlurb = "Playback, sound and display preferences for Sonora on this TV."

/** Select a category, then move right to adjust its settings. */
@Composable
fun TvSettingsScreen(
    viewModel: MainViewModel,
    onOpenAccount: () -> Unit,
    onRunSetupAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TvChromePinned()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()

    val automix by AppSettings.smartFadeEnabled.collectAsStateWithLifecycle()
    val automixModels by moe.susil.sonora.playback.smart.AutomixModels.state.collectAsStateWithLifecycle()
    val crossfade by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()
    val autoplay by AppSettings.autoplay.collectAsStateWithLifecycle()
    val skipSilence by AppSettings.skipSilence.collectAsStateWithLifecycle()
    val eqEnabled by AppSettings.equalizerEnabled.collectAsStateWithLifecycle()
    val spatial by TvSettings.spatialAudioEnabled.collectAsStateWithLifecycle()
    val loudness by AppSettings.loudnessNormalization.collectAsStateWithLifecycle()
    val usbDac by AppSettings.preferUsbDac.collectAsStateWithLifecycle()
    val syncedLyrics by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val lyricsSources by AppSettings.lyricsSources.collectAsStateWithLifecycle()
    val canvas by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val lyricsCanvas by TvSettings.tvLyricsCanvasEnabled.collectAsStateWithLifecycle()
    val nerdStats by AppSettings.showNerdStats.collectAsStateWithLifecycle()
    val themeId by TvSettings.tvTheme.collectAsStateWithLifecycle()
    val playerStyle by TvSettings.tvPlayerStyle.collectAsStateWithLifecycle()
    val uiScale by TvSettings.tvUiScale.collectAsStateWithLifecycle()
    val refreshRate by TvRefreshRateController.preference.collectAsStateWithLifecycle()
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceTransparency by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()

    var blurb by remember { mutableStateOf(DefaultBlurb) }
    var sheet by remember { mutableStateOf<SettingsSheet?>(null) }
    val update by AppUpdateChecker.available.collectAsStateWithLifecycle()

    val categories = remember { listOf("Account", "Playback", "Sound", "Now Playing", "Display", "Connections", "General") }
    var category by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    val styleChoice by TvSettings.style.collectAsStateWithLifecycle()
    val lyricLayoutChoice by TvSettings.lyricLayout.collectAsStateWithLifecycle()
    val lyricSizeChoice by TvSettings.lyricSize.collectAsStateWithLifecycle()
    val hideDelayChoice by TvSettings.hideDelay.collectAsStateWithLifecycle()
    Row(modifier = modifier.fillMaxSize().padding(top = TvDimensions.ContentTop)) {
        LazyColumn(
            modifier = Modifier.weight(0.28f).fillMaxHeight(),
            contentPadding = PaddingValues(start = TvDimensions.SafeMarginHorizontal, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            items(categories.size) { index ->
                TvListRow(
                    title = categories[index],
                    resting = if (category == index) TvGlass.FillSelected else TvGlass.Fill,
                    onFocused = { category = index; blurb = DefaultBlurb },
                    onClick = { category = index; blurb = DefaultBlurb },
                )
            }
            item {
                Text(blurb, style = TvType.Callout, color = TvGlass.TextSecondary,
                    modifier = Modifier.padding(top = 12.dp))
            }
        }

        LazyColumn(
            state = androidx.compose.runtime.remember(category) { androidx.compose.foundation.lazy.LazyListState() },
            modifier = Modifier
                .weight(0.72f)
                .fillMaxHeight(),
            contentPadding = PaddingValues(end = TvDimensions.SafeMarginHorizontal, bottom = 38.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            when (category) {
                0 -> {
                    item { TvListHeader("Account") }
                    item {
                        TvListRow(
                            title = "YouTube Music",
                            value = if (signedIn) account?.name ?: "Signed In" else "Sign In",
                            onFocused = { blurb = "Your library, playlists and recommendations come from this account." },
                            onClick = onOpenAccount,
                        )
                    }


                }
                1 -> {
                    item { TvListHeader("Playback") }
                    item {
                        TvListRow(
                            title = "Automix",
                            // Its models are fetched on first use; until then songs crossfade normally.
                            value = when (val models = automixModels) {
                                is moe.susil.sonora.playback.smart.AutomixModels.State.Downloading ->
                                    if (automix) "Downloading ${(models.fraction * 100).toInt()}%" else onOff(false)
                                moe.susil.sonora.playback.smart.AutomixModels.State.Failed ->
                                    if (automix) "Download failed" else onOff(false)
                                else -> onOff(automix)
                            },
                            onFocused = { blurb = "Blends one song into the next, matched to their tempo." },
                            onClick = { AppSettings.setSmartFadeEnabled(!automix) },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Crossfade",
                            value = if (crossfade > 0) "$crossfade s" else "Off",
                            onFocused = { blurb = "Fades each song out as the next one fades in. Select to change the length." },
                            onClick = {
                                AppSettings.setCrossfadeSeconds(
                                    when (crossfade) {
                                        0 -> 3
                                        3 -> 6
                                        6 -> 10
                                        else -> 0
                                    },
                                )
                            },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Autoplay",
                            value = onOff(autoplay),
                            onFocused = { blurb = "When the queue ends, keeps playing music similar to what you were listening to." },
                            onClick = { AppSettings.setAutoplay(!autoplay) },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Skip Silence",
                            value = onOff(skipSilence),
                            onFocused = { blurb = "Skips over silent stretches at the start and end of songs." },
                            onClick = { AppSettings.setSkipSilence(!skipSilence) },
                        )
                    }


                }
                2 -> {
                    item { TvListHeader("Sound") }
                    item {
                        TvListRow(
                            title = "Equalizer",
                            value = onOff(eqEnabled),
                            onFocused = { blurb = "Shape the sound with presets or seven bands of your own." },
                            onClick = { sheet = SettingsSheet.Equalizer },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Spatial Audio",
                            value = onOff(spatial),
                            onFocused = { blurb = "Widens stereo music using the TV's audio virtualizer, where it has one." },
                            onClick = {
                                TvSettings.setSpatialAudioEnabled(!spatial)
                                TvSpatialAudioEngine.setEnabled(!spatial)
                            },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Sound Check",
                            value = onOff(loudness),
                            onFocused = { blurb = "Plays every song at the same perceived loudness." },
                            onClick = { AppSettings.setLoudnessNormalization(!loudness) },
                        )
                    }
                    item {
                        TvListRow(
                            title = "USB DAC",
                            value = onOff(usbDac),
                            onFocused = { blurb = "Sends audio straight to a connected USB DAC, unchanged, when one is attached." },
                            onClick = { AppSettings.setPreferUsbDac(!usbDac) },
                        )
                    }


                }
                3 -> {
                    item { TvListHeader("Now Playing") }
                    item {
                        TvListRow(
                            title = "Synced Lyrics",
                            value = onOff(syncedLyrics),
                            onFocused = { blurb = "Lyrics that follow along with the song, line by line." },
                            onClick = { AppSettings.setSyncedLyrics(!syncedLyrics) },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Lyrics Sources",
                            value = "${lyricsSources.size} On",
                            onFocused = { blurb = "Choose which lyric databases to ask, and in what order." },
                            onClick = { sheet = SettingsSheet.LyricsSources },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Motion Artwork",
                            value = onOff(canvas),
                            onFocused = { blurb = "Plays a song's looping video artwork behind the player, when it has one." },
                            onClick = { AppSettings.setAnimatedCanvas(!canvas) },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Motion Artwork in Lyrics",
                            value = onOff(lyricsCanvas),
                            onFocused = { blurb = "Keeps the video artwork playing behind full-screen lyrics." },
                            onClick = { TvSettings.setTvLyricsCanvasEnabled(!lyricsCanvas) },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Stats for Nerds",
                            value = onOff(nerdStats),
                            onFocused = { blurb = "Shows the codec, bitrate and sample rate of what's playing." },
                            onClick = { AppSettings.setShowNerdStats(!nerdStats) },
                        )
                    }


                    item {
                        TvListRow(
                            title = stringResource(R.string.tv_display_layout),
                            value = listOf("Split", "Full screen", "Split, top focus")[lyricLayoutChoice],
                            onFocused = { blurb = "Choose how lyrics share the screen with album artwork." },
                            onClick = { TvSettings.cycleDisplayOption(TvSettings.lyricLayout) },
                        )
                    }

                    item {
                        TvListRow(
                            title = stringResource(R.string.tv_display_size),
                            value = listOf("Small", "Medium", "Large")[lyricSizeChoice],
                            onFocused = { blurb = "Adjust lyric text independently of other controls." },
                            onClick = { TvSettings.cycleDisplayOption(TvSettings.lyricSize) },
                        )
                    }

                    item {
                        TvListRow(
                            title = stringResource(R.string.tv_display_timeout),
                            value = listOf("3 seconds", "5 seconds", "10 seconds")[hideDelayChoice],
                            onFocused = { blurb = "Controls stay visible while paused." },
                            onClick = { TvSettings.cycleDisplayOption(TvSettings.hideDelay) },
                        )
                    }

                }
                4 -> {
                    item { TvListHeader("Display") }
                    item {
                        TvListRow(
                            title = "Appearance",
                            value = AppThemeOption.fromId(themeId).title,
                            onFocused = { blurb = "The background behind Sonora's pages." },
                            onClick = { sheet = SettingsSheet.Theme },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Player Background",
                            value = playerStyle.label,
                            onFocused = { blurb = "What Now Playing shows behind the song: the artwork's colours, or AMOLED's pure black." },
                            onClick = {
                                val styles = TvPlayerStyle.entries
                                TvSettings.setTvPlayerStyle(styles[(playerStyle.ordinal + 1) % styles.size])
                            },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Interface Size",
                            value = "${(uiScale * 100).toInt()}%",
                            onFocused = { blurb = "Makes everything larger or smaller. Select to step through sizes." },
                            onClick = {
                                val steps = listOf(0.8f, 0.9f, 1f, 1.1f, 1.2f, 1.3f)
                                val next = steps.firstOrNull { it > uiScale + 0.01f } ?: steps.first()
                                TvSettings.setTvUiScale(next)
                            },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Refresh Rate",
                            value = refreshRate.label.substringBefore(" ("),
                            onFocused = { blurb = "How often the screen redraws while you browse." },
                            onClick = { sheet = SettingsSheet.RefreshRate },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Reduce Motion",
                            value = onOff(reduceMotion),
                            onFocused = { blurb = "Calms the moving background and other decorative animation." },
                            onClick = { AppSettings.setReduceAnimation(!reduceMotion) },
                        )
                    }
                    item {
                        TvListRow(
                            title = "Reduce Transparency",
                            value = onOff(reduceTransparency),
                            onFocused = { blurb = "Replaces blurred backgrounds with solid ones. Helps on slower TVs." },
                            onClick = { AppSettings.setReduceDynamicBlur(!reduceTransparency) },
                        )
                    }


                    item {
                        TvListRow(
                            title = stringResource(R.string.tv_display_style),
                            value = listOf("Midnight", "Material You", "Brutalist")[styleChoice],
                            onFocused = { blurb = "Changes focus colors and surfaces while keeping your background preference." },
                            onClick = { TvSettings.cycleDisplayOption(TvSettings.style) },
                        )
                    }

                }
                5 -> {
                    item { TvListHeader("Connections") }
                    item {
                        TvListRow(
                            title = "Scrobbling",
                            onFocused = { blurb = "Last.fm and ListenBrainz." },
                            onClick = { sheet = SettingsSheet.Scrobbling },
                        )
                    }


                }
                6 -> {
                    item { TvListHeader("General") }
                    if (update != null) {
                        item {
                            TvListRow(
                                title = "Software Update",
                                value = "${update?.version.orEmpty()} Available",
                                onFocused = { blurb = "Download and install the new version of Sonora for TV." },
                                onClick = { sheet = SettingsSheet.Update },
                            )
                        }
                    }
                    item {
                        TvListRow(
                            title = "Set Up Again",
                            onFocused = { blurb = "Go through the first-time setup again." },
                            onClick = onRunSetupAgain,
                        )
                    }
                    item {
                        TvListRow(
                            title = "About",
                            value = BuildConfig.VERSION_NAME,
                            onFocused = { blurb = DefaultBlurb },
                            onClick = { sheet = SettingsSheet.About },
                        )
                    }
                }
            }
        }
    }

    when (sheet) {
        SettingsSheet.Theme -> TvThemeDialog(onDismiss = { sheet = null })
        SettingsSheet.RefreshRate -> TvRefreshRateDialog(onDismiss = { sheet = null })
        SettingsSheet.Equalizer -> TvEqualizerDialog(onDismiss = { sheet = null })
        SettingsSheet.Scrobbling -> TvScrobbleDialog(onDismiss = { sheet = null })
        SettingsSheet.LyricsSources -> TvLyricsSourcesDialog(onDismiss = { sheet = null })
        SettingsSheet.Update -> update?.let { TvUpdateDialog(update = it, onDismiss = { sheet = null }) }
        SettingsSheet.About -> TvAboutDialog(onDismiss = { sheet = null })
        null -> Unit
    }
}

private fun onOff(value: Boolean) = if (value) "On" else "Off"
