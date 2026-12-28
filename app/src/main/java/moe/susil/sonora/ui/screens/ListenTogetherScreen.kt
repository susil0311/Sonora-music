package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.personality.CrushAside
import moe.susil.sonora.ui.personality.occasional

import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.haptics.Haptic
import androidx.compose.animation.core.snap
import moe.susil.sonora.ui.theme.MidnightTokens
import moe.susil.sonora.ui.icons.SfIcons
import android.content.Intent
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import moe.susil.sonora.ui.components.IosSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.R
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.listentogether.ListenTogether
import moe.susil.sonora.data.listentogether.PartyActivity
import moe.susil.sonora.data.listentogether.PartyMember
import moe.susil.sonora.data.listentogether.ServerUrlError
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun ServerUrlError.toMessageRes(): Int = when (this) {
    ServerUrlError.Whitespace -> R.string.listen_together_err_whitespace
    ServerUrlError.InvalidScheme -> R.string.listen_together_invalid_server_url
    ServerUrlError.InvalidHost -> R.string.listen_together_invalid_server_url
    ServerUrlError.InvalidPort -> R.string.listen_together_err_invalid_port
    ServerUrlError.InvalidPath -> R.string.listen_together_err_invalid_path
    ServerUrlError.HasPath -> R.string.listen_together_err_no_path
    ServerUrlError.HasQuery -> R.string.listen_together_err_no_query
    ServerUrlError.HasFragment -> R.string.listen_together_err_no_fragment
    ServerUrlError.Malformed -> R.string.listen_together_invalid_server_url
}

/** Online rooms and nearby rooms share one music-first room interface. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenTogetherScreen(
    signedIn: Boolean,
    inviteCode: String? = null,
    inviteServer: String? = null,
    onInviteHandled: () -> Unit = {},
    onSignIn: () -> Unit,
    contentPadding: PaddingValues,
    /**
     * Opens the server editor, which is mounted at the root rather than here.
     *
     * @see PartyServerEditor for why it cannot live on this screen.
     */
    onEditServer: () -> Unit,
    modifier: Modifier = Modifier,
    privatePlayback: Boolean = false,
    onRejoinRoomPlayback: () -> Unit = {},
) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val state by ListenTogether.state.collectAsStateWithLifecycle()
    val customServer by ListenTogether.customServerUrl.collectAsStateWithLifecycle()
    val serverStatus by ListenTogether.serverStatus.collectAsStateWithLifecycle()
    val activity by ListenTogether.activity.collectAsStateWithLifecycle()

    val nearby by ListenTogether.nearbyMode.collectAsStateWithLifecycle()
    var codeInput by remember(inviteCode) { mutableStateOf(inviteCode.orEmpty()) }
    var busy by remember(signedIn) { mutableStateOf(false) }
    var nearbyBusy by remember { mutableStateOf(false) }
    var advancedServer by remember { mutableStateOf(false) }
    var leaveConfirm by remember(state.code) { mutableStateOf(false) }
    var extrasOpen by remember(state.code) { mutableStateOf(false) }
    var failure by remember(signedIn) { mutableStateOf<String?>(null) }
    var nickname by remember { mutableStateOf(ListenTogether.nickname()) }
    var maxMembers by remember { mutableIntStateOf(5) }
    var pendingServerSwitchInvite by remember(signedIn) { mutableStateOf<Pair<String, String>?>(null) }
    var sheet by remember(signedIn) { mutableStateOf<PartySheet?>(null) }

    // Hoisted so a sheet can be *animated* away rather than dropped out of the
    // composition, which is the only way one sheet can hand over to another:
    // see the invite that follows a create.
    val sheetState = rememberModalBottomSheetState()

    /**
     * Hands the create sheet over to the invite sheet, with the party page
     * visible in between.
     *
     * Three separate things, and the order is the whole point. The create sheet
     * is *animated* down rather than dropped out of the composition, because
     * swapping one sheet's contents for another's under a drawer that never
     * moved is a swap, and a swap is the one thing that does not read as a new
     * sheet arriving. Then a beat with nothing over the page at all: what is
     * underneath has just become a different page — a code, a member list — and
     * an invite that rises immediately means nobody ever sees that it did. Only
     * then the invite, from a fresh mount, so it slides.
     */
    val showInviteAfterCreate: suspend () -> Unit = {
        runCatching { sheetState.hide() }
        sheet = null
        delay(INVITE_SHEET_DELAY_MS)
        // A second is long enough to have gone and opened something else in,
        // and being interrupted by a drawer nobody asked for is worse than not
        // being offered the link.
        if (sheet == null) sheet = PartySheet.Invite
    }

    /** The invite URL for a code, pointing at whichever server holds the party. */
    val inviteLinkFor: (String) -> String = ListenTogether::inviteLink

    /** The system chooser, with the link and the spoken-aloud code together. */
    val shareInvite: () -> Unit = {
        state.code?.let { partyCode ->
            val message = if (state.local) inviteLinkFor(partyCode) else inviteLinkFor(partyCode) +
                System.lineSeparator() + System.lineSeparator() +
                context.getString(R.string.listen_together_share_text, partyCode)
            context.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, message)
                    },
                    null,
                ),
            )
        }
    }

    /**
     * Looks a party up and puts its faces on screen, rather than joining it.
     *
     * Both doors in — a tapped link and six characters typed — come through
     * here, so what the listener agrees to is the same picture either way.
     */
    val openPartyPreview: (String, String?) -> Unit = { previewCode, previewServer ->
        busy = true
        failure = null
        val originatingSheet = sheet
        scope.launch {
            try {
                val result = ListenTogether.previewPartyWithServer(previewCode, previewServer)
                if (sheet == originatingSheet) {
                    result.onSuccess { (preview, target) -> sheet = PartySheet.Confirm(preview, target) }
                        .onFailure { failure = it.message }
                }
            } finally {
                busy = false
            }
        }
    }

    // A membership outlives the process; the socket does not. Opening it when
    // the screen is looked at — rather than on every cold start — is what keeps
    // a feature nobody is currently using off the radio.
    LaunchedEffect(signedIn, nearby) { if (signedIn && !nearby) ListenTogether.ensureConnected() }
    DisposableEffect(signedIn, nearby, state.local) {
        ListenTogether.setScreenActive(signedIn && !nearby && !state.local)
        onDispose {
            ListenTogether.setScreenActive(false)
        }
    }

    // A link tap is already an explicit request to join. Signed-out users keep
    // the populated code while the sign-in page is open.
    LaunchedEffect(inviteCode, inviteServer, signedIn, busy, state.local) {
        val code = inviteCode ?: return@LaunchedEffect
        if (state.local) {
            failure = context.getString(R.string.party_nearby_leave_first)
            onInviteHandled()
            return@LaunchedEffect
        }
        if (!signedIn || busy) return@LaunchedEffect
        ListenTogether.selectNearby(false)

        val activeServer = (ListenTogether.activePartyServerBase() ?: ListenTogether.effectiveIdleServerBase()).trim().trimEnd('/')
        val targetServer = inviteServer?.trim()?.trimEnd('/') ?: ListenTogether.defaultServer

        if (targetServer != activeServer) {
            pendingServerSwitchInvite = code to targetServer
            return@LaunchedEffect
        }

        if (state.code.equals(code, ignoreCase = true)) {
            onInviteHandled()
            return@LaunchedEffect
        }

        // A link says which party, not that this device has agreed to join it.
        // The confirm sheet is what actually joins — the same one a typed
        // code goes through, whether or not this device is already in a
        // party.
        openPartyPreview(code, targetServer)
        onInviteHandled()
    }

    pendingServerSwitchInvite?.takeIf { signedIn }?.let { (codeToJoin, serverToSet) ->
        val isSwitchToOfficial = serverToSet == ListenTogether.defaultServer
        PartySheetFrame(
            onDismissRequest = {
                pendingServerSwitchInvite = null
                onInviteHandled()
            },
            title = {
                Text(
                    stringResource(
                        if (isSwitchToOfficial) {
                            R.string.listen_together_official_server_dialog_title
                        } else {
                            R.string.listen_together_custom_server_dialog_title
                        }
                    ),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    if (isSwitchToOfficial) {
                        stringResource(R.string.listen_together_default_preview_message, codeToJoin)
                    } else {
                        stringResource(
                            R.string.listen_together_external_preview_message,
                            serverToSet,
                            codeToJoin,
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val toJoin = codeToJoin
                        val toSet = serverToSet
                        pendingServerSwitchInvite = null
                        // Same next step as any other invite: the confirm
                        // sheet, not an immediate join. This dialog is only
                        // consent to talk to a different server at all.
                        openPartyPreview(toJoin, toSet)
                        onInviteHandled()
                    },
                ) {
                    Text(
                        stringResource(R.string.listen_together_preview_room),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingServerSwitchInvite = null
                        onInviteHandled()
                    },
                ) {
                    Text(stringResource(R.string.cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }

    sheet?.takeIf { signedIn || (state.local && it == PartySheet.Invite) }?.let { open ->
        ModalBottomSheet(
            onDismissRequest = {
                sheet = null
                // Closed with the message unread is still read: leaving it set
                // would surface it on the page underneath, as a line about a
                // sheet that is no longer there.
                failure = null
            },
            sheetState = if (open == PartySheet.Invite) {
                rememberModalBottomSheetState(skipPartiallyExpanded = true)
            } else sheetState,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            shape = RoundedCornerShape(
                topStart = moe.susil.sonora.ui.theme.LocalDesignTokens.current.sheetRadius,
                topEnd = moe.susil.sonora.ui.theme.LocalDesignTokens.current.sheetRadius,
            ),
        ) {
            when (open) {
                PartySheet.Create -> CreatePartySheet(
                    avatarUrl = ListenTogether.myAvatarUrl(),
                    nickname = nickname,
                    onNicknameChange = {
                        nickname = it.take(80)
                        ListenTogether.setNickname(nickname)
                    },
                    maxMembers = maxMembers,
                    onMaxMembersChange = { maxMembers = it.coerceIn(2, 10) },
                    busy = busy,
                    enabled = signedIn,
                    error = failure,
                    onCreate = {
                        busy = true
                        failure = null
                        scope.launch {
                            val created = try {
                                ListenTogether.createParty(nickname, maxMembers)
                            } finally {
                                busy = false
                            }
                            created.onFailure { failure = it.message }
                            if (created.isSuccess) showInviteAfterCreate()
                        }
                    },
                )

                PartySheet.JoinCode -> JoinPartySheet(
                    code = codeInput,
                    onCodeChange = { typed ->
                        codeInput = typed.filter(Char::isLetterOrDigit)
                            .uppercase()
                            .take(ListenTogether.CODE_LENGTH)
                        // Typing is the retry. Keeping "no party with that
                        // code" on screen while the code is being corrected
                        // makes it read as a verdict on what is there now.
                        failure = null
                    },
                    busy = busy,
                    enabled = signedIn,
                    error = failure,
                    onSubmit = { openPartyPreview(codeInput, null) },
                )

                is PartySheet.Confirm -> JoinConfirmSheet(
                    preview = open.preview,
                    avatarUrl = ListenTogether.myAvatarUrl(),
                    nickname = nickname,
                    onNicknameChange = {
                        nickname = it.take(80)
                        ListenTogether.setNickname(nickname)
                    },
                    busy = busy,
                    error = failure,
                    onDismiss = {
                        sheet = null
                        failure = null
                    },
                    onJoin = {
                        busy = true
                        failure = null
                        scope.launch {
                            val problem = try { when (
                                val switched = ListenTogether.switchPartyWithRecovery(
                                    open.server,
                                    open.preview.code,
                                    nickname,
                                )
                            ) {
                                is ListenTogether.SwitchPartyResult.Success -> null
                                is ListenTogether.SwitchPartyResult.TargetFailedRecovered -> switched.targetError
                                is ListenTogether.SwitchPartyResult.TargetFailedNoParty -> switched.targetError
                            } } finally { busy = false }
                            failure = problem
                            if (problem == null) {
                                codeInput = ""
                                sheet = null
                            }
                        }
                    },
                )

                PartySheet.Invite -> if (state.local) NearbyInviteSheet(state) {
                    sheet = null
                    shareInvite()
                } else InviteSheet(
                    state = state,
                    link = inviteLinkFor(state.code.orEmpty()),
                    onShareLink = {
                        sheet = null
                        shareInvite()
                    },
                    onCopyCode = {
                        clipboard.setText(AnnotatedString(state.code.orEmpty()))
                        Toast.makeText(
                            context,
                            context.getString(R.string.copy_code),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                )
            }
        }
    }

    val stage = when {
        !state.inParty && nearby -> "nearby"
        !state.inParty || (!signedIn && !state.local) -> "online"
        state.you == null -> "pairing"
        else -> "room"
    }
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val reduced = rememberMixtapeReduceMotion() || lightweightMotion
    val roomAccent = roomArtworkAccent(state, stage == "room")
    val scroll = rememberScrollState()
    val stageKey = stage to state.code?.takeIf { stage == "room" || stage == "pairing" }
    var previousStage by remember { mutableStateOf(stageKey) }
    LaunchedEffect(stageKey) {
        if (previousStage != stageKey) {
            scroll.scrollTo(0)
            previousStage = stageKey
        }
    }
    // Vibrate on a newly established membership only; a retained room or a
    // reconnect is not another join. The platform controls haptic feedback.
    val haptic = rememberHaptics()
    var joinedRoom by remember { mutableStateOf(state.code?.takeIf { state.you != null }) }
    LaunchedEffect(state.code, state.you?.memberId, state.canSyncPlayback) {
        if (state.code == null) joinedRoom = null
        else if (state.you != null && state.canSyncPlayback && joinedRoom != state.code) {
            joinedRoom = state.code
            haptic.play(Haptic.Select)
        }
    }

    // Custom gradient/layout containers do not establish a Material content
    // color. Seed the active theme so bare headings and icons stay legible.
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .then(roomAtmosphere(roomAccent, stage == "room"))
                // Keep the viewport and room atmosphere edge-to-edge. As on
                // Settings, reserve chrome space inside the scrolling content
                // so the last row clears the bars without a hard clipped strip.
                // MainActivity's floating-bar scrim and tap guard handle overlap.
                .verticalScroll(scroll)
                .padding(contentPadding)
                .padding(bottom = 12.dp),
        ) {
            if (tokens.isBrutalist) {
                Text(stringResource(R.string.listen_together),
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp).semantics { heading() })
            } else SettingsPageTitle(stringResource(R.string.listen_together))
            NearbyApprovalDialog()
            if (!state.inParty) {
                ListenModePicker(nearby, !busy && !nearbyBusy) { selected ->
                    ListenTogether.selectNearby(selected)
                    failure = null
                    advancedServer = false
                }
            }
            Column(Modifier.fillMaxWidth().then(partyArrival(stageKey, reduced))) {
                if (!state.inParty && nearby) {
                    NearbyPartyLanding(scope) { nearbyBusy = it }
                } else if (!state.inParty || (!signedIn && !state.local)) {
                    PartyLanding(
                        avatarUrl = if (signedIn) ListenTogether.myAvatarUrl() else null,
                        signedIn = signedIn,
                        enabled = !signedIn || !busy,
                        onSignIn = onSignIn,
                        // The last attempt's message does not belong on the next one.
                        onCreate = {
                            failure = null
                            if (signedIn) sheet = PartySheet.Create else onSignIn()
                        },
                        onJoin = {
                            failure = null
                            if (signedIn) sheet = PartySheet.JoinCode else onSignIn()
                        },
                    )
                } else if (state.you == null) {
                    // The pairing dialog may be waiting on the other device. Do not
                    // render an empty room with unusable controls during that phase.
                    Surface(Modifier.fillMaxWidth().padding(horizontal = GROUP_INSET, vertical = 8.dp),
                        shape = RoundedCornerShape(MidnightTokens.sheetRadius), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            CircularProgressIndicator(Modifier.size(32.dp))
                            Text(if (state.local) stringResource(R.string.room_ui_connecting_near) else stringResource(R.string.room_ui_connecting_remote), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center)
                            Text(if (state.local) stringResource(R.string.room_ui_pair_help) else stringResource(R.string.room_ui_preparing),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            TextButton(onClick = { scope.launch { ListenTogether.leaveParty() } }) { Text(stringResource(R.string.cancel)) }
                        }
                    }
                } else {
                    if (privatePlayback) {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = GROUP_INSET),
                            shape = RoundedCornerShape(MidnightTokens.chromeRadius),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    stringResource(R.string.listen_together_private_status),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    stringResource(
                                        if (state.playback.track == null) R.string.listen_together_private_empty_room
                                        else R.string.listen_together_private_status_body,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = onRejoinRoomPlayback,
                                    enabled = state.canSyncPlayback && state.playback.track != null,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(MidnightTokens.chromeRadius),
                                ) {
                                    Text(stringResource(R.string.listen_together_rejoin_playback))
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    InAParty(
                        state = state,
                        accent = roomAccent,
                        privatePlayback = privatePlayback,
                        onCopy = {
                            clipboard.setText(AnnotatedString(state.code.orEmpty()))
                            Toast.makeText(context, context.getString(R.string.copy_code), Toast.LENGTH_SHORT).show()
                        },
                        onShare = { sheet = PartySheet.Invite },
                        onSetCapacity = ListenTogether::setMaxMembers,
                        onSetHostOnlyControl = ListenTogether::setHostOnlyControl,
                        onKick = ListenTogether::kick,
                    )
                    if (state.local) {
                        Surface(shape = RoundedCornerShape(MidnightTokens.cardRadius), color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = GROUP_INSET, vertical = 7.dp)) {
                            Column {
                                TextButton(onClick = { haptic.play(Haptic.Tap); extrasOpen = !extrasOpen }, modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                                    Text(stringResource(R.string.room_ui_more), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    Icon(if (extrasOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null)
                                }
                                if (extrasOpen) {
                                    NearbyAudioPanel(state, scope)
                                    NearbyHandoffPanel(state, scope)
                                }
                            }
                        }
                    }
                    PartyActivityList(activity)
                    OutlinedButton(onClick = { leaveConfirm = true }, modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = GROUP_INSET, vertical = 12.dp).heightIn(min = 52.dp),
                        shape = RoundedCornerShape(MidnightTokens.chromeRadius)) {
                        Icon(SfIcons.Logout, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(9.dp))
                        Text(stringResource(R.string.listen_together_leave), color = MaterialTheme.colorScheme.error)
                    }
                    if (leaveConfirm) AlertDialog(onDismissRequest = { leaveConfirm = false },
                        title = { Text(if (state.local && state.you?.isHost == true) stringResource(R.string.room_ui_end_title) else stringResource(R.string.room_ui_leave_title)) },
                        text = { Text(if (state.local && state.you?.isHost == true)
                            stringResource(R.string.room_ui_end_hint)
                            else stringResource(R.string.room_ui_leave_hint)) },
                        confirmButton = { TextButton(onClick = { leaveConfirm = false; sheet = null; scope.launch { ListenTogether.leaveParty() } }) {
                            Text(if (state.local && state.you?.isHost == true) stringResource(R.string.room_ui_end) else stringResource(R.string.room_ui_leave), color = MaterialTheme.colorScheme.error)
                        } }, dismissButton = { TextButton(onClick = { leaveConfirm = false }) { Text(stringResource(R.string.cancel)) } })

                }

            }

            // Only when nothing is covering it. A sheet is a drawer over the bottom
            // of this page, and every failure it can produce is already shown
            // inside it — printing the same line down here as well means printing
            // it where it cannot be read.
            if ((signedIn || nearby || state.local) && sheet == null) {
                (failure ?: state.error?.let { raw ->
                    if (nearby || state.local) {
                        when (raw) {
                            "Nearby room ended or join declined.", "Nearby pairing cancelled.",
                            "Nearby join declined or room full.", "Nearby host stopped.",
                            "Nearby host is no longer reachable.", "Hosting transferred to another listener." -> raw
                            else -> stringResource(R.string.room_ui_interrupted)
                        }
                    } else raw
                })?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = GROUP_INSET + 4.dp, end = GROUP_INSET + 4.dp, top = 12.dp),
                    )
                }
            }

            if (signedIn && !state.inParty && !nearby) {
                val statusText = when (serverStatus.health) {
                    ListenTogether.Health.ONLINE -> stringResource(R.string.room_ui_online)
                    ListenTogether.Health.CHECKING -> stringResource(R.string.room_ui_checking)
                    ListenTogether.Health.OFFLINE -> stringResource(R.string.room_ui_offline)
                    ListenTogether.Health.UNKNOWN -> stringResource(R.string.room_ui_unknown)
                }
                Surface(shape = if (tokens.isBrutalist) tokens.cardShape else RoundedCornerShape(MidnightTokens.chromeRadius),
                    color = if (tokens.isBrutalist) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = if (tokens.isBrutalist) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).background(
                                if (serverStatus.health == ListenTogether.Health.ONLINE) {
                                     if (tokens.isBrutalist) {
                                        if (MaterialTheme.colorScheme.background.luminance() > 0.5f) Color(0xFF2E7D52)
                                        else tokens.brutalistMint(MaterialTheme.colorScheme.background)
                                    } else MaterialTheme.colorScheme.primary
                                 } else MaterialTheme.colorScheme.outline, CircleShape))
                            Text(statusText, Modifier.weight(1f).padding(start = 9.dp).semantics { liveRegion = LiveRegionMode.Polite },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (serverStatus.health == ListenTogether.Health.OFFLINE)
                                    MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                            TextButton(onClick = { ListenTogether.refreshServerHealth(showChecking = true) },
                                enabled = serverStatus.health != ListenTogether.Health.CHECKING) { Text(stringResource(R.string.room_ui_refresh)) }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
                        TextButton(onClick = { haptic.play(Haptic.Tap); advancedServer = !advancedServer }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.room_ui_advanced), Modifier.weight(1f))
                            Icon(if (advancedServer) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null)
                        }
                        if (advancedServer) {
                            ServerHealthRow(serverStatus, onRecheck = { ListenTogether.refreshServerHealth(showChecking = true) })
                            SettingsRow(icon = SfIcons.Dns, title = stringResource(R.string.listen_together_custom_server),
                                subtitle = if (customServer.isBlank()) stringResource(R.string.room_ui_default_server) else stringResource(R.string.room_ui_custom_server),
                                enabled = !busy, onClick = onEditServer)
                        }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun ListenModePicker(nearby: Boolean, enabled: Boolean, select: (Boolean) -> Unit) {
    val feedback = rememberHaptics()
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val accent = if (tokens.isBrutalist) {
        if (colors.background.luminance() > 0.5f) tokens.brutalistYellow else tokens.brutalistMint(colors.background)
    } else MidnightTokens.brandAccent(colors.surfaceContainerHigh)
    val trackShape = if (tokens.isBrutalist) tokens.cardShape else RoundedCornerShape(MidnightTokens.cardRadius)
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp).selectableGroup()
        .clip(trackShape).background(if (tokens.isBrutalist) colors.surface else colors.surfaceContainer)
        .then(if (tokens.isBrutalist) Modifier.border(tokens.borderWidth, colors.outline, trackShape) else Modifier).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(false, true).forEach { local ->
            val active = nearby == local
            val shape = if (tokens.isBrutalist) tokens.fieldShape else RoundedCornerShape(MidnightTokens.chromeRadius)
            val selectedInk = if (tokens.isBrutalist) tokens.brutalistOnAccent(accent) else accent
            Column(Modifier.weight(1f).clip(shape)
                .background(if (active) { if (tokens.isBrutalist) accent else lerp(colors.surfaceContainerHigh, accent, .14f) } else Color.Transparent)
                .border(
                    width = if (active && tokens.isBrutalist) tokens.borderWidth else if (active) 0.75.dp else 0.dp,
                    color = if (active) { if (tokens.isBrutalist) colors.outline else accent.copy(alpha = 0.42f) } else Color.Transparent,
                    shape = shape,
                )
                .selectable(selected = active, enabled = enabled, role = Role.Tab, onClick = { if (!active) { feedback.play(Haptic.Select); select(local) } })
                .padding(horizontal = 10.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (local) Icons.Rounded.Wifi else Icons.Rounded.Public, null, Modifier.size(20.dp),
                        tint = if (active) selectedInk else colors.onSurfaceVariant)
                    Spacer(Modifier.width(7.dp))
                    Text(stringResource(if (local) R.string.party_nearby else R.string.party_online),
                        style = MaterialTheme.typography.titleMedium, fontWeight = if (tokens.isBrutalist) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (active && tokens.isBrutalist) selectedInk else colors.onSurface, modifier = Modifier.weight(1f))
                    if (active) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp), tint = selectedInk)
                }
                Text(if (local) stringResource(R.string.room_ui_nearby_hint) else stringResource(R.string.room_ui_online_hint),
                    style = MaterialTheme.typography.labelSmall, color = if (active && tokens.isBrutalist) selectedInk.copy(alpha = 0.85f) else colors.onSurfaceVariant, maxLines = 2)
            }
        }
    }
}

/**
 * Whether the party server is answering, before anything else on the screen.
 *
 * Every other failure in this feature looks the same from the outside — a code
 * that will not create, a join that sits there — and most of the time the
 * answer is simply that the server is asleep or unreachable. Saying so up front
 * is the difference between a feature that looks broken and one that is waiting.
 *
 * Deliberately says nothing about *where* the server is. The address this build
 * uses is not shown here, on the row below, or in any log — see
 * [ListenTogether.customServerUrl].
 */
@Composable
private fun ServerHealthRow(
    status: ListenTogether.ServerStatus,
    onRecheck: () -> Unit,
) {
    SettingsGroup {
        SettingsRow(
            icon = when (status.health) {
                ListenTogether.Health.ONLINE -> SfIcons.CloudDone
                ListenTogether.Health.OFFLINE -> SfIcons.CloudOff
                else -> SfIcons.Cloud
            },
            title = stringResource(R.string.listen_together_server),
            subtitle = when (status.health) {
                ListenTogether.Health.ONLINE ->
                    if (status.isFallback) {
                        stringResource(R.string.listen_together_server_online_fallback, status.latencyMs)
                    } else {
                        stringResource(R.string.listen_together_server_online, status.latencyMs)
                    }
                ListenTogether.Health.OFFLINE ->
                    stringResource(R.string.listen_together_server_offline)
                ListenTogether.Health.CHECKING ->
                    stringResource(R.string.listen_together_server_checking)
                ListenTogether.Health.UNKNOWN ->
                    stringResource(R.string.listen_together_server_unknown)
            },
            trailing = if (status.health == ListenTogether.Health.CHECKING) ({ Spinner() }) else null,
            enabled = status.health != ListenTogether.Health.CHECKING,
            onClick = onRecheck,
        )
    }
}

/**
 * How long the newly made party sits on screen before the invite rises over it.
 *
 * Long enough to be a page that was arrived at rather than a frame that flashed
 * past, short enough that nobody has started reading the member list yet.
 */
private const val INVITE_SHEET_DELAY_MS = 1_000L

/** The six cells of [PartyCodeField], and the Join button under them. */
internal val CODE_CELL_SHAPE = RoundedCornerShape(MidnightTokens.fieldRadius)

/**
 * The party code, entered as six cells rather than one box.
 *
 * A code that gets read out loud and typed in by somebody else is a sequence of
 * characters, not a word. Six cells say so without a hint line: they show how
 * many are wanted, which one is being typed, and how far in the reading has
 * got — see [listen_together_code_footer][R.string.listen_together_code_footer]
 * for why the alphabet avoids O and I.
 *
 * One [BasicTextField] underneath, not six. Six fields means six focus targets
 * to hand along on every keystroke and back again on every backspace, and a
 * pasted code that lands entirely in the first one. So the real field is
 * invisible, laid over the cells at [Modifier.matchParentSize], and the cells
 * are only ever a picture of what it holds.
 */
@Composable
internal fun PartyCodeField(
    code: String,
    onCodeChange: (String) -> Unit,
    enabled: Boolean,
    onSubmit: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val reduced = rememberMixtapeReduceMotion() || lightweightMotion
    // Rebuilt on every change so the selection is pinned back to the end. The
    // field spans the whole row and shows nothing, so without this a tap
    // anywhere along it would drop the caret into the middle of the code and
    // the next character would appear in a cell that isn't the lit one.
    val field = remember(code) { TextFieldValue(code, TextRange(code.length)) }

    Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(ListenTogether.CODE_LENGTH) { index ->
                CodeCell(
                    char = code.getOrNull(index),
                    // Only ever one cell, and only while the keyboard is up: a
                    // ring left lit on a field nobody is typing into reads as
                    // something being wrong with it.
                    active = focused && index == code.length.coerceAtMost(ListenTogether.CODE_LENGTH - 1),
                    enabled = enabled,
                    reduced = reduced,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        BasicTextField(
            value = field,
            onValueChange = { onCodeChange(it.text) },
            enabled = enabled,
            singleLine = true,
            // Both invisible: the cells are where the typing shows up, and a
            // second caret drifting along behind them would be the giveaway
            // that this is one field wearing a costume.
            textStyle = TextStyle(color = Color.Transparent),
            cursorBrush = SolidColor(Color.Transparent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { if (code.length == ListenTogether.CODE_LENGTH) onSubmit() },
            ),
            modifier = Modifier
                .matchParentSize()
                .onFocusChanged { focused = it.isFocused },
        )
    }
}

/** One character's worth of [PartyCodeField]. */
@Composable
private fun CodeCell(
    char: Char?,
    active: Boolean,
    enabled: Boolean,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    // Animated because the ring moves cell to cell as the code is typed, and a
    // border that simply appears one box to the right on each keystroke reads
    // as flicker rather than as travel.
    //
    // Every cell keeps a ring; only its colour changes. Lighting one and
    // leaving the other five with nothing at all is what turned six boxes into
    // a single floating square — there has to be a row of somewhere-to-type
    // first, or the lit one is not "the cell you are on", it is the only cell.
    val ring by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.outline
            active -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.outline
        },
        animationSpec = if (reduced) snap() else tween(160),
        label = "party code cell ring",
    )
    Box(
        modifier = modifier
            .height(52.dp)
            // A raised surface, because these now live in a sheet whose container
            // is the page background: a cell painted in that colour is a cell
            // nobody can see.
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CODE_CELL_SHAPE)
            .border(1.5.dp, ring, CODE_CELL_SHAPE),
        contentAlignment = Alignment.Center,
    ) {
        if (char != null) {
            Text(
                text = char.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        } else if (active) {
            // A caret, and only in the empty cell being typed into — once there
            // is a character to show, the character already answers "where am I".
            val blink = if (reduced) null else rememberInfiniteTransition(label = "party code caret")
            val alpha = blink?.animateFloat(
                initialValue = 1f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 600, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "party code caret alpha",
            )
            Box(
                Modifier
                    .size(width = 2.dp, height = 22.dp)
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = alpha?.value ?: 1f),
                        RoundedCornerShape(1.dp),
                    ),
            )
        }
    }
}

@Composable
private fun InAParty(
    state: ListenTogether.State,
    accent: Color,
    privatePlayback: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSetCapacity: (Int) -> Unit,
    onSetHostOnlyControl: (Boolean) -> Unit,
    onKick: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = GROUP_INSET)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (state.local) R.string.party_room_nearby else R.string.party_room_online),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                Text(stringResource(if (state.you?.isHost == true) R.string.party_room_hosting else R.string.party_room_listening),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(onClick = onCopy, shape = RoundedCornerShape(MidnightTokens.artworkRadius), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(state.code.orEmpty(), fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
                    Spacer(Modifier.width(8.dp))
                    Icon(SfIcons.ContentCopy, stringResource(R.string.copy_code), Modifier.size(17.dp))
                }
            }
        }
        NowPlayingInTheParty(state, accent, privatePlayback)
        PartyShortcuts(state, onShare, accent)
    }

    SettingsGroup(
        header = stringResource(
            R.string.listen_together_listening,
            state.members.size,
            state.maxMembers,
        ),
        footer = stringResource(R.string.listen_together_members_footer, state.maxMembers),
    ) {
        val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
        val reduced = rememberMixtapeReduceMotion() || lightweightMotion
        val initialIds = remember(state.code) { state.members.map { it.memberId }.toSet() }
        state.members.forEachIndexed { index, member ->
            key(state.code, member.memberId) {
                if (index > 0) RowDivider()
                Column(Modifier.fillMaxWidth().then(partyArrival(member.memberId, reduced, 6.dp,
                    animate = member.memberId !in initialIds))) {
                    MemberRow(member = member, isYou = member.memberId == state.you?.memberId,
                        canKick = state.canSyncPlayback && state.you?.isHost == true && !member.isHost,
                        onKick = { onKick(member.memberId) })
                }
            }
        }
    }

    if (state.you?.isHost == true) SettingsGroup {
        var expanded by remember(state.code) { mutableStateOf(false) }
        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.party_room_settings), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Icon(if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null)
        }
        val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
        val duration = if (rememberMixtapeReduceMotion() || lightweightMotion) 0 else 180
        androidx.compose.animation.AnimatedVisibility(
            visible = expanded,
            enter = androidx.compose.animation.expandVertically(tween(duration)) + androidx.compose.animation.fadeIn(tween(duration)),
            exit = androidx.compose.animation.shrinkVertically(tween(duration)) + androidx.compose.animation.fadeOut(tween(duration)),
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = ROW_INSET, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.listen_together_party_size),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    TextButton(onClick = { onSetCapacity(state.maxMembers - 1) }, enabled = state.canSyncPlayback && state.maxMembers > maxOf(2, state.members.size)) {
                            val label = stringResource(R.string.room_ui_decrease)
                            Text("−", modifier = Modifier.semantics { contentDescription = label })
                        }
                    Text("${state.maxMembers}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(28.dp), textAlign = TextAlign.Center)
                    TextButton(onClick = { onSetCapacity(state.maxMembers + 1) }, enabled = state.canSyncPlayback && state.maxMembers < 10) {
                            val label = stringResource(R.string.room_ui_increase)
                            Text("+", modifier = Modifier.semantics { contentDescription = label })
                        }
                }
                RowDivider()
                SettingsRow(
                    icon = SfIcons.Lock,
                    title = stringResource(R.string.listen_together_host_only),
                    subtitle = stringResource(R.string.listen_together_host_only_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = state.hostOnlyControl,
                            onCheckedChange = { if (state.canSyncPlayback) onSetHostOnlyControl(it) },
                        )
                    },
                    enabled = state.canSyncPlayback,
                    onClick = { onSetHostOnlyControl(!state.hostOnlyControl) },
                )
                if (state.local) {
                    RowDivider()
                    SettingsRow(icon = SfIcons.Lock, title = stringResource(R.string.party_nearby_lock),
                        subtitle = stringResource(R.string.party_nearby_lock_help),
                        trailing = { IosSwitch(checked = state.nearbyLocked, onCheckedChange = { if (state.canSyncPlayback) ListenTogether.lockNearbyRoom(it) }) },
                        enabled = state.canSyncPlayback, onClick = { ListenTogether.lockNearbyRoom(!state.nearbyLocked) })
                }
            }
        }
    }

}

/**
 * What the party is playing, and where its playhead is right now.
 *
 * The position is recomputed on a tick rather than read out of the last frame,
 * because that *is* the feature: between server updates each device advances the
 * same anchored position on its own clock, and two phones side by side should
 * show the same number. A value that only moved when a frame arrived would
 * prove nothing.
 */
@Composable
private fun NowPlayingInTheParty(state: ListenTogether.State, accent: Color, privatePlayback: Boolean) {
    val foreground = moe.susil.sonora.ui.rememberIsForeground()
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val track = state.playback.track
    var positionMs by remember(state.code, track?.videoId) { mutableLongStateOf(state.playback.effectivePositionMs) }

    LaunchedEffect(state.playback, state.clockSynced, state.code, state.connection, foreground, lightweightMotion) {
        if (!foreground) return@LaunchedEffect
        do {
            if (track == null) positionMs = 0L
            else ListenTogether.partyPositionMs()?.let { positionMs = it }
            if (track == null || !state.playback.isPlaying || !state.canSyncPlayback) break
            // This is a visual estimate, not the synchronization loop.
            // The server/player still uses its precise anchored clock.
            delay(if (lightweightMotion) 1_000L else 250L)
        } while (true)
    }

    val nothingPlaying = voiceText(VoiceLine.LISTEN_TOGETHER_NOTHING_PLAYING, stringResource(R.string.listen_together_nothing_playing))

    PartyHero(
        state = state,
        title = track?.title?.takeIf { it.isNotBlank() } ?: if (state.members.size == 2 && !privatePlayback) {
            CrushAside.ROOM.occasional(nothingPlaying)
        } else nothingPlaying,
        position = elapsed(positionMs) + (track?.durationMs?.takeIf { it > 0 }?.let { " / " + elapsed(it) } ?: ""),
        connection = if (privatePlayback) stringResource(R.string.listen_together_private_status) else connectionLine(state),
        privatePlayback = privatePlayback,
        accent = accent,
        progress = track?.durationMs?.takeIf { it > 0 }?.let { (positionMs.toFloat() / it).coerceIn(0f, 1f) },
    )
}

/** One line saying whether this device is actually keeping up, and how well. */
@Composable
private fun connectionLine(state: ListenTogether.State): String = when {
    state.connection != ListenTogether.Connection.LIVE ->
        stringResource(R.string.listen_together_reconnecting)
    // Live, but the clock has not been measured yet — so the position above is
    // the server's last word on it rather than this device's own reckoning, and
    // saying so is more use than a spinner.
    !state.clockSynced -> stringResource(R.string.listen_together_syncing_clock)
    state.roundTripMs >= 350L -> stringResource(R.string.party_room_slow_connection)
    else -> stringResource(R.string.party_room_connected)
}

@Composable
private fun MemberRow(member: PartyMember, isYou: Boolean, canKick: Boolean = false, onKick: () -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PartyMemberPortrait(member, MaterialTheme.colorScheme.primary, size = 40.dp, allowRoomAvatar = true)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = member.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isYou) {
                    Spacer(Modifier.width(8.dp))
                    Badge(stringResource(R.string.listen_together_you))
                }
            }
            // "Away" rather than "offline": the slot is still theirs, and the
            // server holds it through a grace period precisely so a tunnel or a
            // locked screen does not read to everyone else as leaving.
            if (!member.connected) {
                Text(
                    text = stringResource(R.string.listen_together_away),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (member.isHost) {
            Spacer(Modifier.width(8.dp))
            Badge(stringResource(R.string.listen_together_host))
        } else if (canKick) {
            TextButton(onClick = onKick) { Text(stringResource(R.string.listen_together_remove)) }
        }
    }
}

@Composable
private fun PartyActivityList(entries: List<PartyActivity>) {
    if (entries.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    SettingsGroup {
        TextButton(onClick = { open = !open }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.party_room_activity), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Icon(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null)
        }
        if (open) Column(Modifier.fillMaxWidth().heightIn(max = 220.dp)
            .verticalScroll(rememberScrollState()).padding(horizontal = ROW_INSET, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            entries.forEach { entry ->
                Text(entry.by + " · " + entry.detail.ifBlank { entry.action }, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }

}

@Composable
private fun Spinner(modifier: Modifier = Modifier.size(18.dp)) {
    CircularProgressIndicator(
        strokeWidth = 2.dp,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    )
}

private fun elapsed(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val minutes = total / 60
    val seconds = total % 60
    return "%d:%02d".format(minutes, seconds)
}


