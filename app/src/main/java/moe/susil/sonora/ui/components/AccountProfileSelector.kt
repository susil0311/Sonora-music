package moe.susil.sonora.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import moe.susil.sonora.ui.theme.brutalistHardShadow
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
    val haptics = rememberHaptics()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val shape = if (tokens.isBrutalist) tokens.cardShape else MaterialTheme.shapes.extraLarge
    val surface = colors.surface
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
        modifier = modifier.fillMaxSize().background(colors.scrim.copy(alpha = if (tokens.isBrutalist) 0.72f else 0.48f))
            .clickable(onClick = onDismiss)
            .safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            color = Color.Transparent,
            contentColor = colors.onSurface,
            shape = shape,
            modifier = Modifier
                .padding(top = 16.dp, start = 20.dp, end = 20.dp, bottom = 16.dp)
                .widthIn(max = 480.dp).fillMaxWidth()
                .let { mod ->
                    if (tokens.isBrutalist) {
                        mod.brutalistHardShadow(tokens.hardShadowOffset, tokens.shadowColor(colors.background), tokens.cardRadius)
                    } else mod
                }
                .clip(shape)
                .then(
                    if (reduceDynamicBlur || tokens.disableBlur) {
                        Modifier.background(colors.surface)
                    } else {
                        Modifier.optimizedHazeEffect(
                            state = hazeState,
                            style = style,
                        )
                    },
                )
                // The same hairline the mini player and the nav bar wear.
                .border(
                    if (tokens.isBrutalist) tokens.borderWidth else 0.5.dp,
                    // White on dark like the bars; a light surface has nothing
                    // for a white hairline to show against.
                    when {
                        tokens.isBrutalist -> colors.outline
                        dark -> Color.White.copy(alpha = 0.10f)
                        else -> Color.Black.copy(alpha = 0.10f)
                    },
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
                            stringResource(if (managing) R.string.manage_accounts else R.string.polish_youtube_accounts)
                                .let { if (tokens.isBrutalist) it.uppercase() else it },
                            style = if (tokens.isBrutalist) {
                                MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            } else MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f),
                        )
                        if (managing) TextButton(onClick = { managing = false }) { Text(stringResource(R.string.done)) }
                    }
                }
                accounts.forEach { account ->
                    item(key = "account:${account.accountId}") {
                        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(account.email.ifBlank { account.name.ifBlank { stringResource(R.string.accounts) } },
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                            if (managing) TextButton(onClick = { pendingRemoval = account.accountId }) {
                                Text(stringResource(R.string.polish_remove_account), color = colors.error)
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
                    item {
                        SelectorAction(
                            SfIcons.Add,
                            stringResource(if (accounts.isEmpty()) R.string.sign_in_youtube_music else R.string.add_account),
                            onClick = onAddAccount,
                        )
                    }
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
                    Text(stringResource(R.string.polish_remove_account), color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoval = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable private fun ProfileRow(profile: YouTubeProfile, selected: Boolean, managing: Boolean,
    onClick: () -> Unit) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val rowShape = if (tokens.isBrutalist) tokens.fieldShape else MaterialTheme.shapes.large
    val avatarShape = if (tokens.isBrutalist) tokens.thumbnailShape else MaterialTheme.shapes.extraLarge
    val accent = tokens.brandAccent(colors.surface)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
        .padding(horizontal = 10.dp)
        .clip(rowShape)
        .background(
            when {
                selected && !managing && tokens.isBrutalist -> accent.copy(alpha = 0.16f)
                selected && !managing -> colors.primary.copy(alpha = 0.09f)
                else -> Color.Transparent
            },
        )
        .then(
            if (selected && !managing && tokens.isBrutalist) Modifier.border(tokens.borderWidth, accent, rowShape)
            else Modifier,
        )
        .then(if (managing) Modifier else Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick))
        .padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (profile.avatar != null) AsyncImage(
            profile.avatar,
            null,
            Modifier.size(38.dp)
                .clip(avatarShape)
                .then(if (tokens.isBrutalist) Modifier.border(tokens.borderWidth, colors.outline, avatarShape) else Modifier),
        )
        else Icon(SfIcons.AccountPlaceholder, null, Modifier.size(38.dp), tint = colors.onSurfaceVariant)
        Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) {
            Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(profile.handle.ifBlank { stringResource(if (profile.isBrandAccount) R.string.brand_account else R.string.personal) },
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (selected && !managing) Icon(Icons.Rounded.Check, stringResource(R.string.selected_account), tint = accent)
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
