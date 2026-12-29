package moe.susil.sonora.ui.screens

import androidx.compose.ui.res.stringResource
import moe.susil.sonora.R
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextAlign
import moe.susil.sonora.data.YtMusicRepository
import moe.susil.sonora.playback.inviteUri
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.susil.sonora.ui.icons.SonoraIcons
import moe.susil.sonora.playback.PlaylistCapture

private enum class Step { Start, New, Join, Settings, Invite }

@Composable
internal fun CollaborationCard(open: (Boolean) -> Unit) {
    val settingsLabel = stringResource(R.string.collab_settings)
    Surface(onClick = { open(false) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(SonoraIcons.Share, null)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.collab_make), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.collab_subtitle), style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = { open(true) }) { Text(stringResource(R.string.listen_together_invite)) }
            IconButton(onClick = { open(false) }) {
                Text("•••", modifier = Modifier.semantics { contentDescription = settingsLabel })
            }
        }
    }
}

@Composable
private fun Cover(coral: Boolean = false) {
    val colors = if (coral) listOf(Color(0xFFFF676F), Color(0xFFFF914F))
        else listOf(Color(0xFF607DE8), Color(0xFF7845A7))
    Canvas(Modifier.size(112.dp).background(Brush.linearGradient(colors), RoundedCornerShape(22.dp))) {
        val r = size.width / 6
        drawCircle(Color.White.copy(alpha = .56f), r, center - Offset(r * .9f, 0f))
        drawCircle(Color.White, r, center + Offset(r * .9f, 0f), style = Stroke(2.dp.toPx()))
    }
}

@Composable
private fun Toggle(title: String, caption: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(caption, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked, change, enabled = enabled)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CollaborationSheet(
    initialId: String, initialTitle: String, invite: Boolean, signedIn: Boolean, signIn: () -> Unit,
    create: suspend (String, String, Boolean) -> String?, joined: (String, String) -> Unit, close: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val capture = remember { PlaylistCapture(context.applicationContext) }
    var id by remember { mutableStateOf(initialId.removePrefix("VL")) }
    var name by remember { mutableStateOf(if (id.isEmpty()) "" else initialTitle) }
    var description by remember { mutableStateOf("") }
    var link by remember { mutableStateOf(if (id.isEmpty()) initialTitle else "") }
    var step by remember { mutableStateOf(when {
        id.isNotEmpty() -> Step.Settings
        link.isNotEmpty() -> Step.Join
        else -> Step.Start
    }) }
    var allow by remember { mutableStateOf<Boolean?>(if (id.isEmpty() || invite) true else null) }
    var privacy by remember { mutableStateOf<String?>(null) }
    var vote by remember { mutableStateOf<Int?>(null) }
    var auto by remember { mutableStateOf(id.isNotEmpty() && capture.target() == id) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf("") }
    var qr by remember { mutableStateOf(false) }
    val uri = remember(link) { inviteUri(link) }
    val list = uri?.getQueryParameter("list").orEmpty()
    val colors = MaterialTheme.colorScheme
    val wide = Modifier.fillMaxWidth().heightIn(min = 52.dp)

    fun runAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = 0
        scope.launch {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                error = when {
                    step == Step.Join -> R.string.collab_join_error
                    id.isEmpty() -> R.string.collab_create_error
                    else -> R.string.collab_update_error
                }
            } finally {
                busy = false
            }
        }
    }

    fun save() = runAction {
        if (id.isEmpty()) {
            id = checkNotNull(create(name.trim(), description, false))
            if (allow == false) allow = null
            step = Step.Settings
        }
        if (allow == true || privacy != null || (vote != null && vote != 2 && allow != false)) {
            val result = YtMusicRepository.editCollaboration(id, enabled = allow?.takeIf { it },
                privacy = privacy, vote = vote?.takeUnless { it == 2 || allow == false }).getOrThrow()
            privacy = null
            if (vote != 2 && allow != false) vote = null
            if (allow == true) {
                link = checkNotNull(inviteUri(result.orEmpty(), id)).toString()
                allow = null
            }
        }
        if (vote != null || allow == false) {
            YtMusicRepository.editCollaboration(id, enabled = allow, vote = vote).getOrThrow()
            vote = null
            if (allow == false) link = ""
            allow = null
        }
        if (auto) check(capture.choose(id)) else if (capture.target() == id) capture.choose("")
        if (link.isEmpty()) close() else step = Step.Invite
    }

    ModalBottomSheet(onDismissRequest = { if (!busy) close() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        key(step, signedIn) {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(
                colors.primary.copy(alpha = .13f), colors.surface))).imePadding()
                .verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (!signedIn || step == Step.Start) {
                    Cover()
                    Text(stringResource(R.string.collab_intro), style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center)
                    Text(stringResource(R.string.collab_intro_description),
                        textAlign = TextAlign.Center)
                    if (!signedIn) {
                        Text(stringResource(R.string.collab_sign_in_hint), textAlign = TextAlign.Center)
                        Button(signIn, wide) { Text(stringResource(R.string.sign_in)) }
                    } else {
                        Button({ link = ""; preview = ""; step = Step.New }, wide) { Text(stringResource(R.string.collab_new)) }
                        OutlinedButton({ step = Step.Join }, wide) { Text(stringResource(R.string.collab_join_link)) }
                    }
                } else {
                    if (id.isEmpty()) {
                        TextButton({ step = Step.Start; error = 0 }, Modifier.align(Alignment.Start), enabled = !busy) {
                            Text(stringResource(R.string.onboarding_back))
                        }
                    }
                    when (step) {
                        Step.Join -> {
                            Text(stringResource(R.string.collab_join_title), style = MaterialTheme.typography.headlineSmall)
                            OutlinedTextField(link, { link = it; preview = ""; error = 0 }, Modifier.fillMaxWidth(),
                                enabled = !busy, singleLine = true, label = { Text(stringResource(R.string.collab_paste_link)) })
                            if (link.isNotBlank() && uri == null) Text(stringResource(R.string.collab_invalid_link))
                            if (preview.isEmpty()) {
                                Button({ runAction {
                                    preview = checkNotNull(YtMusicRepository.releaseHeader("VL" + list)
                                        .getOrThrow()?.title?.takeIf { it.isNotBlank() })
                                } }, wide, enabled = !busy && uri != null) { Text(stringResource(R.string.collab_preview)) }
                            } else {
                                Cover()
                                Text(preview, style = MaterialTheme.typography.titleLarge)
                                Text(stringResource(R.string.collab_join_account))
                                Button({ runAction {
                                    YtMusicRepository.editCollaboration(list,
                                        token = checkNotNull(uri?.getQueryParameter("jct"))).getOrThrow()
                                    joined(list, preview)
                                } }, wide, enabled = !busy) { Text(stringResource(R.string.collab_join)) }
                            }
                        }
                        Step.Invite -> {
                            if (qr) moe.susil.sonora.ui.components.QrCode(content = link) else Cover()
                            Text(name, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                            Text(stringResource(R.string.collab_invited))
                            Text(link.take(24) + "…" + link.takeLast(8), style = MaterialTheme.typography.bodySmall)
                            Text(stringResource(R.string.collab_invite_hint), textAlign = TextAlign.Center)
                            Button({
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
                                context.startActivity(Intent.createChooser(send, context.getString(R.string.collab_share)))
                            }, wide) { Text(stringResource(R.string.collab_share)) }
                            OutlinedButton({
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.collab_clipboard), link))
                            }, wide) { Text(stringResource(R.string.collab_copy)) }
                            TextButton({ qr = !qr }) { Text(if (qr) stringResource(R.string.collab_hide_qr) else stringResource(R.string.collab_show_qr)) }
                        }
                        Step.New, Step.Settings -> {
                            val new = step == Step.New
                            Text(if (new) stringResource(R.string.new_playlist) else stringResource(R.string.collab_settings), style = MaterialTheme.typography.headlineSmall)
                            if (new) {
                                Cover(true)
                                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
                                    enabled = !busy, label = { Text(stringResource(R.string.playlist_name)) })
                                OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(),
                                    enabled = !busy, label = { Text(stringResource(R.string.collab_description)) })
                                Toggle(stringResource(R.string.collab_allow), stringResource(R.string.collab_allow_hint), allow == true, !busy) { allow = it }
                                Toggle(stringResource(R.string.collab_voting), stringResource(R.string.collab_voting_hint), vote == 1, !busy) { vote = if (it) 1 else null }
                                Text(stringResource(R.string.collab_unlisted_hint))
                            } else {
                                Text(name, style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.collab_settings_hint))
                                @Composable fun choice(title: String, selected: Boolean, click: () -> Unit) {
                                    FilterChip(selected, click, { Text(title) }, enabled = !busy)
                                }
                                Text(stringResource(R.string.collab_contributions))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    choice(stringResource(R.string.collab_enable), allow == true) { allow = if (allow == true) null else true }
                                    choice(stringResource(R.string.collab_stop), allow == false) {
                                        allow = if (allow == false) null else false
                                        if (vote == 2) vote = null
                                    }
                                }
                                Text(stringResource(R.string.collab_voting))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for ((value, title) in listOf(3 to stringResource(R.string.off), 1 to stringResource(R.string.collab_everyone), 2 to stringResource(R.string.collab_collaborators))) {
                                        if (value != 2 || allow != false) choice(title, vote == value) {
                                            vote = if (vote == value) null else value
                                        }
                                    }
                                }
                                Text(stringResource(R.string.collab_visibility))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    choice(stringResource(R.string.collab_link_only), privacy == "UNLISTED") {
                                        privacy = if (privacy == "UNLISTED") null else "UNLISTED"
                                    }
                                    choice(stringResource(R.string.collab_anyone), privacy == "PUBLIC") {
                                        privacy = if (privacy == "PUBLIC") null else "PUBLIC"
                                    }
                                }
                            }
                            Toggle(stringResource(R.string.collab_auto), stringResource(R.string.collab_auto_hint),
                                auto, !busy) { auto = it }
                            Button({ save() }, wide, enabled = !busy && (!new || name.isNotBlank())) {
                                Text(when {
                                    new && allow == true -> stringResource(R.string.collab_create_invite)
                                    new -> stringResource(R.string.create_playlist)
                                    allow == true -> stringResource(R.string.collab_save_invite)
                                    else -> stringResource(R.string.done)
                                })
                            }
                        }
                        Step.Start -> Unit
                    }
                }
                if (busy) CircularProgressIndicator()
                if (error != 0) Text(stringResource(error), color = colors.error)
            }
        }
    }
}
