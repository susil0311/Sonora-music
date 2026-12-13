package moe.susil.sonora.ui.onboarding

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import moe.susil.sonora.R
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.listentogether.ListenTogether
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics

private const val NAME_LIMIT = 40
private val NameGrapheme = Regex("\\X")

internal fun normalizeOnboardingName(name: String): String? = name.trim().takeIf { it.isNotEmpty() }

internal fun onboardingNameToSave(name: String, skipped: Boolean): String? =
    if (skipped) null else normalizeOnboardingName(name)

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
    return appReduceMotion || systemAnimationsOff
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
    signedIn: Boolean,
    signInActive: Boolean,
    signInAccepted: Boolean,
    initialName: String,
    reduceMotion: Boolean,
    cue: OnboardingWelcomeCueController,
    onNameChosen: (String) -> Unit,
    onSignIn: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var muted by rememberSaveable { mutableStateOf(false) }
    var skipped by rememberSaveable { mutableStateOf(false) }
    var welcomed by rememberSaveable { mutableStateOf(false) }
    var connectRequested by rememberSaveable { mutableStateOf(false) }
    var completing by rememberSaveable { mutableStateOf(false) }
    var completionDispatched by rememberSaveable { mutableStateOf(false) }
    var entrancePlayed by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf(limitOnboardingName(initialName)) }
    var scrollTrack by rememberSaveable { mutableStateOf(welcomed) }
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val lifecycle by owner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val haptics = rememberHaptics()
    val finish by rememberUpdatedState(onFinish)
    val paperSound = remember { BoardingPaperSound() }
    val entrance = remember { Animatable(if (entrancePlayed || reduceMotion) 1f else 0f) }
    val tear = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val intro = remember { FirstTrackIntro(if (entrancePlayed || reduceMotion) 1f else 0f) }

    DisposableEffect(context, owner, muted) {
        if (!muted) paperSound.load(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) paperSound.stop()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            paperSound.release()
        }
    }
    LaunchedEffect(owner, cue, welcomed, muted) {
        if (!welcomed && !muted) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            cue.prepare(AppSettings.onboardingWelcomeCuePlayed.value)
        }
    }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            entrance.snapTo(1f)
            intro.finish()
        } else if (entrance.value < 1f) {
            coroutineScope {
                launch { intro.play() }
                entrance.animateTo(1f, tween(450, easing = LinearOutSlowInEasing))
            }
        }
        entrancePlayed = true
    }

    fun completePass() {
        if (completing) return
        val environment = readWelcomeCueEnvironment(context, false, false)
        val tearAudible = shouldPlayOnboardingWelcomeCue(environment.copy(
            otherMusicActive = environment.otherMusicActive && !cue.isPlaying,
        ))
        cue.fadeOutAndStop()
        if (lifecycle.isAtLeast(Lifecycle.State.RESUMED)) {
            if (!muted && tearAudible) paperSound.play()
            haptics.play(Haptic.Tap)
        }
        onboardingNameToSave(name, skipped)?.let(onNameChosen)
        completing = true
    }

    LaunchedEffect(signInActive, signInAccepted, connectRequested) {
        if (connectRequested && signInAccepted) completePass()
        else if (connectRequested && !signInActive) connectRequested = false
    }
    LaunchedEffect(completing, reduceMotion) {
        if (completing && !completionDispatched) {
            if (reduceMotion) tear.snapTo(1f)
            else tear.animateTo(1f, tween(500, easing = FastOutSlowInEasing))
            completionDispatched = true
            finish()
        }
    }

    LaunchedEffect(welcomed, reduceMotion) {
        if (!welcomed && intro.turn.value != 0f) {
            if (reduceMotion) intro.turn.snapTo(0f) else intro.turn.animateTo(0f, tween(300, easing = LinearOutSlowInEasing))
        }
    }
    LaunchedEffect(welcomed) {
        if (scrollTrack != welcomed) {
            scrollState.scrollTo(0)
            scrollTrack = welcomed
        }
    }
    val backToName: () -> Unit = {
        if (!completing && !connectRequested && !signInActive) {
            cue.stop()
            welcomed = false
        }
    }
    BackHandler(enabled = welcomed && !signInActive, onBack = backToName)

    fun startCue() {
        if (!muted && lifecycle.isAtLeast(Lifecycle.State.RESUMED)) {
            cue.startOnce(
                alreadyPlayed = { AppSettings.onboardingWelcomeCuePlayed.value },
                onMarkPlayed = AppSettings::setOnboardingWelcomeCuePlayed,
            )
        }
    }

    fun advance(skip: Boolean) {
        if (welcomed || completing) return
        skipped = skip || normalizeOnboardingName(name) == null
        startCue()
        haptics.play(Haptic.Tap)
        focus.clearFocus()
        if (!reduceMotion) scope.launch { intro.turn.animateTo(25f, tween(280, easing = LinearOutSlowInEasing)) }
        welcomed = true
    }

    OnboardingAuroraBackground(
        running = !reduceMotion && !completing && !signInActive && lifecycle.isAtLeast(Lifecycle.State.RESUMED),
        reduceMotion = reduceMotion,
        modifier = modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { focus.clearFocus() } },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            val maxScreenHeight = (maxHeight - 52.dp).coerceAtLeast(0.dp)
            val gutter = if (maxWidth < 360.dp) 16.dp else 24.dp
            Column(
                Modifier.fillMaxSize().padding(top = 52.dp).verticalScroll(scrollState).heightIn(min = maxScreenHeight)
                    .padding(start = gutter, end = gutter, top = 8.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(15.dp, Alignment.CenterVertically),
            ) {
                Column(
                    Modifier.widthIn(max = 440.dp).fillMaxWidth().graphicsLayer {
                        val introProgress = entrance.value
                        val exit = ((tear.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
                        alpha = introProgress * (1f - exit * 0.5f)
                        translationY = 26.dp.toPx() * (1f - introProgress)
                        scaleX = (0.97f + introProgress * 0.03f) * (1f - 0.03f * exit)
                        scaleY = scaleX
                    },
                ) {
                    FirstTrackTicket(
                        welcomed = welcomed,
                        name = name,
                        skipName = welcomed && skipped,
                        signedIn = signedIn,
                        connecting = connectRequested || signInActive,
                        interactive = !completing,
                        reduceMotion = reduceMotion,
                        intro = intro,
                        tearProgress = { tear.value },
                        onNameChange = { if (!welcomed) name = limitOnboardingName(it) },
                        onClaim = { advance(false) },
                        onSkip = { advance(true) },
                        onConnect = connect@{
                            if (connectRequested || signInActive || completing) return@connect
                            connectRequested = true
                            cue.fadeOutAndStop()
                            onSignIn()
                        },
                        onComplete = { if (!connectRequested && !signInActive) completePass() },
                    )
                }
            }
            PassProgress(welcomed, reduceMotion, Modifier.align(Alignment.TopCenter).padding(top = 25.dp)
                .graphicsLayer { alpha = 1f - tear.value })
            IconButton(
                enabled = !completing && !signInActive,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 8.dp, top = 4.dp),
                onClick = {
                    muted = !muted
                    if (muted) {
                        cue.stop()
                        paperSound.stop()
                    } else if (welcomed) startCue()
                },
            ) {
                Icon(
                    painterResource(if (muted) R.drawable.pass_muted else R.drawable.pass_sound),
                    stringResource(if (muted) R.string.pass_sound_off else R.string.pass_sound_on),
                    tint = OnboardingColors.Paper,
                )
            }
            OnboardingBackButton(
                visible = welcomed,
                enabled = !completing && !connectRequested && !signInActive,
                reduceMotion = reduceMotion,
                onClick = {
                    haptics.play(Haptic.Tap)
                    backToName()
                },
                modifier = Modifier.align(Alignment.TopStart).padding(start = (gutter - 8.dp).coerceAtLeast(8.dp), top = 4.dp),
            )
        }
    }
}
