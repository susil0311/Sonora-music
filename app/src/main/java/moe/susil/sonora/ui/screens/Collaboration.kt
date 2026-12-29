package moe.susil.sonora.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.susil.sonora.ui.icons.SonoraIcons
import moe.susil.sonora.playback.PlaylistCapture

@Composable
internal fun CollaborationCard(open: () -> Unit) {
    Surface(onClick = open, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(SonoraIcons.Share, null)
            Column(Modifier.weight(1f)) {
                Text("Collaborate", style = MaterialTheme.typography.titleMedium)
                Text("Manage in YouTube Music", style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = open) { Text("Invite") }
        }
    }
}

internal fun inviteUri(input: String, expected: String = ""): Uri? = runCatching {
    val raw = input.trim()
    require(raw.length in 1..4096 && raw.none { it.isWhitespace() || it == '\\' })
    val u = Uri.parse(raw)
    require(u.scheme == "https" && u.encodedAuthority in setOf(
        "music.youtube.com", "www.youtube.com", "youtube.com", "m.youtube.com"))
    require(u.encodedPath == "/playlist" && u.fragment == null)
    val id = u.getQueryParameters("list").single()
    require(id.matches(Regex("PL[A-Za-z0-9_-]{8,100}")) && (expected.isEmpty() || expected == id))
    require(u.getQueryParameters("jct").single().isNotBlank())
    u
}.getOrNull()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CollaborationSheet(initialId: String, initialTitle: String,
    create: suspend (String, String, Boolean) -> String?, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var id by rememberSaveable { mutableStateOf(initialId.removePrefix("VL")) }
    var name by rememberSaveable { mutableStateOf(initialTitle) }
    var description by rememberSaveable { mutableStateOf("") }
    var publicList by rememberSaveable { mutableStateOf(false) }
    var step by rememberSaveable { mutableStateOf(if (id.isEmpty()) "start" else "manage") }
    var link by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun open(uri: Uri) {
        val view = Intent(Intent.ACTION_VIEW, uri)
        runCatching { context.startActivity(Intent(view).setPackage("com.google.android.apps.youtube.music")) }
            .recoverCatching { context.startActivity(Intent.createChooser(view, "Open YouTube Music")) }.onFailure { error = "Open YouTube Music to continue." }
    }
    ModalBottomSheet(onDismissRequest = { if (!busy) close() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(when (step) {
                "start" -> "Make a playlist together"
                "create" -> "New YouTube playlist"
                "join" -> "Join with a link"
                else -> name
            }, style = MaterialTheme.typography.headlineMedium)
            when (step) {
                "start" -> {
                    Text("Invite friends to add songs using their own YouTube accounts. Everyone edits the same playlist.")
                    Button({ step = "create" }, Modifier.fillMaxWidth()) { Text("New playlist") }
                    OutlinedButton({ step = "join" }, Modifier.fillMaxWidth()) { Text("Join with a link") }
                }
                "create" -> {
                    OutlinedTextField(name, { name = it.take(100) }, Modifier.fillMaxWidth(),
                        enabled = !busy, label = { Text("Playlist name") }, singleLine = true)
                    OutlinedTextField(description, { description = it.take(1000) }, Modifier.fillMaxWidth(),
                        enabled = !busy, label = { Text("Description (optional)") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (publicList) "Public · anyone can find it" else "Unlisted · anyone with the link can listen",
                            Modifier.weight(1f))
                        Switch(publicList, { publicList = it }, enabled = !busy)
                    }
                    Text("After creation, turn on collaboration in YouTube Music.")
                    Button({
                        busy = true
                        scope.launch {
                            try {
                                val result = create(name, description, publicList)
                                if (result == null) error = "Couldn’t confirm creation. Check your library before retrying."
                                else { id = result; error = ""; step = "manage" }
                            } finally { busy = false }
                        }
                    }, Modifier.fillMaxWidth(), enabled = !busy && name.isNotBlank()) {
                        Text(if (busy) "Creating…" else "Create and continue")
                    }
                }
                else -> {
                    val join = step == "join"
                    if (!join) {
                        Text("Use the same account in YouTube Music. Choose Edit → Collaborate and copy the invitation. Manage access, visibility and voting there where available.")
                        Button({ open(Uri.parse("https://music.youtube.com/playlist?list=" + Uri.encode(id))) },
                            Modifier.fillMaxWidth()) { Text("Open in YouTube Music") }
                        val capture = remember(id) { PlaylistCapture(context.applicationContext) }
                        var enabled by remember(id) { mutableStateOf(capture.target() == id) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Add what I play", Modifier.weight(1f))
                            Switch(enabled, {
                                enabled = capture.choose(if (it) id else "")
                                if (it && !enabled) error = "Sign in to use automatic additions."
                            })
                        }
                        Text("After 30 seconds, eligible songs appear here for everyone with access. Only one playlist at a time.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    val invite = remember(link,id) { inviteUri(link,id) }
                    OutlinedTextField(link, { link = it.take(4096) }, Modifier.fillMaxWidth(),
                        label = { Text("YouTube collaborator invite") }, maxLines = 3)
                    if (link.isNotBlank() && invite == null) Text("Use the full playlist invite with a jct token. A listening link won’t work.")
                    if (join) {
                        Button({ invite?.let { open(it) } }, Modifier.fillMaxWidth(), enabled = invite != null) {
                            Text("Continue to YouTube to join")
                        }
                    } else if (invite != null) {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text(name, style = MaterialTheme.typography.titleLarge)
                                Text("You’re invited to add songs · YouTube Music")
                            }
                        }
                        Button({
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, "Add songs to " + name + "\n" + invite)
                            runCatching { context.startActivity(Intent.createChooser(send, "Share invite")) }
                                .onFailure { error = "Couldn’t open sharing." }
                        }, Modifier.fillMaxWidth()) { Text("Share invite") }
                        OutlinedButton({
                            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                                ClipData.newPlainText("Playlist invitation", invite.toString()))
                        }, Modifier.fillMaxWidth()) { Text("Copy link") }
                    }
                }
            }
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            TextButton({
                if (step == "join" || step == "create") { step = "start"; error = ""; link = "" }
                else close()
            }, enabled = !busy) { Text(if (step == "join" || step == "create") "Back" else "Done") }
            Spacer(Modifier.height(16.dp))
        }
    }
}
