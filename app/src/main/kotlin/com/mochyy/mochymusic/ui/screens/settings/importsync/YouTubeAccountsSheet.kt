// YouTubeAccountsSheet.kt

package com.mochyy.mochymusic.ui.screens.settings.importsync

import com.mochyy.mochymusic.importer.YouTubeSessions
import com.mochyy.mochymusic.utils.PreferencesCache
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.catalog.CatalogAccount
import com.mochyy.mochymusic.module.catalog.extractBrandPageId
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.screens.profiles.ProfileRowSurface
import com.mochyy.mochymusic.ui.screens.setup.onboarding.Onb
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.viewmodels.ImportSyncViewModel

private val RowStrip = Color(0xFF4F4F4F)

// the channels this youtube login can act as, in the profile sheet's look; a tap switches and the sheet closes
fun PopupSheetState.showYouTubeAccountsSheet(viewModel: ImportSyncViewModel) {
    val host = this
    var handle: PopupSheetHandle? = null
    handle = showWithHandle(surface = Onb.Page) {
        YouTubeAccountsList(viewModel, onSwitched = { handle?.dismiss() }, add = {
            handle?.dismiss()
            host.showYouTubeSignInSheet()
        }, pickChannel = {
            var picker: PopupSheetHandle? = null
            picker = host.showWithHandle(fullBleed = true, surface = Onb.Page) {
                Text("Sign in, then use YouTube Music’s profile menu to switch channels before saving.",
                    color = Onb.Muted, fontSize = 14.sp,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = sheetHandleRoom() + 12.dp, bottom = 8.dp))
                YouTubeChannelPicker(
                    onSignedIn = {
                        viewModel.refreshYouTubeMeta()
                        viewModel.loadYouTubeAccounts()
                        picker?.dismiss()
                    },
                    onExit = { picker?.dismiss() },
                    modifier = Modifier.fillMaxWidth().weight(1f).windowInsetsPadding(WindowInsets.navigationBars),
                )
            }
        })
    }
}

@Composable
private fun ColumnScope.YouTubeAccountsList(viewModel: ImportSyncViewModel, onSwitched: () -> Unit, add: () -> Unit, pickChannel: () -> Unit) {
    val accounts by viewModel.ytAccounts.collectAsState()
    val switching by viewModel.ytSwitchingTo.collectAsState()
    Column(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(top = sheetHandleRoom() + 8.dp, bottom = 22.dp)
            .padding(horizontal = 22.dp),
    ) {
        val prefs by PreferencesCache.snapshot
        val saved = remember(prefs) { YouTubeSessions.labels(prefs) }
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val sync by viewModel.youTubeState.collectAsState()
        val live by viewModel.liveSyncState.collectAsState()
        var removing by remember { mutableStateOf<String?>(null) }
        var opening by remember { mutableStateOf<String?>(null) }
        val switchingAccount = switching != null || opening != null
        val syncing = sync.running ||
            live.overallStatus is com.mochyy.mochymusic.utils.SyncStatus.Syncing
        val busy = switchingAccount || syncing
        var manage by remember { mutableStateOf(false) }
        val groups = remember(saved) { saved.sortedByDescending { it.active }.groupBy { it.group } }
        val current = saved.firstOrNull { it.active }
        val hasChoices = current != null && groups[current.group].orEmpty().size > 1
        var requested by remember(current?.id) { mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(current?.id) {
            if (current != null && !hasChoices) {
                requested = true
                viewModel.loadYouTubeAccounts()
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.yt_accounts_switch_cd), color = Color.White, fontSize = 20.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (requested && accounts == null) {
                CircularProgressIndicator(Modifier.size(16.dp), color = Onb.Muted, strokeWidth = 2.dp)
            }
            Text(stringResource(R.string.svc_integration_refresh), color = Onb.Muted, fontSize = 14.sp,
                modifier = Modifier.clickable(enabled = !busy && (!requested || accounts != null)) {
                    requested = true
                    viewModel.requestYouTubeAccounts(refresh = true)
                }.padding(12.dp))
        }
        if (switchingAccount && syncing) {
            Text(stringResource(R.string.sonora_switch_sync_wait), color = Onb.Muted, fontSize = 13.sp)
        }
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            groups.forEach { (group, channels) ->
                val active = channels.any { it.active }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(channels.firstOrNull { it.email.isNotBlank() }?.email ?: "YouTube Music",
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = Onb.Muted, fontSize = 13.sp)
                    if (manage && !active) Text("Remove", color = Color.White, fontSize = 13.sp,
                        modifier = Modifier.clickable(enabled = !busy) { removing = group }.padding(12.dp))
                }
                if (removing == group) {
                    Text("Remove this login and all its channels from this device? Local libraries will stay on disk.",
                        color = Onb.Muted, fontSize = 14.sp)
                    Row {
                        Text("Cancel", color = Color.White, modifier = Modifier.clickable { removing = null }.padding(12.dp))
                        Text("Remove account", color = Color.White, modifier = Modifier.clickable(enabled = !busy) {
                            scope.launch {
                                runCatching { YouTubeSessions.remove(context, group) }.onFailure {
                                    android.widget.Toast.makeText(context, R.string.yt_login_failed, 0).show()
                                }
                                removing = null
                            }
                        }.padding(12.dp))
                    }
                }
                channels.forEach { channel ->
                    Row(
                        Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(18.dp))
                            .background(ProfileRowSurface).clickable(enabled = !switchingAccount && !channel.active) {
                                opening = channel.id
                                scope.launch {
                                    runCatching { YouTubeSessions.select(context, channel.id) }.onSuccess {
                                        opening = null
                                        viewModel.refreshYouTubeMeta()
                                        onSwitched()
                                    }.onFailure {
                                        opening = null
                                        android.widget.Toast.makeText(context, R.string.yt_login_failed, 0).show()
                                    }
                                }
                            }.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val label = channel.name.ifBlank { channel.handle.ifBlank { "YouTube Music" } }
                        AccountCircle(channel.avatar, label, 44.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                            Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOf(if (channel.brand) "Brand account" else "Personal", channel.handle)
                                .filter { it.isNotBlank() }.joinToString(" · "), color = Onb.Muted,
                                fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (channel.active) Icon(painterResource(R.drawable.check),
                            stringResource(R.string.yt_accounts_current_cd), tint = Color.White, modifier = Modifier.size(20.dp))
                        if (opening == channel.id) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White)
                    }
                }
                if (active && requested) {
                    if (accounts?.isEmpty() == true) {
                        Text(stringResource(R.string.sonora_channels_unavailable), color = Onb.Muted, fontSize = 13.sp)
                    }
                    accounts.orEmpty().filterNot { candidate ->
                        channels.any { it.matches(candidate) }
                    }.forEach { account ->
                        AccountRow(account, switching == account,
                            if (switchingAccount) null else ({ viewModel.switchYouTubeAccount(account, onSwitched) }))
                    }
                }
            }
        }
        if (groups.size > 1) {
            Text(stringResource(if (manage) R.string.sonora_switch_done else R.string.sonora_manage_logins),
                color = Color.White, fontSize = 14.sp, modifier = Modifier.fillMaxWidth()
                    .clickable(enabled = !busy) { manage = !manage; removing = null }.padding(vertical = 12.dp))
        }
        Text(stringResource(R.string.sonora_missing_channel), color = Onb.Muted, fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth().clickable(enabled = !busy, onClick = pickChannel).padding(vertical = 14.dp))
        Text("+  Add Google account", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(22.dp))
                .background(ProfileRowSurface).clickable(enabled = !busy, onClick = add).padding(18.dp))
    }
}

// one channel, built like a profile row: picture, name, its handle or email, and the card's side strip
@Composable
private fun AccountRow(account: CatalogAccount, busy: Boolean, onClick: (() -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(ProfileRowSurface)
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = RemoteFocus, onClick = onClick)
                } else Modifier,
            ),
    ) {
        Spacer(Modifier.width(16.dp))
        Box(contentAlignment = Alignment.Center) {
            AccountCircle(account.thumbnailUrl, account.name, 50.dp)
            if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(
                account.name,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val kind = if (extractBrandPageId(account.pageId, account.dataSyncId) != null) "Brand account" else "Personal"
        listOfNotNull(kind, account.handle ?: account.email).joinToString(" · ").let { line ->
                Text(
                    line,
                    color = Onb.Muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (account.selected) {
            Icon(
                painterResource(R.drawable.check),
                contentDescription = stringResource(R.string.yt_accounts_current_cd),
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
        }
        Box(Modifier.width(22.dp).fillMaxHeight().background(RowStrip))
    }
}
