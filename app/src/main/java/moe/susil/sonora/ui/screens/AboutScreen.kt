package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import moe.susil.sonora.ui.theme.MidnightTokens
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.theme.brutalistHardShadow
import android.content.ClipboardManager
import android.content.ClipData
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalAccessibilityManager
import coil3.compose.AsyncImage
import moe.susil.sonora.ui.theme.rememberArtworkPalette
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import moe.susil.sonora.ui.components.pressScale
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import moe.susil.sonora.BuildConfig
import moe.susil.sonora.data.AppUpdateChecker
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.playback.PlayerState
import moe.susil.sonora.R
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.ui.onboarding.OnboardingType

private const val GITHUB_URL = "https://github.com/susil0311/Sonora-music"
private const val ISSUES_URL = "https://github.com/susil0311/Sonora-music/issues"
private const val RELEASES_URL = "https://github.com/susil0311/Sonora-music/releases"
private const val LICENSE_URL = "https://github.com/susil0311/Sonora-music/blob/main/LICENSE"
private const val TELEGRAM_URL = "https://t.me/mikey3op"
private const val INSTAGRAM_URL = "https://www.instagram.com/susil.archive_"

private const val ENVELOPE_OPEN_MS = 580
private const val AVATAR_TAP_TARGET = 2
private const val AVATAR_TAP_WINDOW_MS = 5_000L

internal fun profileUrl(raw: String?, vararg hosts: String): String? {
    val url = raw?.trim()?.toHttpUrlOrNull() ?: return null
    if (!url.isHttps || url.port != 443 || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
    if (hosts.isNotEmpty() && (url.host !in hosts || url.query != null || url.fragment != null ||
            !Regex("/[A-Za-z0-9_.]+/?").matches(url.encodedPath))
    ) return null
    return url.toString()
}

private enum class UpdateCheckStatus { IDLE, CHECKING, UP_TO_DATE, ERROR }

@Composable
fun AboutScreen(
    contentPadding: PaddingValues,
    onOpenSupport: () -> Unit,
    onReplaySetup: () -> Unit = {},
    onShowUpdateDialog: () -> Unit,
    onPlayMixtape: suspend (List<Song>) -> Boolean,
    player: PlayerState,
    onToggleMixtapePlayback: (String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val haptics = rememberHaptics()
    fun openLink(url: String) {
        haptics.play(Haptic.Tap)
        runCatching { uriHandler.openUri(url) }.onFailure {
            Toast.makeText(context, R.string.couldnt_open_link, Toast.LENGTH_SHORT).show()
        }
    }
    val tape by SecretMixtapeRepository.state.collectAsStateWithLifecycle()
    var showDeveloper by rememberSaveable { mutableStateOf(false) }

    AboutPage(contentPadding, modifier) {
        AboutHero()

        SettingsGroup(topSpacing = 14.dp) {
            SettingsRow(
                icon = Icons.Rounded.Palette,
                title = stringResource(R.string.setup_revisit),
                subtitle = stringResource(R.string.setup_revisit_hint),
                onClick = onReplaySetup,
            )
            RowDivider()
            AboutUpdateRow(onShowUpdateDialog)
            RowDivider()
            SettingsRow(
                icon = Icons.Rounded.SystemUpdate,
                title = stringResource(R.string.polish_release_notes),
                subtitle = stringResource(R.string.polish_release_notes_subtitle),
                onClick = { openLink(RELEASES_URL) },
            )
        }

        SettingsGroup(header = stringResource(R.string.about_developer_header)) {
            SettingsRow(
                title = tape.labels["sessions_creator_name"] ?: stringResource(R.string.about_developer_name),
                subtitle = tape.labels["sessions_creator_role"] ?: stringResource(R.string.about_developer_role),
                titleMaxLines = Int.MAX_VALUE,
                iconContent = {
                    DeveloperAvatar(size = 40.dp, photo = profileUrl(tape.labels["sessions_creator_avatar"]))
                },
                trailing = {
                    Icon(
                        imageVector = SfIcons.ChevronRight,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    haptics.play(Haptic.Tap)
                    showDeveloper = true
                },
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = GROUP_INSET).padding(top = 8.dp),
            shape = GroupShape,
            color = colors.surfaceContainerLow,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            SettingsRow(
                iconContent = {
                    Image(
                        painter = painterResource(R.drawable.support_developer_sticker),
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        contentScale = ContentScale.Fit,
                    )
                },
                title = voiceText(VoiceLine.ABOUT_FEED_DEVELOPER, stringResource(R.string.about_feed_developer)),
                subtitle = voiceText(VoiceLine.ABOUT_FEED_DEVELOPER_SUBTITLE, stringResource(R.string.about_feed_developer_subtitle)),
                titleMaxLines = Int.MAX_VALUE,
                modifier = Modifier.background(colors.secondaryContainer.copy(alpha = 0.25f)),
                trailing = {
                    Icon(
                        imageVector = SfIcons.ChevronRight,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    haptics.play(Haptic.Tap)
                    onOpenSupport()
                },
            )
        }

        SettingsGroup(
            header = stringResource(R.string.about_links_header),
            headerTopSpacing = 20.dp,
        ) {
            SettingsRow(
                icon = Icons.Rounded.Code,
                title = stringResource(R.string.about_source_code),
                subtitle = stringResource(R.string.about_source_code_subtitle),
                titleMaxLines = Int.MAX_VALUE,
                onClick = { openLink(GITHUB_URL) },
            )
            RowDivider()
            SettingsRow(
                icon = Icons.Rounded.BugReport,
                title = stringResource(R.string.about_report_issue),
                subtitle = stringResource(R.string.about_report_issue_subtitle),
                titleMaxLines = Int.MAX_VALUE,
                onClick = { openLink(ISSUES_URL) },
            )
        }

        SettingsGroup(header = stringResource(R.string.setup_community)) {
            SettingsRow(
                icon = Icons.Rounded.Code,
                title = stringResource(R.string.setup_contributors),
                subtitle = stringResource(R.string.setup_contributors_hint),
                onClick = { openLink("$GITHUB_URL/graphs/contributors") },
            )
        }

        SettingsGroup(header = stringResource(R.string.about_policy_group)) {
            SettingsRow(
                icon = SfIcons.Info,
                title = stringResource(R.string.about_policy_terms),
                subtitle = stringResource(R.string.about_policy_terms_hint),
                onClick = { openLink(moe.susil.sonora.ui.onboarding.TERMS_URL) },
            )
            RowDivider()
            SettingsRow(
                icon = Icons.Rounded.LockOpen,
                title = stringResource(R.string.about_policy_privacy),
                subtitle = stringResource(R.string.about_policy_privacy_hint),
                onClick = { openLink(moe.susil.sonora.ui.onboarding.PRIVACY_URL) },
            )
        }

        SettingsGroup(
            header = stringResource(R.string.about_credits_header),
            headerTopSpacing = 20.dp,
        ) {
            SettingsRow(
                icon = SfIcons.Info,
                title = stringResource(R.string.about_license_title),
                subtitle = stringResource(R.string.about_license_subtitle),
                titleMaxLines = Int.MAX_VALUE,
                onClick = { openLink(LICENSE_URL) },
            )
            RowDivider()
            AboutLibraries()
        }

        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = GROUP_INSET, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.about_made_with_love),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }

    if (showDeveloper) {
        DeveloperProfileSheet(
            onDismiss = { showDeveloper = false },
            onPlayMixtape = onPlayMixtape,
            player = player,
            onToggleMixtapePlayback = onToggleMixtapePlayback,
        )
    }
}

@Composable
private fun AboutHero() {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalDesignTokens.current
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = GROUP_INSET)
            .let { mod -> if (tokens.isBrutalist) mod.brutalistHardShadow(tokens.hardShadowOffset, tokens.shadowColor(colors.background), tokens.cardRadius) else mod },
        shape = tokens.cardShape,
        color = colors.surfaceContainerLow,
        border = BorderStroke(if (tokens.isBrutalist) tokens.borderWidth else 1.dp, if (tokens.isBrutalist) colors.outline else colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .then(if (tokens.isBrutalist) Modifier else Modifier.background(Brush.verticalGradient(listOf(
                    lerp(colors.surfaceContainerLow, colors.primary, 0.075f), colors.surfaceContainerLow,
                ))))
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AboutLogo()
            AboutIdentity(centered = true)
        }
    }
}

@Composable
private fun AboutLogo() {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(102.dp).clip(CircleShape)
            .background(colors.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            for (ring in 0..3) {
                drawCircle(
                    color = colors.onSurfaceVariant.copy(alpha = 0.15f),
                    radius = size.minDimension * (0.28f + ring * 0.062f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }
        Image(
            painter = painterResource(R.drawable.ic_sonora_logo),
            contentDescription = null,
            modifier = Modifier.size(65.dp),
            colorFilter = ColorFilter.tint(colors.onSurface),
        )
    }
}

@Composable
private fun AboutIdentity(modifier: Modifier = Modifier, centered: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val textAlign = if (centered) TextAlign.Center else TextAlign.Start
    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = OnboardingType.display(34, 40, italic = true),
            color = colors.onSurface,
            textAlign = textAlign,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.about_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = textAlign,
        )
        Row(
            modifier = Modifier
                .padding(top = 3.dp)
                .clip(RoundedCornerShape(MidnightTokens.thumbnailRadius))
                .background(colors.surfaceContainerHigh)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.about_version_copy_action),
                ) {
                    haptics.play(Haptic.Tap)
                    val summary = buildString {
                        append("Sonora ")
                        append(BuildConfig.VERSION_NAME)
                        append(" (")
                        append(BuildConfig.VERSION_CODE)
                        append(") · Android ")
                        append(Build.VERSION.RELEASE)
                        append(" (SDK ")
                        append(Build.VERSION.SDK_INT)
                        append(") · ")
                        append(Build.MANUFACTURER)
                        append(' ')
                        append(Build.MODEL)
                    }
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Sonora version", summary))
                    Toast.makeText(context, R.string.about_version_copied, Toast.LENGTH_SHORT).show()
                }
                .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(
                text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun AboutUpdateRow(onShowUpdateDialog: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val availableUpdate by AppUpdateChecker.available.collectAsStateWithLifecycle()
    val downloadState by AppUpdateChecker.download.collectAsStateWithLifecycle()
    var updateStatus by remember { mutableStateOf(UpdateCheckStatus.IDLE) }

    val update = availableUpdate
    val downloading = downloadState as? AppUpdateChecker.DownloadState.Downloading
    val failure = downloadState as? AppUpdateChecker.DownloadState.Failed
    val isReady = downloadState is AppUpdateChecker.DownloadState.Ready && update != null
    val isChecking = updateStatus == UpdateCheckStatus.CHECKING
    val isError = failure != null || (update == null && updateStatus == UpdateCheckStatus.ERROR)
    val isUpToDate = update == null && updateStatus == UpdateCheckStatus.UP_TO_DATE
    val progress = downloading?.fraction?.coerceIn(0f, 1f)
    val percent = progress?.let { (it * 100).toInt() } ?: 0

    val subtitle = when {
        isChecking -> stringResource(R.string.about_in_app_update_checking)
        downloading != null && percent > 0 ->
            stringResource(R.string.about_in_app_update_downloading_progress, percent)
        downloading != null -> stringResource(R.string.about_in_app_update_downloading)
        isReady -> stringResource(R.string.about_in_app_update_ready, update.version)
        failure != null -> failure.message
        update != null -> stringResource(R.string.about_in_app_update_available, update.version)
        isError -> stringResource(R.string.about_in_app_update_error)
        isUpToDate -> stringResource(R.string.about_in_app_update_latest, BuildConfig.VERSION_NAME)
        else -> stringResource(R.string.about_in_app_update_subtitle)
    }

    SettingsRow(
        icon = when {
            isError -> Icons.Rounded.ErrorOutline
            isReady -> Icons.Rounded.DownloadDone
            isUpToDate -> Icons.Rounded.CheckCircle
            else -> Icons.Rounded.SystemUpdate
        },
        title = stringResource(R.string.about_in_app_update),
        subtitleContent = {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) colors.error else colors.onSurfaceVariant,
                modifier = if (downloading == null) {
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                } else {
                    Modifier
                },
            )
        },
        titleMaxLines = Int.MAX_VALUE,
        onClick = if (isChecking) {
            null
        } else {
            {
                haptics.play(Haptic.Tap)
                if (update != null) {
                    onShowUpdateDialog()
                } else if (updateStatus != UpdateCheckStatus.CHECKING) {
                    updateStatus = UpdateCheckStatus.CHECKING
                    scope.launch {
                        val result = AppUpdateChecker.check()
                        updateStatus = when {
                            AppUpdateChecker.available.value != null -> {
                                onShowUpdateDialog()
                                UpdateCheckStatus.IDLE
                            }
                            result.isFailure -> UpdateCheckStatus.ERROR
                            else -> UpdateCheckStatus.UP_TO_DATE
                        }
                    }
                }
            }
        },
        trailing = if (isChecking || downloading != null) {
            {
                if (progress != null && progress > 0f) {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun AboutLibraries() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val reduceMotion = rememberMixtapeReduceMotion()
    val haptics = rememberHaptics()
    val expansionState = stringResource(
        if (expanded) R.string.about_libraries_expanded else R.string.about_libraries_collapsed,
    )
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(220),
        label = "creditsChevron",
    )

    SettingsRow(
        icon = SfIcons.Apps,
        title = stringResource(R.string.about_libraries_title),
        subtitle = stringResource(R.string.about_libraries_collapsed_subtitle),
        titleMaxLines = Int.MAX_VALUE,
        modifier = Modifier.semantics { stateDescription = expansionState },
        onClick = {
            haptics.play(Haptic.Tap)
            expanded = !expanded
        },
        trailing = {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = rotation },
            )
        },
    )
    AnimatedVisibility(
        visible = expanded,
        enter = if (reduceMotion) EnterTransition.None else fadeIn() + expandVertically(),
        exit = if (reduceMotion) ExitTransition.None else fadeOut() + shrinkVertically(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = TEXT_INSET, end = ROW_INSET, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.about_credits_audio_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurface,
                )
                Text(
                    text = stringResource(R.string.about_credits_audio_list),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.about_credits_metadata_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurface,
                )
                Text(
                    text = stringResource(R.string.about_credits_metadata_list),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeveloperProfileSheet(
    onDismiss: () -> Unit,
    onPlayMixtape: suspend (List<Song>) -> Boolean,
    player: PlayerState,
    onToggleMixtapePlayback: (String) -> Boolean,
) {
    val reduceMotion = rememberMixtapeReduceMotion()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var page by rememberSaveable { mutableStateOf(DeveloperPage.Profile) }
    var avatarTapCount by rememberSaveable { mutableIntStateOf(0) }
    var profileRestored by rememberSaveable { mutableStateOf(false) }
    val profileScroll = rememberScrollState()
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(avatarTapCount) {
        if (avatarTapCount in 1 until AVATAR_TAP_TARGET) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(
                AVATAR_TAP_WINDOW_MS, containsIcons = true, containsText = true, containsControls = true,
            ) ?: AVATAR_TAP_WINDOW_MS)
            avatarTapCount = 0
        }
    }
    var envelopeOpening by remember { mutableStateOf(false) }

    val revealHaptics = rememberHaptics()
    // Open immediately with the built-in collection. A successful server
    // response may replace it, but no saved custom tape or retry UI is needed
    // when the backend cannot be reached.
    var session by remember { mutableStateOf(SecretMixtapeState()) }
    var pendingCollection by remember { mutableStateOf<SecretMixtapeState?>(null) }
    LaunchedEffect(Unit) {
        SecretMixtapeRepository.preload(
            onReady = { updated ->
                if (page == DeveloperPage.Profile || updated.source == "local") {
                    session = updated
                    pendingCollection = null
                } else {
                    // A live update should not interrupt an open sleeve.
                    val latestContent = updated.copy(metadata = emptyMap(), source = "")
                    val openContent = session.copy(metadata = emptyMap(), source = "")
                    pendingCollection = updated.takeIf { latestContent != openContent }
                }
            },
        )
    }

    // Only adopt a successful pending collection after leaving the open sleeves.
    LaunchedEffect(page) {
        if (page == DeveloperPage.Profile) {
            pendingCollection?.let { session = it }
            pendingCollection = null
        }
    }

    LaunchedEffect(envelopeOpening, reduceMotion) {
        if (envelopeOpening) {
            if (!reduceMotion) {
                val unfolding = ENVELOPE_OPEN_MS.toLong() / 2
                delay(unfolding)
                revealHaptics.play(Haptic.Tick)
                delay(ENVELOPE_OPEN_MS.toLong() - unfolding)
            }
            snapshotFlow {
                sheetState.currentValue == SheetValue.Expanded || sheetState.targetValue != SheetValue.Expanded
            }.first { it }
            if (sheetState.targetValue == SheetValue.Expanded) {
                profileRestored = true
                page = DeveloperPage.Mixtape
            } else {
                avatarTapCount = 0
            }
            envelopeOpening = false
        }
    }

    AboutProfileModal(
        onDismiss, sheetState, dismissOnBack = page == DeveloperPage.Profile,
        session = session, inlineHandle = page == DeveloperPage.Mixtape,
    ) {
        BackHandler(enabled = page != DeveloperPage.Profile) { page = DeveloperPage.Profile }
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                if (reduceMotion) (EnterTransition.None togetherWith ExitTransition.None).using(null)
                else {
                    val direction = if (targetState == DeveloperPage.Mixtape) 1 else -1
                    val enter = fadeIn(tween(240, delayMillis = 45)) +
                        slideInVertically(tween(MidnightTokens.standardMotionMs, easing = FastOutSlowInEasing)) { direction * it / 40 }
                    val exit = fadeOut(tween(140)) +
                        slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -direction * it / 48 }
                    (enter togetherWith exit).using(null)
                }
            },
            label = "Hidden Sessions page",
        ) { visiblePage ->
            when (visiblePage) {
                DeveloperPage.Profile -> DeveloperProfileContent(
                    avatarTapCount = avatarTapCount,
                    envelopeOpening = envelopeOpening,
                    reduceMotion = reduceMotion,
                    active = page == DeveloperPage.Profile,
                    restored = profileRestored,
                    scroll = profileScroll,
                    onSpin = {
                        if (page != DeveloperPage.Profile || envelopeOpening ||
                            avatarTapCount >= AVATAR_TAP_TARGET
                        ) null
                        else {
                            ++avatarTapCount
                        }
                    },
                    onRevealMixtape = {
                        if (page != DeveloperPage.Profile || envelopeOpening ||
                            avatarTapCount < AVATAR_TAP_TARGET || sheetState.targetValue != SheetValue.Expanded
                        ) false
                        else {
                            envelopeOpening = true
                            true
                        }
                    },
                )
                DeveloperPage.Mixtape -> {
                    SecretMixtapeContent(
                        session = session,
                        newCollectionAvailable = pendingCollection != null,
                        onOpenNewCollection = {
                            pendingCollection?.let { session = it }
                            pendingCollection = null
                        },
                        player = player,
                        active = page == DeveloperPage.Mixtape && sheetState.targetValue == SheetValue.Expanded,
                        onBack = { page = DeveloperPage.Profile },
                        onKeepSecret = { if (page == DeveloperPage.Mixtape) page = DeveloperPage.Confirmation },
                        onTogglePlayback = onToggleMixtapePlayback,
                        onPlayTrack = { tape ->
                            page == DeveloperPage.Mixtape &&
                                sheetState.targetValue == SheetValue.Expanded && onPlayMixtape(tape)
                        },
                    )
                }
                DeveloperPage.Confirmation -> HiddenSessionsConfirmation(
                    reduceMotion = reduceMotion,
                    onDismiss = { page = DeveloperPage.Profile },
                )
            }
        }
    }
}

private enum class DeveloperPage { Profile, Mixtape, Confirmation }

@Composable
private fun DeveloperProfileContent(
    avatarTapCount: Int,
    envelopeOpening: Boolean,
    reduceMotion: Boolean,
    active: Boolean,
    restored: Boolean,
    scroll: ScrollState,
    onSpin: () -> Int?,
    onRevealMixtape: () -> Boolean,
) {
    val uriHandler = LocalUriHandler.current
    val haptics = rememberHaptics()
    val colors = sessionsColors
    val context = LocalContext.current
    val labels = LocalSessionLabels.current
    val name = labels["sessions_creator_name"] ?: stringResource(R.string.about_developer_name)
    val photo = remember(labels) { profileUrl(labels["sessions_creator_avatar"]) }
    val palette = rememberArtworkPalette(photo)
    val wash = lerp(colors.wash, if (photo == null) colors.rose else palette.accent, 0.12f)
    val unlocked = avatarTapCount >= AVATAR_TAP_TARGET
    val avatarState = stringResource(
        when {
            unlocked -> R.string.sessions_avatar_unlocked
            avatarTapCount > 0 -> R.string.sessions_avatar_again
            else -> R.string.sessions_avatar_ready
        },
    )
    val signature = sessionText(R.string.sessions_creator_signature)
    val ink = remember(signature) { Animatable(if (reduceMotion || restored) 1f else 0f) }
    LaunchedEffect(signature, reduceMotion, restored, active) {
        if (reduceMotion || restored || !active) ink.snapTo(1f)
        else ink.animateTo(1f, tween(520, delayMillis = 80))
    }
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(avatarTapCount, reduceMotion, restored, active) {
        if (avatarTapCount > 0 && !reduceMotion && !restored && active) {
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(420))
        } else pulse.snapTo(1f)
    }
    val tapScale = remember { Animatable(1f) }
    var lastTapFeedback by remember { mutableStateOf<Long?>(null) }
    var hint by remember(avatarTapCount) {
        mutableIntStateOf(
            when {
                unlocked && restored -> R.string.sessions_unlock_private
                unlocked -> R.string.sessions_unlock_found
                avatarTapCount > 0 -> R.string.sessions_unlock_curious
                else -> R.string.sessions_unlock_hint
            },
        )
    }
    val grooves by animateFloatAsState(
        targetValue = avatarTapCount.toFloat() / AVATAR_TAP_TARGET,
        animationSpec = if (reduceMotion) snap() else tween(340, easing = FastOutSlowInEasing),
        label = "Portrait grooves",
    )

    LaunchedEffect(avatarTapCount, reduceMotion, restored, active) {
        if (avatarTapCount == 0 || reduceMotion || restored || !active) tapScale.snapTo(1f)
        else {
            tapScale.animateTo(0.96f, tween(70))
            tapScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioNoBouncy))
        }
    }
    LaunchedEffect(avatarTapCount, active, restored) {
        if (restored && unlocked) hint = R.string.sessions_unlock_private
        else if (avatarTapCount > 0 && active) {
            delay(1_100)
            hint = if (unlocked) R.string.sessions_unlock_private else R.string.sessions_unlock_intermediate
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth()
            .sessionsAtmosphere(colors.paper) { wash }
            .verticalScroll(scroll)
            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SessionsRuledLabel(sessionText(R.string.sessions_behind_music), centered = true)
        Spacer(Modifier.height(14.dp))
        Box(Modifier.widthIn(max = 300.dp).fillMaxWidth().height(164.dp)) {
            if (avatarTapCount > 0 && !reduceMotion && !restored && active) {
                Icon(
                    SfIcons.HeartFill, contentDescription = null, tint = colors.rose,
                    modifier = Modifier.align(Alignment.TopCenter).offset(x = 69.dp)
                        .size(18.dp).graphicsLayer {
                            val p = pulse.value
                            alpha = (1f - p) * 0.9f
                            translationY = -14.dp.toPx() * p
                            scaleX = 0.75f + 0.3f * p
                            scaleY = scaleX
                        },
                )
            }
            Canvas(Modifier.align(Alignment.Center).size(156.dp)) {
                drawCircle(
                    colors.rose.copy(alpha = 0.5f * (1f - pulse.value)),
                    radius = (71f + 14f * pulse.value).dp.toPx(),
                    style = Stroke(2.dp.toPx()),
                )
            }
            Box(
                modifier = Modifier.align(Alignment.Center).size(150.dp)
                    .graphicsLayer {
                        scaleX = tapScale.value
                        scaleY = tapScale.value
                    }
                    .clip(CircleShape)
                    .semantics { stateDescription = avatarState }
                    .clickable(
                        enabled = active && !unlocked && !envelopeOpening,
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.about_avatar_action),
                    ) {
                        onSpin()?.let { taps ->
                            val now = SystemClock.uptimeMillis()
                            if (taps == AVATAR_TAP_TARGET ||
                                lastTapFeedback?.let { now - it >= 90L } != false
                            ) {
                                haptics.play(if (taps == AVATAR_TAP_TARGET) Haptic.ToggleOn else Haptic.Tick)
                                lastTapFeedback = now
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize().graphicsLayer {
                    rotationZ = if (reduceMotion) 0f else grooves * 62f
                }) {
                    drawCircle(Color(0xFF1C181B))
                    val glint = colors.rose.copy(alpha = 0.24f)
                    drawCircle(Brush.sweepGradient(listOf(
                        Color.Transparent, glint, Color.Transparent, Color.Transparent,
                        glint, Color.Transparent, Color.Transparent,
                    )))
                    repeat(4) { index ->
                        drawCircle(Color(0xFF62434F).copy(alpha = 0.55f),
                            radius = (55f + index * 3f).dp.toPx(), style = Stroke(0.65.dp.toPx()))
                    }
                    repeat(AVATAR_TAP_TARGET) { index ->
                        val radius = (62f + index * 8f).dp.toPx()
                        val fill = (grooves * AVATAR_TAP_TARGET - index).coerceIn(0f, 1f)
                        val stroke = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round)
                        drawCircle(Color(0xFF62434F), radius = radius, style = stroke)
                        drawArc(
                            color = Color(0xFFDDA5B4),
                            startAngle = -90f,
                            sweepAngle = fill * 360f,
                            useCenter = false,
                            topLeft = center - Offset(radius, radius),
                            size = Size(radius * 2f, radius * 2f),
                            style = stroke,
                        )
                    }
                }
                DeveloperAvatar(116.dp, photo = photo, contentDescription = name)
            }
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).offset(x = 48.dp, y = (-9).dp).size(27.dp),
                shape = CircleShape,
                color = Color(0xFF391923),
                border = BorderStroke(1.dp, Color(0xFFAD7787)),
            ) {
                Crossfade(
                    modifier = Modifier.fillMaxSize(),
                    targetState = when {
                        unlocked -> Icons.Rounded.LockOpen
                        avatarTapCount > 0 -> SfIcons.Lock
                        else -> SfIcons.MusicNote
                    },
                    animationSpec = if (reduceMotion) snap() else tween(160),
                    label = "Portrait badge",
                ) { icon ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(icon, null, Modifier.size(14.dp), tint = Color(0xFFDDA5B4))
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = unlocked,
                modifier = Modifier.align(Alignment.BottomEnd),
                enter = if (reduceMotion || restored) EnterTransition.None else {
                    fadeIn(tween(260)) + scaleIn(spring(dampingRatio = 0.76f), initialScale = 0.75f) +
                        slideInVertically(tween(340, easing = FastOutSlowInEasing)) { it / 5 }
                },
                exit = ExitTransition.None,
            ) {
                MixtapeEnvelope(opening = envelopeOpening || !active, reduceMotion = reduceMotion,
                    animateIdle = active && !restored) {
                    if (active && onRevealMixtape()) haptics.play(Haptic.Expand)
                }
            }
        }

        Text(
            name,
            style = sessionsDisplay(31, 38),
            color = colors.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
        )
        Text(
            labels["sessions_creator_role"] ?: stringResource(R.string.about_developer_role),
            style = OnboardingType.ui(13, FontWeight.Medium, 19),
            color = colors.mutedRose,
            textAlign = TextAlign.Center,
        )
        Surface(
            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(top = 16.dp),
            shape = RoundedCornerShape(MidnightTokens.cardRadius),
            color = lerp(colors.paper, colors.panel, 0.72f),
            border = BorderStroke(1.dp, colors.rule.copy(alpha = 0.75f)),
        ) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    sessionText(R.string.sessions_creator_note),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.secondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                SessionsSignature(
                    signature, 27,
                    Modifier.drawWithContent {
                        val progress = ink.value
                        if (progress >= 1f) drawContent()
                        else clipRect(right = size.width * progress) { this@drawWithContent.drawContent() }
                    }.padding(horizontal = 12.dp, vertical = 3.dp),
                )
            }
        }
        val telegram = remember(labels) { profileUrl(labels["sessions_creator_telegram"], "t.me") ?: TELEGRAM_URL }
        val instagram = remember(labels) {
            profileUrl(labels["sessions_creator_instagram"], "www.instagram.com", "instagram.com") ?: INSTAGRAM_URL
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            val stacked = maxWidth < 290.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val available = constraints.maxWidth
            val buttonWidth = with(LocalDensity.current) {
                if (stacked) available.toDp() else ((available - 10.dp.roundToPx()) / 2).toDp()
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for ((label, url) in listOf(
                    R.string.about_developer_telegram to telegram,
                    R.string.about_instagram to instagram,
                )) {
                    val interaction = remember(label) { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = {
                            haptics.play(Haptic.Tick)
                            runCatching { uriHandler.openUri(url) }.onFailure {
                                Toast.makeText(context, R.string.couldnt_open_link, Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = active && !envelopeOpening,
                        shape = RoundedCornerShape(MidnightTokens.artworkRadius),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colors.panel,
                            contentColor = colors.ink,
                        ),
                        interactionSource = interaction,
                        modifier = Modifier.width(buttonWidth).heightIn(min = 48.dp).pressScale(interaction),
                    ) {
                        if (label == R.string.about_developer_telegram) {
                            Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(16.dp))
                        } else {
                            Icon(painterResource(R.drawable.ic_instagram), null, Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        val hints = listOf(
            R.string.sessions_unlock_hint, R.string.sessions_unlock_curious,
            R.string.sessions_unlock_intermediate, R.string.sessions_unlock_found,
            R.string.sessions_unlock_private,
        )
        Box(Modifier.fillMaxWidth().padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            TallestSessionBlock(hints.indexOf(hint), hints.size, reduceMotion) { index ->
                Text(
                    sessionText(hints[index]),
                    style = sessionsDisplay(16, 22, italic = true),
                    color = colors.rose,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (index >= 3) {
                    Text(
                        sessionText(R.string.sessions_open_envelope),
                        style = OnboardingType.ui(12),
                        color = colors.secondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun MixtapeEnvelope(opening: Boolean, reduceMotion: Boolean, animateIdle: Boolean, onClick: () -> Unit) {
    val progress by animateFloatAsState(
        targetValue = if (opening) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(ENVELOPE_OPEN_MS, easing = FastOutSlowInEasing),
        label = "Envelope opening",
    )
    val lift = remember { Animatable(0f) }
    LaunchedEffect(reduceMotion, opening, animateIdle) {
        if (reduceMotion || opening || !animateIdle) lift.snapTo(0f)
        else repeat(2) {
            lift.animateTo(1f, tween(680))
            lift.animateTo(0f, tween(680))
        }
    }
    val label = sessionText(R.string.sessions_open_envelope)
    val paper = Color(0xFFF2E3D1)
    val fold = Color(0xFFB7988F)
    Box(
        Modifier.size(width = 71.dp, height = 70.dp).clickable(
            enabled = !opening, role = Role.Button, onClickLabel = label, onClick = onClick,
        ).semantics { contentDescription = label },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            Modifier.size(width = 61.dp, height = 39.dp).graphicsLayer {
                translationY = -3.dp.toPx() * lift.value
                rotationZ = -6f + 6f * progress
                val squeeze = (1f - kotlin.math.abs(progress * 7f - 1f)).coerceAtLeast(0f) * 0.06f
                scaleX = 1f - squeeze
                scaleY = scaleX
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val open = ((progress - 0.18f) / 0.62f).coerceIn(0f, 1f)
                val sleeve = ((progress - 0.38f) / 0.62f).coerceIn(0f, 1f)
                val stroke = 0.8.dp.toPx()
                val corner = CornerRadius(3.dp.toPx())
                drawRoundRect(paper, cornerRadius = corner)
                val flap = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w, 0f)
                    lineTo(w / 2, h * (0.62f - 1.30f * open))
                    close()
                }
                if (open > 0.45f) {
                    drawPath(flap, Color(0xFFE0C8B7))
                    drawPath(flap, fold, style = Stroke(stroke))
                }
                if (sleeve > 0f) {
                    val top = h * (0.12f - 0.74f * sleeve)
                    drawRoundRect(fold.copy(alpha = 0.32f * sleeve), Offset(w * 0.16f, top + stroke * 2), Size(w * 0.72f, h * 0.9f), corner)
                    drawRoundRect(Color(0xFFFFF7EC), Offset(w * 0.14f, top), Size(w * 0.72f, h * 0.9f), corner)
                    repeat(3) { row ->
                        val y = top + h * (0.14f + row * 0.12f)
                        drawLine(fold, Offset(w * 0.22f, y), Offset(w * (0.76f - row * 0.07f), y), stroke)
                    }
                }
                val front = Path().apply {
                    moveTo(0f, h * 0.15f)
                    lineTo(w / 2, h * 0.52f)
                    lineTo(w, h * 0.15f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(front, paper)
                drawLine(fold, Offset(0f, h), Offset(w * 0.41f, h * 0.47f), stroke)
                drawLine(fold, Offset(w, h), Offset(w * 0.59f, h * 0.47f), stroke)
                if (open <= 0.45f) {
                    drawPath(flap, Color(0xFFF9EFE0))
                    drawPath(flap, fold, style = Stroke(stroke))
                }
            }
            Box(
                Modifier.offset(y = 4.dp).size(21.dp).graphicsLayer {
                    val separation = (progress * 3f).coerceAtMost(1f)
                    translationX = 13.dp.toPx() * separation
                    translationY = -8.dp.toPx() * separation
                    alpha = 1f - separation
                    rotationZ = 18f * separation
                }.background(Color(0xFF962B45), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painterResource(R.drawable.ic_sonora_logo), null,
                    Modifier.size(12.dp),
                    colorFilter = ColorFilter.tint(Color(0xFFF2C4CC)),
                )
            }
        }
    }
}

@Composable
private fun DeveloperAvatar(
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    photo: String? = null,
) {
    val local = painterResource(R.drawable.developer_avatar)
    AsyncImage(
        model = photo,
        placeholder = local,
        error = local,
        fallback = local,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

@Composable
private fun AboutPage(
    contentPadding: PaddingValues,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(contentPadding)
                .padding(top = 12.dp, bottom = 12.dp),
        ) {
            content()
        }
    }
}
