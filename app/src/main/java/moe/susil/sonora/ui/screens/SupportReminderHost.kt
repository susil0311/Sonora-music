package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.res.painterResource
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.data.settings.AppSettings

private const val REPO_URL = "https://github.com/susil0311/Sonora-music"

private fun SharedPreferences.readReminder() = SupportReminderPolicy(
    lastOpenAt = getLong("last_open", 0L),
    opens = getInt("open_count", 0),
    activeDays = getInt("active_days", if (getLong("last_open", 0L) > 0L) 1 else 0),
    // Older install prompts recorded an install ID without a display timestamp.
    lastShownAt = getLong("last_shown", 0L).takeIf { it > 0L }
        ?: if (contains("last_shown_install")) getLong("last_open", 0L) else 0L,
    snoozedAt = getLong("snoozed_at", 0L),
    disabled = getBoolean("disabled", false),
)

private fun SharedPreferences.saveReminder(state: SupportReminderPolicy) {
    edit().putLong("last_open", state.lastOpenAt)
        .putLong("last_shown", state.lastShownAt)
        .putLong("snoozed_at", state.snoozedAt)
        .putInt("open_count", state.opens)
        .putInt("active_days", state.activeDays)
        .remove("last_shown_install")
        .putBoolean("disabled", state.disabled)
        .apply()
}

/** A new session can wait for a safe moment on Home. */
@Composable
internal fun SupportReminderHost(
    foreground: Boolean,
    onboardingComplete: Boolean,
    canShow: Boolean,
    onSupport: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences("support_reminder", android.content.Context.MODE_PRIVATE)
    }
    var visible by remember { mutableStateOf(false) }
    // Null until this foreground visit has been recorded. Home/navigation
    // changes may affect when we show, but never count as additional visits.
    var distinctVisit by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(foreground, onboardingComplete) {
        if (!foreground || !onboardingComplete) {
            distinctVisit = null
            return@LaunchedEffect
        }
        val before = prefs.readReminder()
        val recorded = before.recordOpen(System.currentTimeMillis())
        if (recorded != before) prefs.saveReminder(recorded)
        distinctVisit = recorded != before
    }

    LaunchedEffect(foreground, onboardingComplete, canShow, distinctVisit) {
        if (!foreground || !onboardingComplete || !canShow) {
            visible = false
            return@LaunchedEffect
        }
        if (distinctVisit != true) return@LaunchedEffect
        if (!prefs.readReminder().isDue(System.currentTimeMillis())) {
            return@LaunchedEffect
        }

        // Wait for startup or onboarding navigation to settle. Changes to the
        // foreground or safe-screen state cancel this delay and defer the prompt.
        delay(1_200)
        val current = prefs.readReminder()
        val shownAt = System.currentTimeMillis()
        if (!current.isDue(shownAt)) return@LaunchedEffect
        prefs.saveReminder(current.markShown(shownAt))
        visible = true
    }

    if (visible) {
        SupportReminderSheet(
            onDismiss = { visible = false },
            onSupport = { visible = false; onSupport() },
            onLater = {
                prefs.saveReminder(prefs.readReminder().maybeLater(System.currentTimeMillis()))
            },
            onOptOut = {
                prefs.saveReminder(prefs.readReminder().copy(disabled = true))
            },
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
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lightweight by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val still = reduced || lightweight
    val reveal = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(still) {
        if (still) reveal.snapTo(1f) else reveal.animateTo(1f, tween(tokens.standardMotionMs))
    }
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
                .padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Keep the existing Sonora mascot, but give the actions more of
            // the available height on smaller screens.
            Image(
                painter = painterResource(R.drawable.support_developer_sticker),
                contentDescription = null,
                modifier = Modifier.widthIn(max = 160.dp).fillMaxWidth().aspectRatio(844f / 564f)
                    .graphicsLayer {
                        val progress = if (still) 1f else reveal.value
                        alpha = progress
                        scaleX = 0.94f + 0.06f * progress
                        scaleY = scaleX
                    },
            )
            Text(
                text = voiceText(VoiceLine.SUPPORT_REMINDER_TITLE, stringResource(R.string.support_reminder_title)),
                style = if (tokens.isBrutalist) MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 26.sp, fontWeight = FontWeight.Bold,
                ) else OnboardingType.display(28, 34, weight = FontWeight.SemiBold),
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = voiceText(VoiceLine.SUPPORT_REMINDER_BODY, stringResource(R.string.support_reminder_body)),
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 360.dp),
            )

            Column(
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(top = 4.dp),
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
                val charming = moe.susil.sonora.ui.personality.LocalVoice.current ==
                    moe.susil.sonora.ui.personality.Voice.FLIRTY
                val dismissActions: @Composable (Modifier) -> Unit = { buttonModifier ->
                    TextButton(
                        onClick = {
                            if (!closing) {
                                onLater()
                                close(onDismiss)
                            }
                        },
                        enabled = !closing,
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface),
                        modifier = buttonModifier.heightIn(min = 48.dp),
                    ) {
                        Text(voiceText(VoiceLine.SUPPORT_REMINDER_LATER, stringResource(R.string.support_reminder_later)), textAlign = TextAlign.Center)
                    }
                    if (!charming) {
                        TextButton(
                            onClick = {
                                if (!closing) {
                                    onOptOut()
                                    close(onDismiss)
                                }
                            },
                            enabled = !closing,
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant),
                            modifier = buttonModifier.heightIn(min = 48.dp),
                        ) {
                            Text(voiceText(VoiceLine.SUPPORT_REMINDER_OPTOUT, stringResource(R.string.support_reminder_optout)), textAlign = TextAlign.Center)
                        }
                    }
                }
                if (charming || moe.susil.sonora.ui.personality.LocalVoice.current == moe.susil.sonora.ui.personality.Voice.MEME ||
                    LocalDensity.current.fontScale > 1.2f
                ) {
                    dismissActions(Modifier.fillMaxWidth())
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { dismissActions(Modifier.weight(1f)) }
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
