package moe.susil.sonora.ui.screens

import android.content.Context
import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.susil.sonora.BuildConfig
import moe.susil.sonora.R
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.theme.MidnightTokens

private const val REPO_URL = "https://github.com/susil0311/Sonora-music"

private fun SharedPreferences.readReminder() = SupportReminderPolicy(
    firstOpenAt = getLong("first_open", 0L),
    lastOpenAt = getLong("last_open", 0L),
    lastShownAt = getLong("last_shown", 0L),
    opensSincePrompt = getInt("open_count", 0),
    lastShownInstall = getString("last_shown_install", null),
    disabled = getBoolean("disabled", false),
)

private fun SharedPreferences.saveReminder(state: SupportReminderPolicy) {
    edit().putLong("first_open", state.firstOpenAt)
        .putLong("last_open", state.lastOpenAt)
        .putLong("last_shown", state.lastShownAt)
        .putInt("open_count", state.opensSincePrompt)
        .putString("last_shown_install", state.lastShownInstall)
        .putBoolean("disabled", state.disabled)
        .apply()
}

/** Track the installed package, including APK updates that reuse a version code. */
@Suppress("DEPRECATION")
private fun Context.supportInstallId(): String {
    val updatedAt = runCatching {
        packageManager.getPackageInfo(packageName, 0).lastUpdateTime
    }.getOrDefault(0L)
    return "${BuildConfig.VERSION_CODE}:${BuildConfig.VERSION_NAME}:$updatedAt"
}

/** Show on installation, update, or a qualifying periodic visit, when Home is safe. */
@Composable
internal fun SupportReminderHost(
    foreground: Boolean,
    onboardingComplete: Boolean,
    canShow: Boolean,
    onSupport: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences("support_reminder", Context.MODE_PRIVATE)
    }
    val installId = remember(context) { context.supportInstallId() }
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

    LaunchedEffect(foreground, onboardingComplete, canShow, installId, distinctVisit) {
        if (!foreground || !onboardingComplete || !canShow) {
            visible = false
            return@LaunchedEffect
        }
        val allowPeriodic = distinctVisit ?: return@LaunchedEffect
        if (!prefs.readReminder().isDue(installId, System.currentTimeMillis(), allowPeriodic)) {
            return@LaunchedEffect
        }

        // Wait for startup or onboarding navigation to settle. Changes to the
        // foreground or safe-screen state cancel this delay and defer the prompt.
        delay(1_200)
        val current = prefs.readReminder()
        val shownAt = System.currentTimeMillis()
        if (!current.isDue(installId, shownAt, allowPeriodic)) return@LaunchedEffect
        prefs.saveReminder(current.markShown(installId, shownAt, allowPeriodic))
        visible = true
    }

    if (visible) {
        SupportReminderSheet(
            onDismiss = { visible = false },
            onSupport = { visible = false; onSupport() },
            onOptOut = {
                prefs.saveReminder(prefs.readReminder().copy(disabled = true))
                visible = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SupportReminderSheet(
    onDismiss: () -> Unit,
    onSupport: () -> Unit,
    onOptOut: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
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
        shape = RoundedCornerShape(topStart = MidnightTokens.sheetRadius, topEnd = MidnightTokens.sheetRadius),
        containerColor = colors.surface,
        contentColor = colors.onSurface,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Keep the existing Sonora mascot, but give the actions more of
            // the available height on smaller screens.
            Image(
                painter = painterResource(R.drawable.support_developer_sticker),
                contentDescription = null,
                modifier = Modifier.widthIn(max = 200.dp).fillMaxWidth().aspectRatio(844f / 564f),
            )
            Text(
                text = stringResource(R.string.support_reminder_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.support_reminder_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 360.dp),
            )

            Column(
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // The free action comes first; supporting development is optional.
                Button(
                    onClick = {
                        close {
                            onDismiss()
                            if (runCatching { uriHandler.openUri(REPO_URL) }.isFailure) {
                                Toast.makeText(context, R.string.support_reminder_link_failed, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !closing,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(MidnightTokens.fieldRadius),
                ) {
                    Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.support_reminder_star), textAlign = TextAlign.Center)
                }
                OutlinedButton(
                    onClick = { close(onSupport) },
                    enabled = !closing,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(MidnightTokens.fieldRadius),
                ) {
                    Text(stringResource(R.string.support_reminder_donate), textAlign = TextAlign.Center)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { close(onDismiss) },
                        enabled = !closing,
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.support_reminder_later), textAlign = TextAlign.Center)
                    }
                    TextButton(
                        onClick = { haptics.play(Haptic.Tap); onOptOut() },
                        enabled = !closing,
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.support_reminder_optout), textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
