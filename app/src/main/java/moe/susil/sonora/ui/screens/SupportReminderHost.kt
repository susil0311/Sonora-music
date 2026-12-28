package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.susil.sonora.R
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.onboarding.OnboardingType
import androidx.compose.ui.unit.sp

private const val REPO_URL = "https://github.com/susil0311/Sonora-music"

private fun SharedPreferences.readReminder(): SupportReminderPolicy {
    val previous = getLong("last_shown", 0L).takeIf { it > 0L }
        ?: if (contains("last_shown_install")) getLong("last_open", 0L) else 0L
    return SupportReminderPolicy(
        playedMs = getLong("played_ms", 0L),
        lastShownAt = previous,
        windowStart = getLong("window_start", 0L),
        openAt = getLong("open_at", 0L),
        listens = getString("listen_slots", null).orEmpty().split(',').mapNotNull { it.toLongOrNull() },
        pending = getBoolean("pending", false),
        snoozedAt = getLong("snoozed_at", 0L),
        disabled = getBoolean("disabled", false),
    )
}

private fun SharedPreferences.saveReminder(state: SupportReminderPolicy) {
    edit().putLong("played_ms", state.playedMs)
        .putLong("last_shown", state.lastShownAt)
        .putLong("window_start", state.windowStart)
        .putLong("open_at", state.openAt)
        .putString("listen_slots", state.listens.joinToString(","))
        .putBoolean("pending", state.pending)
        .putLong("snoozed_at", state.snoozedAt)
        .putBoolean("disabled", state.disabled)
        .remove("last_shown_install").remove("open_count").remove("active_days").remove("last_open")
        .apply()
}

@Composable
internal fun SupportReminderHost(
    foreground: Boolean,
    onboardingComplete: Boolean,
    playingId: String?,
    canShow: Boolean,
    onSupport: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences("support_reminder", android.content.Context.MODE_PRIVATE)
    }
    var state by remember(prefs) { mutableStateOf(prefs.readReminder()) }
    var visible by remember { mutableStateOf(false) }
    var lastCounted by remember { mutableStateOf<String?>(null) }
    fun update(next: SupportReminderPolicy) {
        if (next == state) return
        state = next
        prefs.saveReminder(next)
    }

    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val resumed = foreground && lifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    LaunchedEffect(resumed, onboardingComplete, state.disabled) {
        if (!resumed || !onboardingComplete || state.disabled) return@LaunchedEffect
        delay(2_000L)
        update(state.checkSlot(System.currentTimeMillis(), appOpen = true))
    }

    // Changing track or pausing cancels the unfinished step. Never count onboarding audio.
    LaunchedEffect(playingId, onboardingComplete, state.disabled) {
        if (!onboardingComplete || playingId == null || state.disabled) return@LaunchedEffect
        if (state.lastShownAt == 0L) {
            while (!state.pending && state.lastShownAt == 0L) {
                delay(LISTEN_STEP_MS)
                update(state.tick())
            }
            lastCounted = playingId
        } else if (playingId != lastCounted) {
            delay(QUALIFYING_LISTEN_MS)
            lastCounted = playingId
            update(state.checkSlot(System.currentTimeMillis(), appOpen = false))
        }
    }

    LaunchedEffect(resumed, onboardingComplete, canShow, state.pending) {
        if (resumed && onboardingComplete && canShow && state.pending && !state.disabled) {
            update(state.shown(System.currentTimeMillis()))
            visible = true
        }
    }

    if (visible) {
        SupportReminderSheet(
            onDismiss = { visible = false },
            onSupport = { visible = false; onSupport() },
            onLater = { update(state.copy(snoozedAt = System.currentTimeMillis())) },
            onOptOut = { update(state.copy(disabled = true)) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SupportReminderSheet(
    onDismiss: () -> Unit,
    onSupport: () -> Unit,
    onLater: () -> Unit,
    onOptOut: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalDesignTokens.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    var closing by remember { mutableStateOf(false) }
    val close: (() -> Unit) -> Unit = { action ->
        if (!closing) {
            haptics.play(Haptic.Tap)
            closing = true
            scope.launch {
                sheet.hide()
                action()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        shape = RoundedCornerShape(
            topStart = tokens.sheetRadius,
            topEnd = tokens.sheetRadius,
        ),
        containerColor = colors.surface,
        contentColor = colors.onSurface,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SupportHero(colors.surface)
            Text(
                text = voiceText(VoiceLine.SUPPORT_REMINDER_TITLE, stringResource(R.string.support_reminder_title)),
                style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 20.dp),
            )
            Text(
                text = voiceText(VoiceLine.SUPPORT_HEADLINE, stringResource(R.string.about_feed_developer)),
                style = if (tokens.isBrutalist) MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold,
                ) else OnboardingType.display(36, 40, weight = FontWeight.SemiBold),
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 420.dp).padding(horizontal = 20.dp).semantics { heading() },
            )
            Text(
                text = voiceText(VoiceLine.SUPPORT_REMINDER_BODY, stringResource(R.string.support_reminder_body)),
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 404.dp).padding(horizontal = 22.dp),
            )

            Column(
                modifier = Modifier.widthIn(max = 468.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // The free action comes first; supporting development is optional.
                SupportReminderActions(
                    enabled = !closing,
                    onStar = {
                        close {
                            onDismiss()
                            if (runCatching { uriHandler.openUri(REPO_URL) }.isFailure) {
                                Toast.makeText(context, R.string.support_reminder_link_failed, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onSupport = { close(onSupport) },
                )
                TextButton(
                    onClick = { if (!closing) { onLater(); close(onDismiss) } },
                    enabled = !closing,
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .background(colors.surfaceContainerHigh, tokens.chromeShape),
                ) {
                    Text(voiceText(VoiceLine.SUPPORT_REMINDER_LATER, stringResource(R.string.support_reminder_later)),
                        textAlign = TextAlign.Center)
                }
                TextButton(
                    onClick = { if (!closing) { onOptOut(); close(onDismiss) } },
                    enabled = !closing,
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(voiceText(VoiceLine.SUPPORT_REMINDER_OPTOUT, stringResource(R.string.support_reminder_optout)),
                        textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Keep equal action sizes and switch to a column when the translated labels need more room. */
@Composable
private fun SupportReminderActions(
    enabled: Boolean,
    onStar: () -> Unit,
    onSupport: () -> Unit,
) {
    val starLabel = voiceText(VoiceLine.SUPPORT_REMINDER_STAR, stringResource(R.string.support_reminder_star))
    val supportLabel = voiceText(VoiceLine.SUPPORT_REMINDER_DONATE, stringResource(R.string.support_reminder_donate))
    val labelStyle = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val sizes = remember(measurer, density, starLabel, supportLabel, labelStyle) {
        listOf(starLabel, supportLabel).map { label ->
            measurer.measure(
                text = AnnotatedString(label),
                style = labelStyle,
                softWrap = false,
                maxLines = 1,
            ).size
        }
    }
    val minWidth = with(density) { sizes.maxOf { it.width }.toDp() } + 28.dp
    val buttonHeight = maxOf(52.dp, with(density) { sizes.maxOf { it.height }.toDp() } + 22.dp)
    val shape = LocalDesignTokens.current.chromeShape
    val padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val primary: @Composable (Modifier) -> Unit = { modifier ->
            Button(
                onClick = onStar,
                enabled = enabled,
                modifier = modifier.heightIn(min = buttonHeight),
                shape = shape,
                contentPadding = padding,
            ) {
                Text(
                    text = starLabel,
                    style = labelStyle,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
        val secondary: @Composable (Modifier) -> Unit = { modifier ->
            OutlinedButton(
                onClick = onSupport,
                enabled = enabled,
                modifier = modifier.heightIn(min = buttonHeight),
                shape = shape,
                contentPadding = padding,
            ) {
                Text(
                    text = supportLabel,
                    style = labelStyle,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (maxWidth >= minWidth * 2 + 8.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                primary(Modifier.weight(1f))
                secondary(Modifier.weight(1f))
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                primary(Modifier.fillMaxWidth())
                secondary(Modifier.fillMaxWidth())
            }
        }
    }
}
