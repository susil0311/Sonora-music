package moe.susil.sonora.ui.onboarding

import android.provider.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.listentogether.ListenTogether

private const val NAME_LIMIT = 40
private val NameGrapheme = Regex("\\X")

internal fun normalizeOnboardingName(name: String): String? = name.trim().takeIf { it.isNotEmpty() }

internal fun limitOnboardingName(name: String): String {
    val last = NameGrapheme.findAll(name).take(NAME_LIMIT)
        .takeWhile { it.range.last < ListenTogether.MAX_NICKNAME_LENGTH }
        .lastOrNull()
    return if (last == null) "" else name.substring(0, last.range.last + 1)
}

@Composable
internal fun rememberOnboardingReduceMotion(): Boolean {
    val appReduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    fun disabled() = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
    var systemAnimationsOff by remember(context) { mutableStateOf(disabled()) }
    DisposableEffect(owner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) systemAnimationsOff = disabled()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val lightweight by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    return appReduceMotion || lightweight || systemAnimationsOff
}

/** Keeps the cue alive through the onboarding exit so it can finish fading. */
@Composable
internal fun rememberOnboardingWelcomeCueController(): OnboardingWelcomeCueController {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val cue = remember(context, scope) { OnboardingWelcomeCueController(context, scope) }
    LaunchedEffect(owner, cue) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                awaitCancellation()
            } finally {
                cue.stop()
            }
        }
    }
    DisposableEffect(cue) { onDispose { cue.stop() } }
    return cue
}

@Composable
internal fun OnboardingScreen(
    onImportPlaylist: () -> Unit,
    signedIn: Boolean,
    signInActive: Boolean,
    signInAccepted: Boolean,
    initialName: String,
    reduceMotion: Boolean,
    cue: OnboardingWelcomeCueController,
    onNameChosen: (String) -> Unit,
    onSignIn: () -> Unit,
    homeLogoBounds: () -> Rect?,
    onFinish: (Boolean) -> Unit,
    welcomeSong: moe.susil.sonora.data.model.Song? = null,
    modifier: Modifier = Modifier,
    account: moe.susil.sonora.data.model.Account? = null,
) {
    SoundprintOnboarding(
        signedIn, signInActive, signInAccepted, initialName, reduceMotion, cue,
        onNameChosen, onSignIn, homeLogoBounds, onFinish, modifier, welcomeSong, onImportPlaylist, account,
    )
}
