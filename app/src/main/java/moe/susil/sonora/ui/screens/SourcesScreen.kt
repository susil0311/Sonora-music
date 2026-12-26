package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.icons.SfIcons
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import moe.susil.sonora.playback.audio.LosslessOutput
import moe.susil.sonora.playback.audio.bluetooth.CodecSettings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownloadOff
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import moe.susil.sonora.ui.components.IosSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.R
import moe.susil.sonora.data.NerdStats
import moe.susil.sonora.data.proxy.ProxyMode
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.settings.permits
import moe.susil.sonora.data.smb.SmbRepository
import moe.susil.sonora.data.webdav.WebDavRepository
import moe.susil.sonora.data.settings.AudioQuality
import moe.susil.sonora.data.sources.AddonSource
import moe.susil.sonora.data.sources.SourceConfig
import moe.susil.sonora.data.sources.SourceHealth
import moe.susil.sonora.data.sources.SourceKind
import moe.susil.sonora.data.sources.SourceRegistry
import moe.susil.sonora.ui.components.AddonEditorAlert
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Where the app is allowed to get audio from.
 *
 * The order is fixed rather than something to argue with: the addons a user
 * added are tried first, because they are the sources chosen on purpose, and
 * YouTube Music is tried last, since it needs no setup and has the full
 * catalogue behind it. Nothing on this screen downloads code, and nothing on
 * it can teach the app a new way to behave after it has shipped — an addon
 * answers questions with JSON, and this app is the only thing here running
 * anything.
 */
@Composable
fun SourcesScreen(
    contentPadding: PaddingValues,
    /**
     * Asks the activity to open the editor for a source — or for a new one,
     * when handed a config the registry does not have yet.
     *
     * Raised rather than drawn here, and not as a style preference: this screen
     * sits inside the subtree carrying `hazeSource`, so a frosted card drawn
     * from within it is part of the very layer it samples and comes out with no
     * background at all. Hosting it at the activity — where every other alert
     * in this app already lives — is also what lets the scrim cover the tab bar
     * and the mini player.
     */
    onEditSource: (SourceConfig) -> Unit,
    /** Asks the activity to open an addon's quality list — raised for the same reason as [onEditSource]. */
    onChooseSourceQuality: (SourceConfig) -> Unit,
    /** Asks the activity to open one addon's proxy editor. */
    onEditSourceProxy: (SourceConfig) -> Unit,
    /**
     * Asks the activity to open the WebDAV editor — raised for the same
     * reason as [onEditSource]: the frosted alert cannot be drawn from inside
     * this subtree.
     */
    onEditWebDav: () -> Unit,
    /** As [onEditWebDav], for the SMB share editor. */
    onEditSmb: () -> Unit,
    /** Opens the full-window warning before JioSaavn is opted into. */
    onConfirmJioSaavn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val configs by SourceRegistry.configs.collectAsStateWithLifecycle()
    val streamStats by NerdStats.current.collectAsStateWithLifecycle()
    val wifiQuality by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
    val cellularQuality by AppSettings.audioQualityCellular.collectAsStateWithLifecycle()
    val metered by AppSettings.meteredConnection.collectAsStateWithLifecycle()
    val streamSearchTimeout by AppSettings.streamSearchTimeoutSeconds.collectAsStateWithLifecycle()
    val losslessUpgradeTimeout by AppSettings.losslessUpgradeTimeoutSeconds.collectAsStateWithLifecycle()
    val upgradeLengthSlackSeconds by AppSettings.upgradeLengthSlackSeconds.collectAsStateWithLifecycle()
    val preloadWifi by AppSettings.losslessPreloadWifiSeconds.collectAsStateWithLifecycle()
    val preloadMobile by AppSettings.losslessPreloadMobileSeconds.collectAsStateWithLifecycle()
    val preloadWhole by AppSettings.losslessPreloadWholeWifi.collectAsStateWithLifecycle()
    val preloadStatus by moe.susil.sonora.playback.LosslessPreloading.status.collectAsStateWithLifecycle()

    val webdavUrl by AppSettings.webdavUrl.collectAsStateWithLifecycle()
    val webdavUsername by AppSettings.webdavUsername.collectAsStateWithLifecycle()
    val webdavPassword by AppSettings.webdavPassword.collectAsStateWithLifecycle()
    val smbHost by AppSettings.smbHost.collectAsStateWithLifecycle()
    val smbShare by AppSettings.smbShare.collectAsStateWithLifecycle()
    val smbUsername by AppSettings.smbUsername.collectAsStateWithLifecycle()
    val smbPassword by AppSettings.smbPassword.collectAsStateWithLifecycle()

    /** Last known reachability per source, filled in as the probes come back. */
    val health = remember { mutableStateMapOf<String, SourceHealth>() }
    val losslessOutput by LosslessOutput.state.collectAsStateWithLifecycle()

    // Every source that has a server to reach is probed, so an addon gets a
    // reachability line — which is the only feedback that a URL just pasted in
    // was any good, and the only place a manifest that fails validation gets to
    // say why. Except an addon waiting on a lossless output: it is not to be
    // contacted at all until one is connected, and connecting one re-runs this.
    val probeKey = configs.filter { it.kind.needsServer }
        .joinToString {
            "${it.id}@${it.baseUrl}@${it.checkValidLossless}@" +
                "${it.proxy.mode}@${it.proxy.protocol}@${it.proxy.host}@${it.proxy.port}@" +
                "${it.proxy.username}@${it.proxy.password.isNotEmpty()}"
        } + "@${losslessOutput.capable}"
    LaunchedEffect(probeKey) {
        configs.filter { it.kind.needsServer && it.isComplete && !it.awaitsLosslessOutput }.forEach { config ->
            val source = SourceRegistry.instance(config.id) ?: return@forEach
            health[config.id] = withContext(Dispatchers.IO) {
                runCatching { source.health() }
                    .getOrElse { SourceHealth.Unreachable(it.message ?: "Failed") }
            }
            // An addon names itself, so the row takes that name rather than a
            // hostname — and rather than a field asking the user to make one up.
            //
            // Written here, off the probe that has just fetched the manifest
            // anyway, because this is the one place that both talks to every
            // configured source and is allowed to change what is stored. It
            // settles after one pass: the next probe finds the label already
            // equal and writes nothing, so there is no loop between this and
            // the [configs] it is reading. A rename on the addon's side is
            // picked up the next time this screen is opened.
            if (source is AddonSource) {
                val named = withContext(Dispatchers.IO) { runCatching { source.manifestName() }.getOrNull() }
                if (named != null && named != config.label) {
                    // Off the stored config, not the one this pass started with:
                    // the probe above may have just refreshed it, and the user
                    // may have picked a quality in the meantime.
                    SourceRegistry.config(config.id)?.let { SourceRegistry.update(it.copy(label = named)) }
                }
            }
        }
    }

    // The ceiling in force *right now*, which is the only one this screen can
    // speak for: the rows below are switches the user set once, and whether a
    // given source is reached also depends on which connection is up. Reading
    // it here rather than baking it into the switches is deliberate — the
    // preset write that used to do that is what made a mobile-data rung follow
    // the user onto Wi-Fi. See [AudioQuality.permits].
    val ceiling = if (metered == true) cellularQuality else wifiQuality

    /** Whether the ceiling in force right now would cap a lossless stream anyway. */
    val cappedByQuality = ceiling != AudioQuality.LOSSLESS
    // Asked of the kinds themselves rather than of the module specifically, so
    // a source added later answers this on its own terms instead of being
    // invisible to it.
    val anyLosslessSource = configs.any { it.enabled && it.isComplete && it.kind.canServeLossless }

    val scroll = rememberScrollState()
    var viewport by remember { mutableStateOf(Rect.Zero) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { viewport = it.boundsInWindow() }
            .verticalScroll(scroll)
            .padding(contentPadding),
    ) {
        SettingsPageTitle(stringResource(R.string.source))

        streamStats?.sourceName?.takeIf(String::isNotBlank)?.let { source ->
            SettingsGroup(topSpacing = 8.dp) {
                SettingsRow(
                    title = stringResource(R.string.sources_current_stream),
                    subtitle = source,
                )
            }
        }

        SettingsGroup(
            header = stringResource(R.string.sources_order_header),
            footer = buildString {
                append(stringResource(R.string.sources_order_footer))
                if (cappedByQuality) {
                    append("\n\n")
                    append(stringResource(R.string.sources_quality_capped))
                } else if (!anyLosslessSource) {
                    append("\n\n")
                    append(stringResource(R.string.sources_no_lossless))
                }
            },
        ) {
            // One preference group across the two lossless extensions and all
            // manually added sources. Both JioSaavns and YouTube stay fixed.
            val addons = configs.filter { it.kind.isReorderableAddon }
            val fixed = configs.filterNot { it.kind.isReorderableAddon }
                .sortedBy { it.kind.rank }

            val row: @Composable (Int, SourceConfig, (@Composable () -> Unit)?) -> Unit =
                { position, config, handle ->
                    SourceRow(
                        position = position,
                        config = config,
                        health = health[config.id],
                        // Switched on, but not reached on this connection. Said
                        // on the row rather than by moving the switch, so the
                        // switch keeps meaning "I want this source" and the
                        // connection keeps meaning "…and here is what it costs
                        // today".
                        skippedByQuality = config.enabled && !ceiling.permits(config.kind),
                        awaitingOutput = if (config.enabled && config.awaitsLosslessOutput) losslessOutput else null,
                        onMetered = metered == true,
                        ceiling = ceiling,
                        // Anything the user configured is theirs to edit or
                        // delete. JioSaavn and YouTube have no address to
                        // change, so a tap on them would open an empty editor.
                        onClick = if (config.kind.needsServer) ({ onEditSource(config) }) else null,
                        onChooseQuality = { onChooseSourceQuality(config) },
                        onEditProxy = { onEditSourceProxy(config) },
                        // YouTube gets no switch at all — see
                        // [SourceRegistry.setEnabled] for why one would be a lie.
                        onToggle = if (config.kind == SourceKind.YOUTUBE) {
                            null
                        } else {
                            ({ enabled ->
                                if (config.kind == SourceKind.JIOSAAVN && enabled && !config.enabled) {
                                    onConfirmJioSaavn()
                                } else {
                                    SourceRegistry.setEnabled(config.id, enabled)
                                }
                            })
                        },
                        handle = handle,
                    )
                }

            ReorderableSourceGroup(
                configs = addons,
                startPosition = 1,
                scroll = scroll,
                viewport = { viewport },
                onReorder = { SourceRegistry.reorderAddons(it.map(SourceConfig::id)) },
                row = row,
            )

            // No leading divider when reorderable rows came first: each of those
            // wrappers ends with one, which is what makes them all the same height
            // for the drag to measure against.
            fixed.forEachIndexed { index, config ->
                if (index > 0) RowDivider()
                row(addons.size + index + 1, config, null)
            }

            // The one shut-out an addon can't tell apart from "not lossless":
            // headphones on LDAC, LHDC or SSC UHQ whose codec Android won't name without
            // the Nearby devices permission. Offered only then, and only from
            // here, where the reason for asking is on screen.
            val waiting = configs.any { it.enabled && it.awaitsLosslessOutput }
            if (waiting && losslessOutput.bluetoothCodecUnknown) {
                RowDivider()
                BluetoothCodecPermissionRow()
            }
            // Headphones that offer a codec that would pass but are using
            // another — they picked it themselves when they connected. Only the
            // phone's Developer options can switch it, so point there.
            val better = losslessOutput.betterBluetoothCodec
            val current = losslessOutput.bluetoothCodec
            if (waiting && better != null && current != null) {
                RowDivider()
                BluetoothCodecUpgradeRow(current = current, better = better)
            }

            RowDivider()
            AddSourceRow(
                onClick = { onEditSource(SourceConfig(kind = SourceKind.ADDON)) },
            )
        }

        SettingsGroup {
            SliderRow(
                icon = SfIcons.Clock,
                title = stringResource(R.string.stream_search_timeout),
                subtitle = stringResource(R.string.stream_search_timeout_subtitle),
                value = stringResource(R.string.seconds_short, streamSearchTimeout),
                sliderValue = streamSearchTimeout.toFloat(),
                onSliderValue = { AppSettings.setStreamSearchTimeoutSeconds(it.roundToInt()) },
                valueRange = 5f..30f,
                steps = 24,
            )
            RowDivider()
            SliderRow(
                icon = SfIcons.Clock,
                title = stringResource(R.string.lossless_upgrade_timeout),
                subtitle = stringResource(R.string.lossless_upgrade_timeout_subtitle),
                value = stringResource(R.string.seconds_short, losslessUpgradeTimeout),
                sliderValue = losslessUpgradeTimeout.toFloat(),
                onSliderValue = { AppSettings.setLosslessUpgradeTimeoutSeconds(it.roundToInt()) },
                valueRange = 7f..30f,
                steps = 22,
            )
        }

        // A personal library rather than a catalogue in the order above: it
        // holds the listener's own files instead of answering for YouTube's,
        // so it takes no part in the ranking and gets its own group. The
        // editor is raised to the activity like every other alert.
        RemoteLibrarySection(
            icon = SfIcons.Cloud,
            title = stringResource(R.string.webdav),
            description = stringResource(R.string.webdav_description),
            subtitle = if (webdavUrl.isBlank()) {
                stringResource(R.string.webdav_not_configured)
            } else if (webdavUsername.isNotBlank()) {
                "$webdavUrl · $webdavUsername"
            } else {
                webdavUrl
            },
            listSubtitle = stringResource(R.string.webdav_subtitle),
            disconnectTitle = stringResource(R.string.webdav_disconnect),
            configured = webdavUrl.isNotBlank(),
            testFailedRes = R.string.webdav_test_failed,
            onEdit = onEditWebDav,
            onTest = {
                WebDavRepository.testConnection(webdavUrl, webdavUsername, webdavPassword)
            },
            onDisconnect = { AppSettings.clearWebDav() },
        )

        // A personal library on a file share, filed next to the WebDAV one
        // for the same reason: it holds the listener's own files instead of
        // answering for YouTube's, so it takes no part in the ranking above.
        RemoteLibrarySection(
            icon = SfIcons.Storage,
            title = stringResource(R.string.smb),
            description = stringResource(R.string.smb_description),
            subtitle = if (smbHost.isBlank() || smbShare.isBlank()) {
                stringResource(R.string.smb_not_configured)
            } else if (smbUsername.isNotBlank()) {
                "$smbHost · $smbShare · $smbUsername"
            } else {
                "$smbHost · $smbShare"
            },
            listSubtitle = stringResource(R.string.smb_subtitle),
            disconnectTitle = stringResource(R.string.smb_disconnect),
            configured = smbHost.isNotBlank() && smbShare.isNotBlank(),
            testFailedRes = R.string.smb_test_failed,
            onEdit = onEditSmb,
            onTest = {
                SmbRepository.testConnection(
                    smbHost,
                    smbShare,
                    AppSettings.smbBasePath.value,
                    smbUsername,
                    smbPassword,
                )
            },
            onDisconnect = { AppSettings.clearSmb() },
        )

        SettingsGroup(
            header = stringResource(R.string.lossless_preloading),
            footer = stringResource(R.string.lossless_preloading_description),
        ) {
            SliderRow(
                icon = SfIcons.Tune,
                title = stringResource(R.string.preload_wifi),
                value = if (preloadWifi == 0) stringResource(R.string.preload_off) else stringResource(R.string.seconds_short, preloadWifi),
                sliderValue = preloadWifi.toFloat(),
                onSliderValue = { AppSettings.setLosslessPreloadSeconds(true, it.roundToInt()) },
                valueRange = 0f..30f, steps = 5,
            )
            SliderRow(
                icon = SfIcons.Tune,
                title = stringResource(R.string.preload_mobile),
                value = if (preloadMobile == 0) stringResource(R.string.preload_off) else stringResource(R.string.seconds_short, preloadMobile),
                sliderValue = preloadMobile.toFloat(),
                onSliderValue = { AppSettings.setLosslessPreloadSeconds(false, it.roundToInt()) },
                valueRange = 0f..30f, steps = 5,
            )
            SettingsRow(
                icon = SfIcons.Storage,
                title = stringResource(R.string.preload_whole_wifi),
                subtitle = stringResource(R.string.preload_whole_wifi_description),
                trailing = { IosSwitch(checked = preloadWhole, onCheckedChange = AppSettings::setLosslessPreloadWholeWifi) },
                onClick = { AppSettings.setLosslessPreloadWholeWifi(!preloadWhole) },
            )
            SettingsRow(
                icon = SfIcons.Tune,
                title = stringResource(R.string.preload_diagnostics),
                subtitle = listOfNotNull(preloadStatus.title.takeIf { it.isNotBlank() }, preloadStatus.source,
                    preloadStatus.stage, preloadStatus.requestedBytes.takeIf { it > 0 }?.let {
                        "${preloadStatus.bufferedBytes / 1024} / ${it / 1024} KiB"
                    }).joinToString(" · "),
                titleMaxLines = 2,
            )
        }

        SettingsGroup(
            header = stringResource(R.string.source_matching),
            footer = stringResource(R.string.upgrade_length_slack_footer, AppSettings.DEFAULT_UPGRADE_LENGTH_SLACK_SECONDS),
        ) {
            SliderRow(
                icon = SfIcons.Tune,
                title = stringResource(R.string.upgrade_length_slack),
                subtitle = stringResource(R.string.upgrade_length_slack_subtitle),
                value = stringResource(R.string.seconds_short, upgradeLengthSlackSeconds),
                sliderValue = upgradeLengthSlackSeconds.toFloat(),
                onSliderValue = {
                    AppSettings.setUpgradeLengthSlackSeconds(it.roundToInt())
                },
                valueRange = AppSettings.MIN_UPGRADE_LENGTH_SLACK_SECONDS.toFloat()..
                    AppSettings.MAX_UPGRADE_LENGTH_SLACK_SECONDS.toFloat(),
                steps = AppSettings.MAX_UPGRADE_LENGTH_SLACK_SECONDS -
                    AppSettings.MIN_UPGRADE_LENGTH_SLACK_SECONDS - 1,
            )
        }

        Spacer(Modifier.height(32.dp))
    }

}


/**
 * A personal library section: the server row, plus test and disconnect rows
 * once something is configured. Shared by WebDAV and SMB, which differ only
 * in what "configured" means and which repository answers the test — the
 * test state lives here rather than in the screen, so each section tracks
 * its own result.
 */
@Composable
private fun RemoteLibrarySection(
    icon: ImageVector,
    title: String,
    description: String,
    subtitle: String,
    listSubtitle: String,
    disconnectTitle: String,
    configured: Boolean,
    testFailedRes: Int,
    onEdit: () -> Unit,
    onTest: suspend () -> Result<Unit>,
    onDisconnect: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    SettingsGroup(header = title, footer = description) {
        SettingsRow(icon = icon, title = title, subtitle = subtitle, onClick = onEdit)
        if (configured) {
            RowDivider()
            SettingsRow(
                icon = SfIcons.Dns,
                title = if (testing) {
                    stringResource(R.string.testing)
                } else {
                    testResult ?: stringResource(R.string.test)
                },
                subtitle = listSubtitle,
                onClick = {
                    if (testing) return@SettingsRow
                    testing = true
                    testResult = null
                    scope.launch {
                        onTest().fold(
                            onSuccess = {
                                testResult = context.getString(R.string.connected)
                            },
                            onFailure = {
                                testResult = context.getString(
                                    testFailedRes,
                                    it.message ?: context.getString(R.string.failed),
                                )
                            },
                        )
                        testing = false
                    }
                },
            )
            RowDivider()
            SettingsRow(
                icon = SfIcons.DeleteSweep,
                title = disconnectTitle,
                onClick = {
                    onDisconnect()
                    testResult = null
                },
            )
        }
    }
}
private const val ADDON_REORDER_MOVE_MS = 220
private const val ADDON_REORDER_SETTLE_MS = 280

/** The row that was released, moving from the last finger position into its slot. */
private class SourceDrop(val id: String, val offset: Animatable<Float, AnimationVector1D>)

/** Top of each slot, accounting for the different heights of the addon rows. */
internal fun addonRowSlotTops(order: List<String>, heights: Map<String, Float>): Map<String, Float> {
    var top = 0f
    return order.associateWith { id ->
        top.also { top += (heights[id] ?: 0f).coerceAtLeast(0f) }
    }
}

/**
 * The addon rows, draggable by their handles to set which is asked first.
 *
 * The mechanics are [LyricsSourcesDialog][moe.susil.sonora.ui.components.LyricsSourcesDialog]'s,
 * because that list solved the same problem first and its notes are worth
 * reading: the gesture keeps only how far the finger has travelled and which
 * slot it started on, and both where the row is drawn and which slot it
 * occupies are derived from those two numbers, so they cannot drift apart
 * however many swaps happen along the way.
 *
 * Two things differ here. The list is on a vertically scrolling screen rather
 * than in a dialog, which is why the drag lives on the handle alone —
 * [detectDragGestures] there consumes the vertical drag before the scroll
 * container sees it, while a drag anywhere on the row would make the list
 * impossible to scroll past. And the order is only written back when the
 * gesture ends: [SourceRegistry.reorderAddons] persists to encrypted prefs and
 * rebuilds the source instances, which is not work to do on every frame of a
 * drag.
 *
 * No handle is drawn for a single addon. There is nothing to reorder, and a
 * grip that cannot move anything is a control that lies.
 */
@Composable
private fun ReorderableSourceGroup(
    configs: List<SourceConfig>,
    startPosition: Int,
    scroll: ScrollState,
    viewport: () -> Rect,
    onReorder: (List<SourceConfig>) -> Unit,
    row: @Composable (Int, SourceConfig, (@Composable () -> Unit)?) -> Unit,
) {
    if (configs.isEmpty()) return
    if (configs.size == 1) {
        row(startPosition, configs.first(), null)
        RowDivider()
        return
    }

    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val configIds = configs.map(SourceConfig::id)
    val latestConfigs by rememberUpdatedState(configs)
    val commitOrder by rememberUpdatedState(onReorder)
    // Retain the state object across registry emissions. A constant-key drag
    // coroutine must never be left updating a remember(configs) state that the
    // next reorder has already replaced.
    var liveIds by remember { mutableStateOf(configIds) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var settling by remember { mutableStateOf<SourceDrop?>(null) }
    var originalOrder by remember { mutableStateOf(emptyList<String>()) }
    var totalDrag by remember { mutableFloatStateOf(0f) }
    var startIndex by remember { mutableIntStateOf(0) }
    var slotShift by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<String, Float>() }
    var lockedHeights by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var fingerY by remember { mutableFloatStateOf(Float.NaN) }
    val handles = remember { mutableMapOf<String, LayoutCoordinates>() }
    val viewportNow by rememberUpdatedState(viewport)
    val density = LocalDensity.current
    val edge = with(density) { 72.dp.toPx() }
    val maxScrollPerSecond = with(density) { 560.dp.toPx() }
    val moveUp = stringResource(R.string.source_move_up)
    val moveDown = stringResource(R.string.source_move_down)

    fun moveBy(id: String, delta: Float) {
        if (dragged != id) return
        val height = { rowId: String -> lockedHeights[rowId] ?: 0f }
        var at = liveIds.indexOf(id)
        if (at < 0 || lockedHeights.isEmpty()) return
        val others = liveIds.filterNot { it == id }
        totalDrag = (totalDrag + delta).coerceIn(
            -others.take(startIndex).sumOf { height(it).toDouble() }.toFloat(),
            others.drop(startIndex).sumOf { height(it).toDouble() }.toFloat(),
        )
        while (true) {
            val offset = totalDrag - slotShift
            val below = liveIds.getOrNull(at + 1)?.let(height)
            val above = liveIds.getOrNull(at - 1)?.let(height)
            if (below != null && below > 0f && offset > below * SWAP_THRESHOLD) {
                liveIds = liveIds.toMutableList().apply { add(at + 1, removeAt(at)) }
                slotShift += below
                at++
            } else if (above != null && above > 0f && offset < -above * SWAP_THRESHOLD) {
                liveIds = liveIds.toMutableList().apply { add(at - 1, removeAt(at)) }
                slotShift -= above
                at--
            } else break
        }
    }
    val moveDrag by rememberUpdatedState<(String, Float) -> Unit>(::moveBy)

    fun moveAdjacent(id: String, direction: Int): Boolean {
        if (dragged != null) return false
        val current = latestConfigs
        val from = current.indexOfFirst { it.id == id }
        val to = from + direction
        if (from < 0 || to !in current.indices) return false
        val order = current.toMutableList().apply { add(to, removeAt(from)) }
        liveIds = order.map(SourceConfig::id)
        settling = null
        commitOrder(order)
        return true
    }

    LaunchedEffect(dragged) {
        val id = dragged ?: return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (dragged == id) {
            val frame = withFrameNanos { it }
            val seconds = ((frame - previous) / 1e9f).coerceIn(0f, 0.05f)
            previous = frame
            val bounds = viewportNow()
            val y = fingerY
            if (!y.isFinite() || bounds.height <= 0f) continue
            val speed = when {
                y < bounds.top + edge -> -((bounds.top + edge - y) / edge).coerceIn(0f, 1f)
                y > bounds.bottom - edge -> ((y - bounds.bottom + edge) / edge).coerceIn(0f, 1f)
                else -> 0f
            } * maxScrollPerSecond
            if (speed != 0f) {
                val scrolled = scroll.scrollBy(speed * seconds)
                if (scrolled != 0f) moveDrag(id, scrolled)
            }
        }
    }

    LaunchedEffect(configIds) {
        // A real addition/removal during a drag invalidates its measured slots.
        if (dragged != null && configIds.toSet() != liveIds.toSet()) {
            dragged = null
            settling = null
            totalDrag = 0f
            slotShift = 0f
        }
        if (dragged == null) liveIds = configIds
    }

    LaunchedEffect(settling, reduced) {
        val release = settling ?: return@LaunchedEffect
        if (reduced) release.offset.snapTo(0f)
        else release.offset.animateTo(0f, tween(ADDON_REORDER_SETTLE_MS, easing = FastOutSlowInEasing))
        if (settling === release) settling = null
    }

    val byId = configs.associateBy(SourceConfig::id)
    val renderIds = liveIds.filter { it in byId } + configIds.filterNot { it in liveIds }
    val slotTops = addonRowSlotTops(renderIds, heights.toMap())
    val movingFill = MaterialTheme.colorScheme.surfaceContainerHigh

    renderIds.forEachIndexed { index, id ->
        val config = byId.getValue(id)
        key(id) {
            val isDragging = dragged == id
            val rankDescription = stringResource(R.string.source_priority_rank, startPosition + index)
            val release = settling?.takeIf { it.id == id }
            val slotTop = slotTops.getValue(id)
            // Animate absolute slot positions instead of the pointer: after a
            // swap, layout moves immediately but the translation cancels that
            // jump, so neighbouring rows glide into their new slots.
            val animatedTop = animateFloatAsState(
                targetValue = slotTop,
                animationSpec = if (reduced || isDragging || release != null ||
                    (dragged == null && settling == null)
                ) snap() else tween(ADDON_REORDER_MOVE_MS, easing = FastOutSlowInEasing),
                label = "addonPrioritySlot",
            )
            val visualOffset: () -> Float = {
                when {
                    isDragging -> totalDrag - slotShift
                    release != null -> release.offset.value
                    else -> animatedTop.value - slotTop
                }
            }
            val currentOffset by rememberUpdatedState(visualOffset)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging || release != null) 1f else 0f)
                    .onSizeChanged { heights[id] = it.height.toFloat() }
                    .graphicsLayer { translationY = visualOffset() }
                    // A lifted row must cover, not ghost through, its neighbours.
                    .then(if (isDragging || release != null) Modifier.background(movingFill) else Modifier),
            ) {
                row(startPosition + index, config) {
                    Icon(
                        imageVector = SfIcons.DragHandle,
                        contentDescription = stringResource(R.string.drag_to_reorder),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDragging) 0.85f else 0.35f),
                        modifier = Modifier
                            .size(40.dp)
                            .semantics {
                                stateDescription = rankDescription
                                customActions = buildList {
                                    if (index > 0) add(CustomAccessibilityAction(moveUp) { moveAdjacent(id, -1) })
                                    if (index < renderIds.lastIndex) add(CustomAccessibilityAction(moveDown) { moveAdjacent(id, 1) })
                                }
                            }
                            .onGloballyPositioned { handles[id] = it }
                            .pointerInput(id) {
                                detectDragGestures(
                                    onDragStart = { position ->
                                        fingerY = handles[id]?.takeIf { it.isAttached }?.localToWindow(position)?.y ?: Float.NaN
                                        val indexAtStart = liveIds.indexOf(id)
                                        if (indexAtStart >= 0) {
                                            // Grabbing a row that is still settling
                                            // starts at its drawn position.
                                            val atFinger = currentOffset()
                                            originalOrder = liveIds
                                            startIndex = indexAtStart
                                            lockedHeights = heights.toMap()
                                            totalDrag = atFinger
                                            slotShift = 0f
                                            settling = null
                                            dragged = id
                                        }
                                    },
                                    onDrag = { change, delta ->
                                        change.consume()
                                        if (dragged != id) return@detectDragGestures
                                        fingerY = handles[id]?.takeIf { it.isAttached }?.localToWindow(change.position)?.y ?: Float.NaN
                                        moveDrag(id, delta.y)
                                    },
                                    onDragEnd = {
                                        if (dragged == id) {
                                            if (!reduced) settling = SourceDrop(id, Animatable(totalDrag - slotShift))
                                            dragged = null
                                            totalDrag = 0f
                                            slotShift = 0f
                                            val current = latestConfigs.associateBy(SourceConfig::id)
                                            val final = liveIds.mapNotNull(current::get)
                                            // Persist once, after a real order change.
                                            if (final.map(SourceConfig::id) != latestConfigs.map(SourceConfig::id)) {
                                                commitOrder(final)
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        if (dragged == id) {
                                            // Slot returns to the original top; the
                                            // entire finger displacement now settles.
                                            if (!reduced) settling = SourceDrop(id, Animatable(totalDrag))
                                            liveIds = originalOrder
                                            dragged = null
                                            totalDrag = 0f
                                            slotShift = 0f
                                        }
                                    },
                                )
                            }
                            .padding(10.dp),
                    )
                }
                RowDivider()
            }
        }
    }
}

/**
 * How far past a neighbour the finger has to carry a row before the two trade
 * places, as a share of the height of the row being passed.
 *
 * Deliberately more than half, for the reason spelled out in
 * [LyricsSourcesDialog][moe.susil.sonora.ui.components.LyricsSourcesDialog]:
 * at exactly half, a row that has just swapped lands precisely on the boundary
 * of swapping back, so the shake in any real finger flips it back and forth for
 * as long as it is held near a crossing.
 */
private const val SWAP_THRESHOLD = 0.6f

/**
 * The one row on this screen that adds something rather than describing
 * something.
 *
 * Deliberately at the bottom of the same group as the sources rather than off
 * in a section of its own: what it adds goes to the *top* of that list, and a
 * row sitting under the numbered ones is the clearest way to say "and you can
 * put another one in here".
 */
@Composable
private fun AddSourceRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Aligned with the numbers above it rather than with their icons, so
        // the plus reads as belonging to the same column the list is indexed by.
        Spacer(Modifier.width(24.dp))
        Icon(
            imageVector = SfIcons.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(ICON_SIZE),
        )
        Spacer(Modifier.width(ICON_GAP))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.add_addon),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.add_addon_detail),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
    }
}

/**
 * Asks for Nearby devices so the Bluetooth codec can be read — the only way an
 * LDAC, LHDC or SSC UHQ headset qualifies for an addon's `checkValidLossless`. Draws
 * nothing where the permission does not exist (before Android 12) or is
 * already granted, since asking again would do nothing.
 */
@Composable
private fun BluetoothCodecPermissionRow() {
    val context = LocalContext.current
    val permission = "android.permission.BLUETOOTH_CONNECT"
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    fun isGranted() =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(isGranted()) }
    var denied by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        denied = !ok
        if (ok) LosslessOutput.refresh()
    }
    // Back from system Settings, where it may have been switched on.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val now = isGranted()
        if (now && !granted) LosslessOutput.refresh()
        granted = now
        if (now) denied = false
    }
    // Asked as soon as the screen shows the shut-out it would fix, and again
    // on every later visit, since this row is composed afresh each time. After
    // a second refusal Android answers without a dialog, which lands in
    // [denied] and the Settings prompt below.
    LaunchedEffect(Unit) {
        if (!isGranted()) ask.launch(permission)
    }
    if (granted) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (denied) {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.fromParts("package", context.packageName, null)),
                    )
                } else {
                    ask.launch(permission)
                }
            }
            .heightIn(min = 60.dp)
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(24.dp))
        Icon(
            imageVector = SfIcons.Bluetooth,
            contentDescription = null,
            tint = if (denied) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(ICON_SIZE),
        )
        Spacer(Modifier.width(ICON_GAP))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(
                    if (denied) R.string.lossless_output_permission_denied else R.string.lossless_output_permission,
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = if (denied) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(
                    if (denied) R.string.lossless_output_permission_denied_detail else R.string.lossless_output_permission_detail,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * "Switch to LDAC": the headphones offer a codec that passes the lossless
 * gate, but the phone is on another. Opens Developer options, where
 * Bluetooth audio codec is the only switch for it — or About phone, to turn
 * Developer options on first.
 */
@Composable
private fun BluetoothCodecUpgradeRow(current: String, better: String) {
    val context = LocalContext.current
    var developerOptions by remember { mutableStateOf(CodecSettings.developerOptionsEnabled(context)) }
    // Back from Settings, where Developer options may have just been turned on.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        developerOptions = CodecSettings.developerOptionsEnabled(context)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { CodecSettings.open(context) }
            .heightIn(min = 60.dp)
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(24.dp))
        Icon(
            imageVector = SfIcons.Bluetooth,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(ICON_SIZE),
        )
        Spacer(Modifier.width(ICON_GAP))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.bt_codec_upgrade_title, better),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(
                    if (developerOptions) R.string.bt_codec_upgrade_detail else R.string.bt_codec_upgrade_detail_enable,
                    better,
                    current,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SourceRow(
    position: Int,
    config: SourceConfig,
    health: SourceHealth?,
    onClick: (() -> Unit)?,
    onChooseQuality: () -> Unit,
    onEditProxy: () -> Unit,
    /** Null for a source that cannot be switched off, which gets a label instead. */
    onToggle: ((Boolean) -> Unit)?,
    /** On, but skipped by the ceiling the current connection is set to. */
    skippedByQuality: Boolean = false,
    /** On, but its addon needs a lossless output and this is what is connected instead. Null when not waiting. */
    awaitingOutput: LosslessOutput.State? = null,
    /** Which of the two ceilings [ceiling] is, so the row can name it. */
    onMetered: Boolean = false,
    ceiling: AudioQuality = AudioQuality.LOSSLESS,
    /**
     * The drag grip, for a row whose position is the user's to set. Passed in
     * rather than drawn here because the gesture belongs to the list that knows
     * the other rows — see [ReorderableSourceGroup] — and null for every row whose
     * rank is fixed by its kind.
     */
    handle: (@Composable () -> Unit)? = null,
) {
    // Dimmed for the same reason an off source is: it is not in the walk. The
    // switch stays where the user left it, so the row reads "on, but not
    // today" rather than "off".
    val dimmed = !config.enabled || skippedByQuality || awaitingOutput != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .heightIn(min = 60.dp)
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$position",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .width(18.dp)
                .alpha(if (dimmed) 0.4f else 1f),
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = when (config.kind) {
                SourceKind.ADDON -> SfIcons.Extension
                SourceKind.CUSTOM_MODULE -> SfIcons.Extension
                SourceKind.MODULE,
                SourceKind.QOBUZ_EXTENSION,
                SourceKind.LOSSLESS_FLAC_EXTENSION,
                SourceKind.MORNYE_JIOSAAVN -> SfIcons.Extension
                SourceKind.JIOSAAVN -> SfIcons.GraphicEq // or some other icon
                SourceKind.YOUTUBE -> SfIcons.PlayCircle
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .size(ICON_SIZE)
                .alpha(if (dimmed) 0.4f else 1f),
        )
        Spacer(Modifier.width(ICON_GAP))
        Column(
            Modifier
                .weight(1f)
                .alpha(if (dimmed) 0.4f else 1f),
        ) {
            val statusDotColor = when {
                awaitingOutput != null -> MaterialTheme.colorScheme.error
                !config.enabled || skippedByQuality -> MaterialTheme.colorScheme.outlineVariant
                health is SourceHealth.Rejected -> MaterialTheme.colorScheme.error
                health is SourceHealth.Unreachable -> MaterialTheme.colorScheme.tertiary
                health is SourceHealth.Ok -> MaterialTheme.colorScheme.primary
                else -> null
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = config.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (statusDotColor != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(statusDotColor, CircleShape),
                    )
                }
            }
            // Read off the stored manifest, so it can still be set while the
            // addon is down or waiting on a lossless output. One line whatever
            // the label's length, so it adds the same height to every addon;
            // the full label is in the list it opens.
            val quality = config.activeQuality
            if (config.isComplete && quality != null) {
                Row(
                    modifier = Modifier
                        .clickable(
                            onClickLabel = stringResource(R.string.audio_quality),
                            onClick = onChooseQuality,
                        )
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = SfIcons.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = quality.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = SfIcons.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(10.dp),
                    )
                }
            }
            Text(
                // The ceiling outranks the health line: a source that isn't
                // going to be asked at all is not usefully described by
                // whether its server answered a probe.
                text = when {
                    // Outranks the ceiling: this one is not reached on *any*
                    // connection until the output changes.
                    awaitingOutput != null -> when {
                        awaitingOutput.bluetoothCodecUnknown ->
                            stringResource(R.string.source_needs_lossless_bt_unknown)
                        awaitingOutput.bluetoothCodec != null && awaitingOutput.betterBluetoothCodec != null ->
                            stringResource(
                                R.string.source_needs_lossless_bt_upgrade,
                                awaitingOutput.bluetoothCodec,
                                awaitingOutput.betterBluetoothCodec,
                            )
                        awaitingOutput.bluetoothCodec != null ->
                            stringResource(R.string.source_needs_lossless_bt_codec, awaitingOutput.bluetoothCodec)
                        else -> stringResource(R.string.source_needs_lossless_output)
                    }
                    skippedByQuality -> stringResource(
                        R.string.source_skipped_by_quality,
                        stringResource(if (onMetered) R.string.mobile_data else R.string.wifi),
                        ceiling.localizedLabel(),
                    )
                    else -> config.statusLine(health)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    // A warning, not a fault: the addon is fine, the output is
                    // what has to change — but it is something to act on.
                    awaitingOutput != null -> MaterialTheme.colorScheme.error
                    // Only a rejection is coloured, and only when it is what
                    // the line actually says. A server that is merely down
                    // will be up again without anyone doing anything, and
                    // painting that red trains people to ignore the colour by
                    // the time it means something.
                    skippedByQuality -> MaterialTheme.colorScheme.onSurfaceVariant
                    health is SourceHealth.Rejected -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                // No line limit: an error is only useful read in full, so the
                // row grows to fit it. [ReorderableAddons] measures each row's
                // own height, so a tall row still drags correctly.
            )
            // The addon's own `allowDownloads`, on a line of its own and both
            // ways round, so whether downloads come from it is answered here
            // rather than found out from where a downloaded file came from.
            // Read off the stored manifest, so it holds while the server is
            // down too.
            if (config.kind == SourceKind.ADDON && config.isComplete) {
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (config.allowDownloads) {
                            SfIcons.Download
                        } else {
                            SfIcons.FileDownloadOff
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(
                            if (config.allowDownloads) R.string.source_downloads_on else R.string.source_downloads_off,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            // Per-source routing is shown on the row rather than buried in the
            // editor: "this addon uses a different proxy" is part of what the
            // row means, and the line is also the way in to change it.
            if (config.kind.isUserAdded && config.isComplete) {
                Row(
                    modifier = Modifier
                        .clickable(
                            onClickLabel = stringResource(R.string.source_proxy_edit),
                            onClick = onEditProxy,
                        )
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = SfIcons.Dns,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = when (config.proxy.mode) {
                            ProxyMode.INHERIT -> stringResource(R.string.source_proxy_summary_inherit)
                            ProxyMode.DIRECT -> stringResource(R.string.source_proxy_summary_direct)
                            ProxyMode.CUSTOM -> if (config.proxy.host.isBlank() || config.proxy.port == 0) {
                                stringResource(R.string.proxy_not_configured)
                            } else {
                                stringResource(
                                    R.string.source_proxy_summary_custom,
                                    config.proxy.protocol.name,
                                    config.proxy.host,
                                    config.proxy.port,
                                )
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = SfIcons.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(10.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        if (onToggle == null) {
            Text(
                text = stringResource(R.string.always_on),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            IosSwitch(
                checked = config.enabled,
                onCheckedChange = onToggle,
            )
        }
        // Outside the dimming above, and last in the row. A source switched off
        // still has a position worth setting for when it is switched back on,
        // so the grip stays at full strength on a row that is otherwise faded.
        if (handle != null) {
            Spacer(Modifier.width(4.dp))
            handle()
        }
    }
}

@Composable
private fun AudioQuality.localizedLabel(): String = stringResource(
    when (this) {
        AudioQuality.LOW -> R.string.low
        AudioQuality.MEDIUM -> R.string.medium
        AudioQuality.HIGH -> R.string.high
        AudioQuality.LOSSLESS -> R.string.lossless
    },
)

/** The second line of a row: what this source is, or what is wrong with it. */
@Composable
private fun SourceConfig.statusLine(health: SourceHealth?): String = when {
    !isComplete -> stringResource(R.string.source_setup_required)
    kind == SourceKind.JIOSAAVN || kind == SourceKind.MORNYE_JIOSAAVN ->
        stringResource(R.string.jiosaavn_mismatch_warning)
    // Downloads are a line of their own under this one — see [SourceRow].
    health is SourceHealth.Ok -> listOfNotNull(
        health.detail,
        kind.labels.take(3).joinToString(" · "),
    ).joinToString(" · ")
    health is SourceHealth.Rejected -> health.reason
    health is SourceHealth.Unreachable -> stringResource(R.string.source_unreachable, health.reason)
    kind.needsServer -> stringResource(R.string.checking)
    else -> kind.labels.take(3).joinToString(" · ")
}

/**
 * Add or edit a source that has an address.
 *
 * Test is offered rather than required: a server that happens to be asleep is
 * still worth saving, and refusing to store it until it answers would make
 * setting one up from a coffee shop impossible. What Test does buy is the
 * difference between "not answering" and "answering, but not with something
 * this app can use" — a manifest missing the `stream` resource is a mistake
 * worth hearing about before the first track rather than after it.
 */
@Composable
internal fun SourceEditorAlert(
    hazeState: HazeState,
    config: SourceConfig,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onDelete: () -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    val isNew = SourceRegistry.config(config.id) == null
    var baseUrl by remember { mutableStateOf(config.baseUrl) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusIsGood by remember { mutableStateOf(false) }

    val connected = stringResource(R.string.connected)
    val unreadable = stringResource(R.string.source_unrecognised)
    val alreadyAdded = stringResource(R.string.source_already_added)
    val saveFailed = stringResource(R.string.source_save_failed)

    /**
     * Identify what is at the URL, then say so.
     *
     * Both buttons run this — the only difference is whether a success is then
     * stored. Testing and saving asking the *same* question is the point: a
     * Save that skipped identification could store a config whose kind was
     * guessed, and the guess is exactly what this screen no longer makes.
     */
    fun run(thenSave: Boolean) {
        busy = true
        status = null
        scope.launch {
            val identified = withContext(Dispatchers.IO) {
                runCatching { SourceRegistry.identify(baseUrl.trim(), config.takeUnless { isNew }) }
                    .getOrElse { Result.failure(it) }
            }
            val found = identified.getOrNull()
            if (found == null) {
                statusIsGood = false
                status = identified.exceptionOrNull()?.message ?: unreadable
                busy = false
                return@launch
            }

            // Already here? Checked against the *identified* base rather than
            // the typed text, so an addon's root and its manifest.json are
            // recognised as the one source they are — which is the whole reason
            // this runs after identification and not before it. Reported on
            // Test as well as Save: finding out by pressing Test beats finding
            // out by ending up with the same catalogue searched twice on every
            // track.
            SourceRegistry.duplicateOf(found.baseUrl, exceptId = config.id.takeUnless { isNew })
                ?.let { existing ->
                    statusIsGood = false
                    status = String.format(alreadyAdded, existing.displayName)
                    busy = false
                    return@launch
                }

            // Identified, and now asked whether it actually works. The two are
            // different questions: a manifest can be perfectly well formed and
            // its server still be refusing every search.
            val health = withContext(Dispatchers.IO) {
                runCatching { SourceRegistry.probeCandidate(found) }
                    .getOrElse { SourceHealth.Unreachable(it.message ?: "Failed") }
            }
            statusIsGood = health.isOk
            status = when (health) {
                is SourceHealth.Ok -> listOfNotNull(
                    connected,
                    found.kind.label,
                    health.detail,
                ).joinToString(" · ")
                is SourceHealth.Rejected -> health.reason
                is SourceHealth.Unreachable -> health.reason
            }
            busy = false

            // Saved even when the probe came back unhappy, but only once the
            // format is known: a server that is asleep is still worth storing —
            // that was true before and is why Test was never mandatory — while
            // a URL nothing can be made of is not.
            if (thenSave) {
                runCatching {
                    if (isNew) SourceRegistry.add(found) else SourceRegistry.update(found)
                }.onSuccess {
                    onSaved()
                }.onFailure {
                    statusIsGood = false
                    status = saveFailed
                }
            }
        }
    }

    AddonEditorAlert(
        hazeState = hazeState,
        title = if (isNew) {
            stringResource(R.string.add_addon)
        } else {
            config.displayName
        },
        description = stringResource(R.string.addon_url_description),
        urlValue = baseUrl,
        // A result describes the address it was run against, so the moment that
        // address is edited it stops being true and is cleared. Left up, it
        // would report "Connected" over a URL nobody has tried.
        onUrlChange = { baseUrl = it; status = null },
        urlPlaceholder = "https://my-addon.example.com",
        status = status,
        statusIsGood = statusIsGood,
        testing = busy,
        canSubmit = baseUrl.isNotBlank(),
        onTest = { run(thenSave = false) },
        onSave = { run(thenSave = true) },
        onRemove = if (isNew) null else onDelete,
        onDismiss = onDismiss,
    )
}
