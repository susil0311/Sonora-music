package moe.susil.sonora.ui.screens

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
    Surface(onClick = { open(false) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(SonoraIcons.Share, null)
            Column(Modifier.weight(1f)) {
                Text("Make it collaborative", style = MaterialTheme.typography.titleMedium)
                Text("Invites and playlist settings", style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = { open(true) }) { Text("Invite") }
            IconButton(onClick = { open(false) }) {
                Text("•••", modifier = Modifier.semantics { contentDescription = "Playlist settings" })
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
    var error by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf("") }
    var qr by remember { mutableStateOf(false) }
    val uri = remember(link) { inviteUri(link) }
    val list = uri?.getQueryParameter("list").orEmpty()
    val colors = MaterialTheme.colorScheme
    val wide = Modifier.fillMaxWidth().heightIn(min = 52.dp)

    fun runAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = ""
        scope.launch {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                error = when {
                    step == Step.Join -> "Check the invite and your account. You may already be a member."
                    id.isEmpty() -> "Couldn’t create the playlist. Check your connection and try again."
                    else -> "Couldn’t finish updating this playlist. Check access and try again."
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
                    Text("Make a playlist together", style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center)
                    Text("Share a link and let friends add songs from Sonora. See who picked each track when credits are available.",
                        textAlign = TextAlign.Center)
                    if (!signedIn) {
                        Text("Sign in with your YouTube account to create or join a playlist.", textAlign = TextAlign.Center)
                        Button(signIn, wide) { Text("Sign in") }
                    } else {
                        Button({ link = ""; preview = ""; step = Step.New }, wide) { Text("New collaborative playlist") }
                        OutlinedButton({ step = Step.Join }, wide) { Text("Join with a link") }
                    }
                } else {
                    if (id.isEmpty()) {
                        TextButton({ step = Step.Start; error = "" }, Modifier.align(Alignment.Start), enabled = !busy) {
                            Text("‹  Back")
                        }
                    }
                    when (step) {
                        Step.Join -> {
                            Text("Join a playlist", style = MaterialTheme.typography.headlineSmall)
                            OutlinedTextField(link, { link = it; preview = ""; error = "" }, Modifier.fillMaxWidth(),
                                enabled = !busy, singleLine = true, label = { Text("Paste an invite link") })
                            if (link.isNotBlank() && uri == null) Text("Use a playlist invite with a join token.")
                            if (preview.isEmpty()) {
                                Button({ runAction {
                                    preview = checkNotNull(YtMusicRepository.releaseHeader("VL" + list)
                                        .getOrThrow()?.title?.takeIf { it.isNotBlank() })
                                } }, wide, enabled = !busy && uri != null) { Text("Preview playlist") }
                            } else {
                                Cover()
                                Text(preview, style = MaterialTheme.typography.titleLarge)
                                Text("You’ll join with your current YouTube account.")
                                Button({ runAction {
                                    YtMusicRepository.editCollaboration(list,
                                        token = checkNotNull(uri?.getQueryParameter("jct"))).getOrThrow()
                                    joined(list, preview)
                                } }, wide, enabled = !busy) { Text("Join playlist") }
                            }
                        }
                        Step.Invite -> {
                            if (qr) moe.susil.sonora.ui.components.QrCode(content = link) else Cover()
                            Text(name, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                            Text("You’re invited to add songs")
                            Text(link.take(24) + "…" + link.takeLast(8), style = MaterialTheme.typography.bodySmall)
                            Text("Anyone with this link can join using their YouTube account.", textAlign = TextAlign.Center)
                            Button({
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
                                context.startActivity(Intent.createChooser(send, "Share invite"))
                            }, wide) { Text("Share invite") }
                            OutlinedButton({
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Playlist invite", link))
                            }, wide) { Text("Copy link") }
                            TextButton({ qr = !qr }) { Text(if (qr) "Hide QR code" else "Show QR code") }
                        }
                        Step.New, Step.Settings -> {
                            val new = step == Step.New
                            Text(if (new) "New playlist" else "Playlist settings", style = MaterialTheme.typography.headlineSmall)
                            if (new) {
                                Cover(true)
                                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
                                    enabled = !busy, label = { Text("Playlist name") })
                                OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(),
                                    enabled = !busy, label = { Text("Description (optional)") })
                                Toggle("Let people add songs", "Anyone with the invite can join.", allow == true, !busy) { allow = it }
                                Toggle("Voting", "Everyone can vote songs up or down.", vote == 1, !busy) { vote = if (it) 1 else null }
                                Text("Unlisted on YouTube. Anyone with the link can view it.")
                            } else {
                                Text(name, style = MaterialTheme.typography.titleMedium)
                                Text("Only selected changes will be applied. Private playlists need link access before inviting friends.")
                                @Composable fun choice(title: String, selected: Boolean, click: () -> Unit) {
                                    FilterChip(selected, click, { Text(title) }, enabled = !busy)
                                }
                                Text("Contributions")
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    choice("Enable and invite", allow == true) { allow = if (allow == true) null else true }
                                    choice("Stop additions", allow == false) {
                                        allow = if (allow == false) null else false
                                        if (vote == 2) vote = null
                                    }
                                }
                                Text("Voting")
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for ((value, title) in listOf(3 to "Off", 1 to "Everyone", 2 to "Collaborators")) {
                                        if (value != 2 || allow != false) choice(title, vote == value) {
                                            vote = if (vote == value) null else value
                                        }
                                    }
                                }
                                Text("Who can find it")
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    choice("People with the link", privacy == "UNLISTED") {
                                        privacy = if (privacy == "UNLISTED") null else "UNLISTED"
                                    }
                                    choice("Anyone", privacy == "PUBLIC") {
                                        privacy = if (privacy == "PUBLIC") null else "PUBLIC"
                                    }
                                }
                            }
                            Toggle("Add what I play", "After 30 seconds, add each song once. Replaces any other auto-add playlist.",
                                auto, !busy) { auto = it }
                            Button({ save() }, wide, enabled = !busy && (!new || name.isNotBlank())) {
                                Text(when {
                                    new && allow == true -> "Create and invite"
                                    new -> "Create playlist"
                                    allow == true -> "Save and invite"
                                    else -> "Done"
                                })
                            }
                        }
                        Step.Start -> Unit
                    }
                }
                if (busy) CircularProgressIndicator()
                if (error.isNotEmpty()) Text(error, color = colors.error)
            }
        }
    }
}
