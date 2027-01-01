
package com.mochyy.mochymusic.ui.screens.social

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.SimulateForkKey
import com.mochyy.mochymusic.di.SocialsEntryPoint
import com.mochyy.mochymusic.social.PeopleKind
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.social.SocialProblem
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.screens.profile.ProfileMorphState
import com.mochyy.mochymusic.ui.screens.profile.reveal
import com.mochyy.mochymusic.ui.screens.together.showRoomSheet
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.SocialsViewModel
import dagger.hilt.android.EntryPointAccessors

object SocialRoutes {
    const val Socials = "socials"
    const val Profile = "social_profile/{handle}"
    const val Edit = "social_profile_edit"
    const val People = "social_people/{handle}/{list}"
    val PrivacyUrl get() = com.mochyy.mochymusic.social.SocialServer.origin + "/privacy.html"
    const val OfficialReleasesUrl = "https://github.com/realidkroo/Mochy-Music/releases"

    fun profile(handle: String) = "social_profile/${Uri.encode(handle)}"

    fun people(handle: String, kind: PeopleKind) = "social_people/${Uri.encode(handle)}/${kind.wire}"
}

@Composable
fun SocialsScreen(
    navController: NavController,
    onListenTogether: ((local: Boolean) -> Unit)? = null,
    viewModel: SocialsViewModel = hiltViewModel(),
) = SocialsContent(
    navController = navController,
    onListenTogether = onListenTogether,
    onClose = null,
    morphState = null,
    viewModel = viewModel,
)

@Composable
internal fun SocialsContent(
    navController: NavController,
    onListenTogether: ((local: Boolean) -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    morphState: ProfileMorphState? = null,
    viewModel: SocialsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val account by viewModel.account.collectAsState()
    val (simulateFork) = rememberPreference(SimulateForkKey, false)
    val socialConfigured = com.mochyy.mochymusic.social.SocialServer.enabled
    val blocked = !socialConfigured || simulateFork || (account as? SocialAccount.Failed)?.problem == SocialProblem.Unofficial
    Crossfade(targetState = !blocked && account is SocialAccount.SignedIn, animationSpec = tween(260), label = "socials") { signedIn ->
        if (signedIn) {
            SocialProfileContent(
                navController = navController,
                onListenTogether = onListenTogether,
                onClose = onClose,
                morphState = morphState,
            )
        } else {
            SocialsLanding(account, blocked, navController, viewModel, onListenTogether, onClose, morphState)
        }
    }
}

@Composable
private fun SocialsLanding(
    account: SocialAccount,
    blocked: Boolean,
    navController: NavController,
    viewModel: SocialsViewModel,
    onListenTogether: ((Boolean) -> Unit)?,
    onClose: (() -> Unit)?,
    morphState: ProfileMorphState?,
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val activeRoom by remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java).together()
    }.room.collectAsState()
    val problem = (account as? SocialAccount.Failed)?.problem
    LaunchedEffect(problem, blocked) {
        if (problem != null && !(blocked && problem == SocialProblem.Unofficial)) {
            TopToaster.error(if (problem == SocialProblem.InvalidCode) "Check your recovery code and server." else context.getString(problemText(problem)))
        }
    }
    val top = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val backAction: () -> Unit = onClose ?: { navController.navigateUp() }
    SocialPage(dots = false, transparent = morphState != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 100.dp)
                    .padding(start = 16.dp, end = 16.dp, top = top + 14.dp),
            ) {
                Box(morphState?.let { Modifier.reveal(it, row = 0) } ?: Modifier) {
                    LabBackButton(onBack = backAction)
                }
                Spacer(Modifier.height(30.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = morphState?.let { Modifier.reveal(it, row = 1) } ?: Modifier,
                ) {
                    SocialText(stringResource(R.string.socials_title), 34.sp, weight = FontWeight.Bold, tracking = -0.04f, modifier = Modifier.weight(1f))
                    if (!blocked) SocialPill(
                    text = stringResource(R.string.socials_privacy),
                        icon = null,
                        onClick = { openLink(context, SocialRoutes.PrivacyUrl) },
                    )
                }
                Spacer(Modifier.height(22.dp))
                if (blocked) {
                    SocialText("Online profiles need a configured Sonora server. Rooms work without a profile.", 15.sp)
                } else {
                    Column(morphState?.let { Modifier.reveal(it, row = 2) } ?: Modifier) {
                        ProfileAccess(account is SocialAccount.Connecting, viewModel::signIn)
                    }
                }
                val liveRoom = activeRoom
                if (liveRoom != null || onListenTogether != null) {
                    Spacer(Modifier.height(16.dp))
                    Column(morphState?.let { Modifier.reveal(it, row = 3) } ?: Modifier) {
                        if (liveRoom != null) {
                            ActiveRoomCard(room = liveRoom, myAvatarFallback = null, onClick = { menuState.showRoomSheet(navController) })
                        } else if (onListenTogether != null) {
                            SocialText(stringResource(R.string.socials_or_listen), 12.sp, modifier = Modifier.padding(bottom = 8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SocialTile(R.drawable.connect_people, stringResource(R.string.socials_third_party), { onListenTogether(false) }, Modifier.weight(1f), height = 70.dp)
                                SocialTile(R.drawable.connect_people, stringResource(R.string.socials_local), { onListenTogether(true) }, Modifier.weight(1f), height = 70.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileAccess(busy: Boolean, submit: (String, String?) -> Unit) {
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var entered by remember { mutableStateOf("") }
    val generated = remember {
        val bytes = ByteArray(24)
        java.security.SecureRandom().nextBytes(bytes)
        bytes.joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    }
    SocialText("Profiles on " + com.mochyy.mochymusic.BuildConfig.SONORA_SERVER_HOST +
        " let you follow friends and share playlists. Rooms work without a profile.", 14.sp)
    Spacer(Modifier.height(12.dp))
    if (creating) {
        OutlinedTextField(name, { name = it.take(32) }, singleLine = true, enabled = !busy,
            label = { Text("Display name") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        SocialText("Save this code privately before continuing. Anyone with it can access your profile. It cannot be reset.", 14.sp)
        SelectionContainer {
            Text(generated, modifier = Modifier.padding(vertical = 12.dp),
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
        }
    } else {
        OutlinedTextField(entered, { entered = it.trim().lowercase() }, singleLine = true, enabled = !busy,
            visualTransformation = PasswordVisualTransformation(), label = { Text("Private recovery code") },
            modifier = Modifier.fillMaxWidth())
    }
    Button(
        enabled = !busy && (if (creating) name.isNotBlank() else entered.matches(Regex("[0-9a-f]{48}"))),
        onClick = { if (creating) submit(generated, name.trim()) else submit(entered, null) },
    ) {
        Text(if (busy) "Connecting…" else if (creating) "I saved my code • Create profile" else "Sign in")
    }
    TextButton(enabled = !busy, onClick = { creating = !creating }) {
        Text(if (creating) "Use an existing code" else "Create a new profile")
    }
}

internal fun problemText(problem: SocialProblem): Int = when (problem) {
    SocialProblem.Offline -> R.string.socials_offline
    SocialProblem.InvalidCode -> R.string.socials_server_failed
    SocialProblem.Server -> R.string.socials_server_failed
    SocialProblem.Unofficial -> R.string.socials_unofficial
}

internal fun openLink(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
