package moe.susil.sonora.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import moe.susil.sonora.ui.icons.SfIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import moe.susil.sonora.R
import moe.susil.sonora.auth.GoogleAccountSession
import moe.susil.sonora.auth.YouTubeProfile
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.listentogether.ListenTogether
import moe.susil.sonora.ui.onboarding.limitOnboardingName
import moe.susil.sonora.ui.onboarding.normalizeOnboardingName
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials

/** Shared compact selector for every visible YouTube account avatar. */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun AccountProfileSelector(
    accounts: List<GoogleAccountSession>,
    activeAccountId: String?,
    activeProfileId: String?,
    hazeState: HazeState,
    onSelect: (GoogleAccountSession, YouTubeProfile) -> Unit,
    onAddAccount: () -> Unit,
    onRemoveAccount: (GoogleAccountSession) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var managing by rememberSaveable { mutableStateOf(false) }
    var pendingRemoval by rememberSaveable { mutableStateOf<String?>(null) }
    var editingName by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val nickname by ListenTogether.nicknameFlow.collectAsStateWithLifecycle()
    val activeAccount = accounts.firstOrNull { it.accountId == activeAccountId }
    val displayName = nickname.ifBlank { activeAccount?.name.orEmpty() }
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val shape = MaterialTheme.shapes.extraLarge
    val surface = MaterialTheme.colorScheme.surface
    val dark = surface.luminance() < 0.5f
    // The thin material lets too much of the page through behind the text. Dark
    // mode gets a black wash over it; light mode a white one, which keeps the
    // dark text readable over a busy cover instead of muddying it.
    val material = HazeMaterials.thin(surface)
    val style = remember(material, dark) {
        HazeStyle(
            backgroundColor = material.backgroundColor,
            tints = material.tints + HazeTint(
                if (dark) Color.Black.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.40f),
            ),
            blurRadius = material.blurRadius,
            noiseFactor = material.noiseFactor,
            fallbackTint = material.fallbackTint,
        )
    }
    Column(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = .48f))
            .clickable(onClick = onDismiss)
            .safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = shape,
            modifier = Modifier
                .padding(top = 16.dp, start = 20.dp, end = 20.dp, bottom = 16.dp)
                .widthIn(max = 480.dp).fillMaxWidth()
                .clip(shape)
                .then(
                    if (reduceDynamicBlur) {
                        Modifier.background(MaterialTheme.colorScheme.surface)
                    } else {
                        Modifier.optimizedHazeEffect(
                            state = hazeState,
                            style = style,
                        )
                    },
                )
                // The same hairline the mini player and the nav bar wear.
                .border(
                    0.5.dp,
                    // White on dark like the bars; a light surface has nothing
                    // for a white hairline to show against.
                    if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.10f),
                    shape,
                )
                .clickable(onClick = {}),
        ) {
            // Room under the last row to match the space between rows, so the
            // list doesn't stop short against the card's edge.
            LazyColumn(contentPadding = PaddingValues(bottom = 14.dp)) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(if (managing) R.string.manage_accounts else R.string.polish_listener_profile),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f),
                        )
                        if (managing) TextButton(onClick = { managing = false }) { Text(stringResource(R.string.done)) }
                    }
                }
                if (!managing) item {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
                            .clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(stringResource(R.string.polish_listener_name), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(displayName.ifBlank { stringResource(R.string.polish_guest_listener) },
                                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { editingName = true }) {
                                Text(stringResource(R.string.polish_edit_name))
                            }
                        }
                        Text(stringResource(R.string.polish_listener_name_help), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                accounts.forEach { account ->
                    item(key = "account:${account.accountId}") {
                        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(account.email.ifBlank { account.name.ifBlank { stringResource(R.string.accounts) } },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            if (managing) TextButton(onClick = { pendingRemoval = account.accountId }) {
                                Text(stringResource(R.string.polish_remove_account), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    items(account.profiles.size, key = { index -> "profile:${account.accountId}:${account.profiles[index].profileId}" }) { index ->
                        val profile = account.profiles[index]
                        ProfileRow(
                            profile,
                            account.accountId == activeAccountId && profile.profileId == activeProfileId,
                            managing,
                            { haptics.play(Haptic.Select); onSelect(account, profile); onDismiss() },
                        )
                    }
                }
                if (!managing) {
                    item { SelectorAction(SfIcons.Add, stringResource(R.string.add_account), onClick = onAddAccount) }
                    if (accounts.isNotEmpty()) item {
                        SelectorAction(SfIcons.Settings, stringResource(R.string.manage_accounts)) { managing = true }
                    }
                    item { SelectorAction(SfIcons.Settings, stringResource(R.string.settings), onClick = onOpenSettings) }
                }
            }
        }
    }

    accounts.firstOrNull { it.accountId == pendingRemoval }?.let { account ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text(stringResource(R.string.polish_remove_account)) },
            text = { Text(stringResource(R.string.polish_remove_account_message,
                account.email.ifBlank { account.name.ifBlank { stringResource(R.string.accounts) } })) },
            confirmButton = {
                TextButton(onClick = { pendingRemoval = null; onRemoveAccount(account) }) {
                    Text(stringResource(R.string.polish_remove_account), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoval = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    if (editingName) ListenerNameEditDialog(displayName) { editingName = false }
}

@Composable
internal fun ListenerNameEditDialog(initialName: String, onDismiss: () -> Unit) {
    var nameDraft by rememberSaveable(initialName) { mutableStateOf(limitOnboardingName(initialName)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.polish_edit_name)) },
        text = {
            OutlinedTextField(
                value = nameDraft,
                onValueChange = { nameDraft = limitOnboardingName(it) },
                singleLine = true,
                label = { Text(stringResource(R.string.polish_listener_name)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = normalizeOnboardingName(nameDraft) != null,
                onClick = {
                    normalizeOnboardingName(nameDraft)?.let { ListenTogether.setNickname(it) }
                    onDismiss()
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable private fun ProfileRow(profile: YouTubeProfile, selected: Boolean, managing: Boolean,
    onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
        .padding(horizontal = 10.dp)
        .clip(MaterialTheme.shapes.large)
        .background(if (selected && !managing) MaterialTheme.colorScheme.primary.copy(alpha = 0.09f) else Color.Transparent)
        .then(if (managing) Modifier else Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick))
        .padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (profile.avatar != null) AsyncImage(profile.avatar, null, Modifier.size(38.dp).clip(MaterialTheme.shapes.extraLarge))
        else Icon(SfIcons.AccountPlaceholder, null, Modifier.size(38.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) {
            Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(profile.handle.ifBlank { stringResource(if (profile.isBrandAccount) R.string.brand_account else R.string.personal) },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected && !managing) Icon(Icons.Rounded.Check, stringResource(R.string.selected_account), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable private fun SelectorAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    iconSize: Dp = 24.dp,
    onClick: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        // In the avatars' column, so the labels line up with the names above.
        Box(Modifier.width(38.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(iconSize)) }
        Spacer(Modifier.width(12.dp)); Text(label)
    }
}
