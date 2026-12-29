package moe.susil.sonora.ui.onboarding

import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.animation.core.spring
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import moe.susil.sonora.ui.soundprint.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.theme.DesignStyle
import moe.susil.sonora.data.MusicTastePreferences
import moe.susil.sonora.data.MusicTaste
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import moe.susil.sonora.R
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.settings.ThemeMode
import moe.susil.sonora.sharedui.resources.Res
import moe.susil.sonora.sharedui.resources.ic_sonora_logo
import org.jetbrains.compose.resources.painterResource as sharedPainter
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import androidx.compose.foundation.selection.toggleable
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun editorialHeading(size: Int, lineHeight: Int, weight: FontWeight) =
    when {
        LocalDesignTokens.current.isBrutalist -> MaterialTheme.typography.headlineLarge.copy(
            fontSize = size.sp, lineHeight = lineHeight.sp, fontWeight = FontWeight.Bold,
        )
        LocalDesignTokens.current.isMaterialYou -> MaterialTheme.typography.headlineLarge.copy(
            fontSize = size.sp, lineHeight = lineHeight.sp, fontWeight = weight,
        )
        else -> OnboardingType.display(size, lineHeight, weight = weight)
    }.copy(
        letterSpacing = (if (size >= 30) -0.55f else -0.25f).sp,
        lineBreak = androidx.compose.ui.text.style.LineBreak.Heading,
    )

internal enum class SoundprintPage { WELCOME, NAME, LANGUAGES, ARTISTS, SIGN_IN, READY }

internal fun SoundprintPage.canStartWelcomeCue(muted: Boolean, completing: Boolean) =
    this == SoundprintPage.READY && !muted && !completing

internal fun SoundprintPage.previous(signedIn: Boolean = false) =
    if (this == SoundprintPage.READY && signedIn) SoundprintPage.ARTISTS
    else SoundprintPage.entries[(ordinal - 1).coerceAtLeast(0)]

internal fun SoundprintPage.progress(signedIn: Boolean = false): Float {
    val count = SoundprintPage.entries.size - if (signedIn) 1 else 0
    return onboardingStepProgress(ordinal.coerceAtMost(count - 1), count)
}

internal const val TERMS_URL = "https://sonora-music-production.up.railway.app/terms"
internal const val PRIVACY_URL = "https://sonora-music-production.up.railway.app/privacy"

/** A visual identity, not a recording, audio fingerprint, or biometric identifier. */
internal fun soundprintSamples(name: String): List<Float> {
    val seed = name.trim().hashCode()
    val random = Random(seed)
    return List(49) { index ->
        val envelope = (sin(index / 48.0 * PI).toFloat() * 0.76f + 0.24f)
        (0.14f + random.nextFloat() * 0.86f) * envelope
    }
}

/** Interpolate each bar without altering the deterministic signature for a name. */
internal fun soundprintInterpolatedLevel(from: Float, to: Float, fraction: Float): Float {
    if (fraction <= 0f) return from
    if (fraction >= 1f) return to
    return from + (to - from) * fraction
}

@Composable
internal fun SoundprintOnboarding(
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
    modifier: Modifier = Modifier,
    onImportPlaylist: () -> Unit = {},
    account: moe.susil.sonora.data.model.Account? = null,
) {
    val base = MaterialTheme.typography
    val type = remember(base) {
        base.copy(
            bodyLarge = OnboardingType.ui(16, lineHeight = 24),
            bodyMedium = OnboardingType.ui(15, lineHeight = 22),
            bodySmall = OnboardingType.ui(13, lineHeight = 18),
            titleMedium = OnboardingType.ui(16, FontWeight.SemiBold, 22),
            titleSmall = OnboardingType.ui(14, FontWeight.SemiBold, 20),
            labelLarge = OnboardingType.ui(14, FontWeight.SemiBold, 20),
            labelMedium = OnboardingType.ui(12, FontWeight.SemiBold, 17),
            labelSmall = OnboardingType.ui(11, FontWeight.Medium, 16),
        )
    }
    MaterialTheme(typography = type, colorScheme = darkColorScheme(
        background = Color(0xff10060c), onBackground = Color.White,
        surface = Color(0xff2e1420), onSurface = Color.White,
        surfaceVariant = Color(0xff492330), onSurfaceVariant = Color(0xffefdae2),
        primary = Color(0xffffc3d4), onPrimary = Color(0xff490e20),
        primaryContainer = Color(0xff72223a), onPrimaryContainer = Color.White
    )) {
        SetupFlow(signedIn, signInActive, signInAccepted, initialName, reduceMotion, cue,
            onNameChosen, onSignIn, homeLogoBounds, onFinish, modifier, onImportPlaylist, account)
    }
}

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
private fun SetupFlow(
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
    modifier: Modifier = Modifier,
    onImportPlaylist: () -> Unit = {},
    account: moe.susil.sonora.data.model.Account? = null,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val lifecycle by owner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()

    val colors = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    val finish by rememberUpdatedState(onFinish)

    var page by rememberSaveable { mutableStateOf(SoundprintPage.WELCOME) }
    var name by rememberSaveable { mutableStateOf(limitOnboardingName(initialName)) }

    var muted by rememberSaveable { mutableStateOf(false) }
    var skippedSignIn by rememberSaveable { mutableStateOf(false) }
    val skipSignIn = signedIn || skippedSignIn
    var connecting by rememberSaveable { mutableStateOf(false) }
    var completing by rememberSaveable { mutableStateOf(false) }
    var continueAfterFinish by rememberSaveable { mutableStateOf(false) }
    val chosen = normalizeOnboardingName(name)
    val handoff = remember { Animatable(0f) }
    var origin by remember { mutableStateOf(Rect.Zero) }
    var logoBounds by remember { mutableStateOf<Rect?>(null) }
    var handoffStart by remember { mutableStateOf<Rect?>(null) }
    val cueStartedAt by cue.startedAt.collectAsStateWithLifecycle()
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val musicTaste by MusicTastePreferences.state.collectAsStateWithLifecycle()
    val pageState = rememberSaveableStateHolder()
    val portrait = rememberSetupPortrait()
    val cardFinish = rememberSaveable { mutableStateOf(colors.background.luminance() > .5f) }
    val suggestBlur = rememberBlurAdvice(page == SoundprintPage.WELCOME && !reduceMotion &&
        lifecycle.isAtLeast(Lifecycle.State.RESUMED) && !LocalDesignTokens.current.disableBlur)
    val brutalist = LocalDesignTokens.current.isBrutalist
    val still = reduceMotion || lightweightMotion
    var revealAction by remember(page, still) { mutableStateOf(still || page != SoundprintPage.READY) }
    val forward = if (androidx.compose.ui.platform.LocalLayoutDirection.current ==
        androidx.compose.ui.unit.LayoutDirection.Rtl) -1 else 1

    // The position lives in the controller, so never restore a resume request without it.
    var resumeCue by remember(cue) { mutableStateOf(false) }

    fun pauseReveal() {
        if (cue.playbackSnapshot() != null) resumeCue = true
        cue.mute()
    }

    LaunchedEffect(page, muted, completing, owner, cue) {
        if (completing || muted) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            when {
                page.canStartWelcomeCue(muted, completing) && chosen != null -> {
                    if (resumeCue) {
                        resumeCue = false
                        cue.replay(AppSettings::setOnboardingWelcomeCuePlayed)
                    } else {
                        cue.startOnce(
                            alreadyPlayed = { AppSettings.onboardingWelcomeCuePlayed.value },
                            onMarkPlayed = AppSettings::setOnboardingWelcomeCuePlayed,
                        )
                    }
                }
                // Prepare during personalisation. Only the final reveal can start playback.
                !resumeCue && (page == SoundprintPage.NAME || page == SoundprintPage.ARTISTS) ->
                    cue.prepare(AppSettings.onboardingWelcomeCuePlayed.value)
                else -> Unit
            }
        }
    }

    fun back() {
        if (completing || connecting || signInActive) return
        focus.clearFocus()
        haptics.play(Haptic.Tap)
        if (page == SoundprintPage.READY) pauseReveal()
        if (page == SoundprintPage.NAME) cue.stop()
        page = page.previous(skipSignIn)
    }

    fun complete(continueCue: Boolean = false) {
        if (completing || chosen == null) return
        // Keep already-started welcome audio at its current position on the listening exit.
        continueAfterFinish = continueCue && !muted && cue.hasPlaybackToContinue
        if (!continueAfterFinish) cue.fadeOutAndStop()
        // Freeze the source before the welcome content begins moving.
        handoffStart = logoBounds
        onNameChosen(chosen)
        haptics.play(Haptic.Tap)
        completing = true
    }

    LaunchedEffect(connecting, signInAccepted, signInActive) {
        if (connecting && signInAccepted) {
            connecting = false
            if (page == SoundprintPage.SIGN_IN) {
                page = SoundprintPage.READY
            }
        } else if (connecting && !signInActive) connecting = false
    }
    LaunchedEffect(completing, still) {
        if (completing) {
            if (normalizeOnboardingName(name) == null) {
                cue.stop()
                completing = false
                page = SoundprintPage.NAME
                return@LaunchedEffect
            }
            if (still) handoff.snapTo(1f)
            else handoff.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
            finish(continueAfterFinish)
        }
    }

    BackHandler(enabled = page != SoundprintPage.WELCOME && !signInActive, onBack = ::back)

    fun next() {
        if (completing || connecting || signInActive) return
        when (page) {
            SoundprintPage.WELCOME -> {
                haptics.play(Haptic.Tap)
                page = SoundprintPage.NAME
            }
            SoundprintPage.NAME -> {
                if (chosen == null) return
                focus.clearFocus()
                haptics.play(Haptic.Tap)
                page = SoundprintPage.LANGUAGES
            }
            SoundprintPage.LANGUAGES -> {
                if (chosen == null) return
                focus.clearFocus()
                haptics.play(Haptic.Tap)
                page = SoundprintPage.ARTISTS
            }
            SoundprintPage.ARTISTS -> {
                if (chosen == null) return
                focus.clearFocus()
                haptics.play(Haptic.Tap)
                page = if (skipSignIn) SoundprintPage.READY else SoundprintPage.SIGN_IN
            }
            SoundprintPage.SIGN_IN -> {
                if (!signedIn) {
                    connecting = true
                    cue.fadeOutAndStop()
                    onSignIn()
                    return
                }
                page = SoundprintPage.READY
            }

            SoundprintPage.READY -> complete(continueCue = true)
        }
    }

    val brandPainter = sharedPainter(Res.drawable.ic_sonora_logo)
    val target = if (completing) homeLogoBounds() else null
    Box(modifier.fillMaxSize().onGloballyPositioned { origin = it.boundsInRoot() }) {
        // Keep the animated gradient alive between the introduction and the form.
        Box(Modifier.matchParentSize().graphicsLayer { alpha = 1f - handoff.value }
            .setupSky(still, page == SoundprintPage.READY))
        if (page == SoundprintPage.WELCOME) {
            pageState.SaveableStateProvider("ready-intro") {
                ReadyIntro(Modifier, still, ::next)
            }
            return@Box
        }
        val entrance = remember { Animatable(if (!still && page == SoundprintPage.NAME) 0f else 1f) }
        LaunchedEffect(still) {
            if (still) entrance.snapTo(1f)
            else if (entrance.value < 1f) entrance.animateTo(1f, tween(300))
        }
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val progress = handoff.value
                alpha = (1f - progress) * entrance.value
                translationY = if (still) 0f else (1f - entrance.value - progress) * 8.dp.toPx()
            }
                .safeDrawingPadding().imePadding(),
        ) {
            CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
                Column(
                    Modifier.align(Alignment.Center).widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (page != SoundprintPage.WELCOME) {
                            IconButton(onClick = ::back, enabled = !completing && !connecting && !signInActive) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
                            }
                        } else Spacer(Modifier.width(48.dp))
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center) {
                            Image(brandPainter, null,
                                Modifier.size(28.dp).onGloballyPositioned { logoBounds = it.boundsInRoot() }
                                    .graphicsLayer { alpha = if (completing && !still && target?.isEmpty == false) 0f else 1f },
                                colorFilter = ColorFilter.tint(colors.onBackground))
                            Spacer(Modifier.width(7.dp))
                            Text(stringResource(R.string.pass_wordmark),
                                style = editorialHeading(23, 28, weight = FontWeight.SemiBold),
                                color = colors.onBackground, maxLines = 1)
                        }
                        IconButton(enabled = !completing && !signInActive, onClick = {
                            muted = !muted
                            haptics.play(Haptic.Select)
                            if (muted) pauseReveal()
                            else if (page == SoundprintPage.READY) resumeCue = true
                        }, modifier = Modifier.size(48.dp)) {
                            Icon(androidx.compose.ui.res.painterResource(if (muted) R.drawable.pass_muted else R.drawable.pass_sound),
                                stringResource(if (muted) R.string.pass_sound_off else R.string.pass_sound_on), Modifier.size(19.dp))
                        }
                    }

                    SoundprintProgress(
                        steps = SoundprintPage.entries.size - (if (skipSignIn) 1 else 0),
                        progress = page.progress(skipSignIn),
                        reduceMotion = still,
                    )

                    androidx.compose.animation.SharedTransitionLayout(Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        targetState = page,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            if (still) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            else {
                                val direction = if (targetState.ordinal > initialState.ordinal) forward else -forward
                                (fadeIn(tween(if (brutalist) 145 else 225, delayMillis = 55)) +
                                    slideInHorizontally(spring(.92f, if (brutalist) 720f else 430f)) { direction * it / 7 }) togetherWith
                                    (fadeOut(tween(140)) +
                                        slideOutHorizontally(tween(185, easing = FastOutSlowInEasing)) { -direction * it / 10 })
                            }
                        },
                        label = "soundprint-page",
                    ) { shown ->
                        val card = if (still) Modifier else Modifier.sharedBounds(
                            rememberSharedContentState(key = "listener-aura"), animatedVisibilityScope = this
                        )
                        pageState.SaveableStateProvider(shown.name) {
                            when (shown) {
                                SoundprintPage.WELCOME -> Unit

                                SoundprintPage.NAME -> NameEditorial(
                                    card = card,
                                    finish = cardFinish,
                                    name = name,
                                    portrait = portrait.value,
                                    active = page == SoundprintPage.NAME && !signInActive,
                                    reduceMotion = still,
                                    onNameChange = { if (page == SoundprintPage.NAME) name = limitOnboardingName(it) },
                                    onDone = { if (page == SoundprintPage.NAME && chosen != null) next() },
                                    extras = { SetupPhotoButton(portrait, enabled = page == SoundprintPage.NAME) },
                                    restore = { if (signedIn) SetupTransfer(suggestBlur, onImportPlaylist) },
                                )
                                SoundprintPage.LANGUAGES, SoundprintPage.ARTISTS -> Column(Modifier.fillMaxSize()) {
                                    if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 600 &&
                                        WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) == 0) {
                                        Row(Modifier.fillMaxWidth().padding(top = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Box(Modifier.width(100.dp)) {
                                                AuraPass(name, portrait.value, true, silverDefault = false,
                                                    finish = cardFinish, modifier = card)
                                            }
                                            Column(Modifier.weight(1f)) {
                                                Text(name, maxLines = 1, style = MaterialTheme.typography.titleSmall)
                                                val choices = musicTaste.languages.map { it.label } +
                                                    musicTaste.artists.map { it.name }
                                                Text(choices.joinToString(" · ").ifEmpty { stringResource(R.string.taste_settings) },
                                                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                    val active = page == shown && !signInActive
                                    if (shown == SoundprintPage.LANGUAGES) MusicLanguagePicker(active, Modifier.weight(1f))
                                    else FavouriteArtistPicker(active, Modifier.weight(1f))
                                }

                                SoundprintPage.SIGN_IN -> MusicSignInStep(signedIn, account, musicTaste, still, card, name, portrait.value, cardFinish) { SetupTransfer(suggestBlur, onImportPlaylist) }
                                SoundprintPage.READY -> ReadyEditorial(
                                    card = card,
                                    finish = cardFinish,
                                    name = chosen.orEmpty(),
                                    portrait = portrait.value,
                                    reduceMotion = still,
                                    cueStartedAt = if (muted) null else cueStartedAt,
                                    musicTaste = musicTaste,
                                    controlsEnabled = !completing && !connecting && !signInActive && page == SoundprintPage.READY,
                                    onCardReady = { if (page == SoundprintPage.READY) revealAction = true },
                                    onEditTaste = {
                                        if (page == SoundprintPage.READY && !completing && !connecting && !signInActive) {
                                            haptics.play(Haptic.Tap)
                                            pauseReveal()
                                            page = SoundprintPage.LANGUAGES
                                        }
                                    },
                                )
                            }
                        }
                    }

                    }
                    Spacer(Modifier.height(12.dp))

                    val actionEnabled = !completing && !connecting && !signInActive && when (page) {
                        SoundprintPage.WELCOME -> true
                        else -> chosen != null
                    }
                    val actionFade by animateFloatAsState(
                        if (page != SoundprintPage.READY || still || revealAction) 1f else 0f,
                        animationSpec = if (still) snap() else tween(270), label = "Start listening")
                    val actionSource = remember { MutableInteractionSource() }
                    val pressed by actionSource.collectIsPressedAsState()
                    val buttonScale by animateFloatAsState(
                        if (!still && pressed) .973f else 1f,
                        animationSpec = if (still) snap() else spring(.72f, 650f),
                        label = "Next action",
                    )
                    Button(
                        onClick = ::next, enabled = actionEnabled && revealAction, interactionSource = actionSource,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).graphicsLayer {
                            alpha = actionFade
                            scaleX = buttonScale
                            scaleY = buttonScale
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black,
                            disabledContainerColor = colors.surfaceVariant,
                            disabledContentColor = colors.onSurfaceVariant,
                        ),
                    ) {
                        val showPicks = page == SoundprintPage.ARTISTS && musicTaste.artists.isNotEmpty()
                        if (showPicks) {
                            val faces = musicTaste.artists.takeLast(3).asReversed()
                            Box(Modifier.width(24.dp + 14.dp * (faces.size - 1)).height(24.dp)) {
                                faces.forEachIndexed { index, artist ->
                                    Box(Modifier.offset(x = 14.dp * index).size(24.dp)
                                        .border(1.5.dp, LocalContentColor.current, CircleShape)
                                        .clip(CircleShape).background(colors.primaryContainer),
                                        contentAlignment = Alignment.Center) {
                                        Text(artist.name.take(1), color = colors.onPrimaryContainer,
                                            style = MaterialTheme.typography.labelSmall)
                                        val face = artist.artwork ?: moe.susil.sonora.data.ArtistPortraits.cached(artist.id)
                                        if (!face.isNullOrBlank()) AsyncImage(
                                            model = moe.susil.sonora.ui.home.rememberTileArtwork(face), contentDescription = null,
                                            modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                                    }
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                        }
                        val localizedAction = stringResource(when (page) {
                            SoundprintPage.WELCOME -> R.string.soundprint_begin

                            SoundprintPage.NAME -> R.string.taste_continue
                            SoundprintPage.LANGUAGES -> if (musicTaste.languages.isEmpty()) R.string.taste_skip else R.string.taste_continue
                            SoundprintPage.ARTISTS -> if (musicTaste.artists.isEmpty()) R.string.taste_skip else R.string.taste_continue

                            SoundprintPage.SIGN_IN -> when {
                                connecting || signInActive -> R.string.pass_connecting
                                signedIn -> R.string.taste_continue
                                else -> R.string.setup_connect_music
                            }
                            SoundprintPage.READY -> R.string.aura_start_listening
                        })
                        val actionLabel = when (page) {
                            SoundprintPage.WELCOME -> localizedAction
                            SoundprintPage.READY -> voiceText(VoiceLine.SETUP_FINISH, localizedAction)
                            else -> localizedAction
                        }
                        Text(actionLabel, modifier = Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        if (showPicks) {
                            Spacer(Modifier.width(8.dp))
                            Text(musicTaste.artists.size.toString(),
                                modifier = Modifier.background(LocalContentColor.current.copy(alpha = .14f), CircleShape)
                                    .padding(horizontal = 9.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    if (page == SoundprintPage.SIGN_IN && !signedIn) {
                        Text(stringResource(R.string.music_login_intro),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp).heightIn(max = 88.dp)
                                .verticalScroll(rememberScrollState()), textAlign = TextAlign.Center)
                        TextButton(
                            enabled = actionEnabled,
                            onClick = {
                                haptics.play(Haptic.Tap)
                                skippedSignIn = true
                                page = SoundprintPage.READY
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.setup_not_now), style = MaterialTheme.typography.titleMedium) }
                    }

                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        val from = handoffStart ?: logoBounds
        if (completing && !reduceMotion && from != null && target != null && !from.isEmpty && !target.isEmpty) {
            Image(brandPainter, null, Modifier.size(28.dp).graphicsLayer {
                val progress = handoff.value
                val center = androidx.compose.ui.geometry.lerp(from.center, target.center, progress)
                translationX = center.x - origin.left - size.width / 2
                translationY = center.y - origin.top - size.height / 2
                scaleX = (from.width + (target.width - from.width) * progress) / size.width
                scaleY = scaleX
                // Reveal Home's own mark instead of leaving two marks stacked.
                alpha = 1f - ((progress - 0.72f) / 0.28f).coerceIn(0f, 1f)
            }, colorFilter = ColorFilter.tint(colors.onBackground))
        }
    }
}

/** A single measured progress track includes Welcome and finishes at Ready. */
internal fun onboardingStepProgress(index: Int, total: Int): Float =
    if (total <= 0) 0f else ((index + 1f) / total).coerceIn(0f, 1f)

@Composable
private fun SoundprintProgress(steps: Int, progress: Float, reduceMotion: Boolean) {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalDesignTokens.current
    val animated by animateFloatAsState(
        targetValue = progress,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = .82f, stiffness = 480f),
        label = "soundprint-progress",
    )
    val accent = tokens.brandAccent(colors.background)
    val square = tokens.isBrutalist
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    Canvas(Modifier.size((steps * 12 + 14).dp, 18.dp)
        .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) }) {
        // Only the drawing changes while the indicator travels between steps.
        val position = ((if (reduceMotion) progress else animated) * steps - 1f)
            .coerceIn(0f, (steps - 1).toFloat())
        val dot = 6.dp.toPx()
        val radius = if (square) 0f else dot / 2
        var x = 0f
        repeat(steps) { index ->
            val focus = (1f - kotlin.math.abs(position - index)).coerceIn(0f, 1f)
            val width = dot + 20.dp.toPx() * focus
            drawRoundRect(lerp(colors.outlineVariant, accent, focus),
                Offset(if (rtl) size.width - x - width else x, center.y - dot / 2),
                androidx.compose.ui.geometry.Size(width, dot), androidx.compose.ui.geometry.CornerRadius(radius))
            x += width + dot
        }
    }
}

private fun Modifier.auraBackdrop(tint: Color) = drawWithCache {
    val radius = size.width * .66f
    val glow = Brush.radialGradient(listOf(tint.copy(alpha = .24f), Color.Transparent),
        center = Offset(size.width / 2f, size.height / 2f), radius = radius.coerceAtLeast(1f))
    val stroke = Stroke(.7.dp.toPx())
    onDrawBehind {
        drawCircle(glow, radius)
        repeat(4) { ring ->
            drawCircle(tint.copy(alpha = .14f - .025f * ring),
                size.width * (.30f + .038f * ring), style = stroke)
        }
    }
}

@Composable
private fun NameEditorial(
    card: Modifier,
    finish: MutableState<Boolean>,
    name: String,
    portrait: String?,
    active: Boolean,
    reduceMotion: Boolean,
    onNameChange: (String) -> Unit,
    onDone: () -> Unit,
    extras: @Composable () -> Unit,
    restore: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val roomy = maxHeight >= 420.dp

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(vertical = if (roomy) 20.dp else 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (roomy) 14.dp else 8.dp, Alignment.CenterVertically),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.setup_identity_heading),
                    style = editorialHeading(34, 40, weight = FontWeight.SemiBold),
                    color = colors.onBackground, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.setup_identity_caption), style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            Box(Modifier.widthIn(max = 380.dp).fillMaxWidth().auraBackdrop(accent)
                .padding(horizontal = 6.dp, vertical = 8.dp)) {
                AuraPass(name, portrait, reduceMotion, silverDefault = false, finish = finish, modifier = card, liveName = true)
                Box(Modifier.align(Alignment.BottomEnd).padding(6.dp)) { extras() }
            }
            OutlinedTextField(
                value = name, onValueChange = onNameChange,
                isError = name.isNotEmpty() && name.isBlank(),
                modifier = Modifier.fillMaxWidth(),
                enabled = active,
                label = { Text(stringResource(R.string.pass_name_placeholder)) },
                singleLine = true, shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (active) onDone() }),
                supportingText = if (name.isNotEmpty() && name.isBlank()) {
                    { Text(stringResource(R.string.echo_name_required)) }
                } else null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent, focusedLabelColor = accent, cursorColor = accent,
                    unfocusedBorderColor = colors.outlineVariant,
                    focusedContainerColor = Color.White.copy(alpha = .12f), unfocusedContainerColor = Color.White.copy(alpha = .065f),
                ),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val haptics = rememberHaptics()
                for (silver in listOf(false, true)) {
                    val selected = finish.value == silver
                    val label = stringResource(if (silver) R.string.aura_silver else R.string.aura_obsidian)
                    Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape)
                        .background(if (selected) Color.White else Color.White.copy(alpha = .07f))
                        .border(1.dp, if (selected) accent else colors.outlineVariant, CircleShape)
                        .selectable(selected, enabled = active, role = Role.RadioButton, onClick = {
                            if (!selected) {
                                finish.value = silver
                                haptics.play(Haptic.Select)
                            }
                        }).padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(20.dp).clip(CircleShape).background(Brush.linearGradient(
                            if (silver) listOf(Color.Gray, Color.White, Color.LightGray)
                            else listOf(Color.Black, Color(0xFF575467), Color.Black)
                        )), contentAlignment = Alignment.Center) {
                            if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(15.dp),
                                tint = if (silver) Color.Black else Color.White)
                        }
                        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) Color.Black else Color.White,
                            modifier = Modifier.weight(1f, fill = false))
                    }
                }
            }
            restore()

        }
    }
}

@Composable
private fun MusicSignInStep(signedIn: Boolean, account: moe.susil.sonora.data.model.Account?,
    taste: MusicTaste, still: Boolean, card: Modifier, listener: String, photo: String?,
    finish: MutableState<Boolean>, transfer: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val name = account?.name?.takeIf { it.isNotBlank() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val float = remember { Animatable(0f) }
        LaunchedEffect(still) {
            if (still) float.snapTo(0f)
            else float.animateTo(1f, androidx.compose.animation.core.infiniteRepeatable(
                animation = tween(2800, easing = FastOutSlowInEasing),
                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse))
        }
        Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
            for (side in listOf(-1, 1)) {
                val pick = taste.artists.getOrNull(if (side == -1) 0 else 1)
                val url = pick?.let { it.artwork ?: moe.susil.sonora.data.ArtistPortraits.cached(it.id) }
                Box(Modifier.offset(x = (side * 83).dp).size(112.dp).graphicsLayer {
                    rotationZ = side * 13f
                    translationY = if (still) 0f else side * (float.value - .5f) * 16.dp.toPx()
                }.clip(RoundedCornerShape(14.dp)).previewCover(side + 1)) {
                    if (!url.isNullOrBlank()) AsyncImage(
                        model = moe.susil.sonora.ui.home.rememberTileArtwork(url),
                        contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize())
                }
            }
            Box(Modifier.width(176.dp)) {
                AuraPass(listener, photo, true, silverDefault = false, finish = finish, modifier = card)
            }
        }
        Text(stringResource(if (signedIn) R.string.setup_connected else R.string.setup_bring_favourites),
            style = editorialHeading(34, 40, FontWeight.SemiBold),
            textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(when {
            !signedIn -> stringResource(R.string.setup_optional_login)
            name != null -> stringResource(R.string.setup_account_name, name)
            else -> stringResource(R.string.setup_account_ready)
        }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(16.dp))
        transfer()
    }
}

/** The same generative Aura settles into the final card; no extra step or wait. */
@Composable
private fun ReadyEditorial(
    card: Modifier,
    finish: MutableState<Boolean>,
    portrait: String?,
    name: String,
    reduceMotion: Boolean,
    cueStartedAt: Long?,
    musicTaste: MusicTaste,
    controlsEnabled: Boolean,
    onEditTaste: () -> Unit,
    onCardReady: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val reveal = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val audioAccent = remember { Animatable(1f) }
    LaunchedEffect(cueStartedAt, reduceMotion) {
        val freshStart = cueStartedAt != null &&
            SystemClock.elapsedRealtime() - cueStartedAt in 0L..850L
        if (reduceMotion || !freshStart) {
            audioAccent.snapTo(1f)
        } else {
            audioAccent.snapTo(0.96f)
            audioAccent.animateTo(1.045f, tween(170, easing = FastOutSlowInEasing))
            audioAccent.animateTo(1f, tween(230, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) reveal.snapTo(1f)
        else reveal.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            val accent = LocalDesignTokens.current.brandAccent(colors.background)
            Row(Modifier.background(accent.copy(alpha = .12f), CircleShape)
                .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = colors.onSurface)
                Text(stringResource(R.string.setup_aura_ready), style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.sp, color = colors.onSurface)
            }
            // Never wait for a network stream to show the greeting. Its entrance
            // is immediate; the single accent lands when the cue is actually audible.
            Text(stringResource(R.string.setup_listener_ready, name),
                style = editorialHeading(34, 40, weight = FontWeight.SemiBold),
                color = colors.onBackground, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }.graphicsLayer {
                    val p = if (reduceMotion) 1f else reveal.value
                    alpha = p
                    translationY = (1f - p) * 5.dp.toPx()
                    val accent = if (reduceMotion) 1f else audioAccent.value
                    scaleX = 1f + (accent - 1f) * 0.4f
                    scaleY = scaleX
                })
            Text(stringResource(R.string.setup_listener_note), style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    val p = if (reduceMotion) 1f else reveal.value
                    val delayed = ((p - 0.15f) / 0.85f).coerceIn(0f, 1f)
                    alpha = delayed
                    translationY = (1f - delayed) * 4.dp.toPx()
                })
            val capture = rememberGraphicsLayer()
            var assembled by remember(reduceMotion) { mutableStateOf(reduceMotion) }
            val glint = remember { Animatable(1f) }
            LaunchedEffect(cueStartedAt, reduceMotion) {
                if (!reduceMotion && cueStartedAt != null && SystemClock.elapsedRealtime() - cueStartedAt in 0L..850L) {
                    glint.snapTo(0f)
                    glint.animateTo(1f, tween(750))
                } else glint.snapTo(1f)
            }
            Box(Modifier.fillMaxWidth().auraBackdrop(accent).padding(vertical = 16.dp)) {
                AuraPass(name, portrait, reduceMotion, silverDefault = true, finish = finish,
                    capture = capture, glint = { glint.value }, onAssembled = { assembled = true; onCardReady() }, modifier = card.graphicsLayer {
                        val progress = if (reduceMotion) 1f else reveal.value
                        scaleX = (.94f + .06f * progress) * (if (reduceMotion) 1f else audioAccent.value)
                        scaleY = scaleX
                        alpha = .65f + .35f * progress
                    })

                if (!reduceMotion) AuraCelebration(Modifier.matchParentSize(), colors.primary)
            }
            Box(Modifier.background(colors.surfaceContainer, CircleShape)
                .border(1.dp, colors.outlineVariant, CircleShape).padding(horizontal = 14.dp)) {
                ShareAura(capture, controlsEnabled && assembled)
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = assembled || reduceMotion,
                enter = if (reduceMotion) androidx.compose.animation.EnterTransition.None else
                    fadeIn(tween(320)) + androidx.compose.animation.expandVertically()
            ) { ReadyTasteSummary(musicTaste, controlsEnabled, onEditTaste) }

        }
    }
}

@Composable
private fun ReadyTasteSummary(taste: MusicTaste, enabled: Boolean, onEdit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val languages = taste.languages.sortedBy { it.ordinal }.map { it.label }
    val languageText = languages.take(3).joinToString(" · ")
    val remainder = (languages.size - 3).coerceAtLeast(0)
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = .07f), border = BorderStroke(1.dp, Color.White.copy(alpha = .15f)),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (taste.artists.isNotEmpty()) {
                val picks = taste.artists.take(3)
                Box(Modifier.size(34.dp + 17.dp * (picks.size - 1), 34.dp)) {
                    picks.forEachIndexed { index, artist ->
                        Box(Modifier.offset(x = 17.dp * index).size(34.dp)
                            .clip(CircleShape).background(colors.primaryContainer)
                            .border(1.dp, Color.White.copy(alpha = .6f), CircleShape),
                            contentAlignment = Alignment.Center) {
                            Text(artist.name.take(1), color = Color.White)
                            val face = artist.artwork ?: moe.susil.sonora.data.ArtistPortraits.cached(artist.id)
                            if (!face.isNullOrBlank()) AsyncImage(
                                model = moe.susil.sonora.ui.home.rememberTileArtwork(face),
                                contentDescription = artist.name, contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize())
                        }
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.taste_settings), style = MaterialTheme.typography.titleSmall)
                if (languages.isNotEmpty()) Text(
                    if (remainder > 0) stringResource(R.string.taste_summary_more, languageText, remainder) else languageText,
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                )
                if (taste.artists.isNotEmpty()) Text(pluralStringResource(R.plurals.taste_ready_artist_count, taste.artists.size, taste.artists.size),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            TextButton(onClick = onEdit, enabled = enabled) { Text(stringResource(R.string.taste_edit)) }
        }
    }
}

@Composable
internal fun AuraPass(
    name: String, portrait: String?, reduce: Boolean, silverDefault: Boolean, modifier: Modifier = Modifier,
    capture: androidx.compose.ui.graphics.layer.GraphicsLayer? = null,
    finish: MutableState<Boolean>? = null,
    onAssembled: (() -> Unit)? = null,
    liveName: Boolean = false,
    glint: (() -> Float)? = null,
    onOpen: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val taste by MusicTastePreferences.state.collectAsStateWithLifecycle()
    val samples = remember(name, taste, onOpen == null) {
        val seed = soundprintSamples(name.ifBlank { "Sonora" })
        if (name.isBlank() && onOpen == null) seed.map { .04f } else auraSamples(seed, taste)
    }

    val interactive = liveName && !reduce
    // Snapshot the last drawn levels when typing interrupts an earlier transition.
    val currentBars = remember(interactive) { samples.toMutableList() }
    val previousBars = remember(interactive, samples) { currentBars.toList() }
    val morph = remember(interactive, samples) {
        Animatable(if (interactive && previousBars != samples) 0f else 1f)
    }
    LaunchedEffect(morph) {
        if (morph.value < 1f) morph.animateTo(1f, tween(210))
    }
    val listener = if (name.isBlank() && onOpen == null) "—"
        else if (name.isBlank()) stringResource(R.string.pass_wordmark) else name.trim()
    val caption = stringResource(when {
        capture != null -> R.string.pass_access
        onOpen == null -> R.string.echo_forming
        else -> R.string.polish_listener_profile
    })
    val tagline = stringResource(R.string.echo_tagline)
    val detail = remember(taste) {
        (taste.languages.map { it.label } + taste.artists.take(2).map { it.name }).joinToString("  /  ")
    }
    val lightTheme = MaterialTheme.colorScheme.background.luminance() > .5f
    val localFinish = rememberSaveable(lightTheme) { mutableStateOf(silverDefault || lightTheme) }
    var silver by (finish ?: localFinish)
    val assemble = !reduce && onOpen == null
    var settled by remember(assemble) { mutableStateOf(!assemble) }
    val assembly = remember(assemble) { Animatable(if (assemble) 0f else 1f) }
    LaunchedEffect(assembly) {
        if (assemble) assembly.animateTo(1f, tween(700, 65, androidx.compose.animation.core.LinearEasing))
        settled = true
        onAssembled?.invoke()
    }
    val phase = remember { Animatable(0f) }
    val reflection = remember { mutableFloatStateOf(0f) }
    val sheen = remember { Brush.linearGradient(
        listOf(Color.Transparent, Color.White.copy(alpha = .17f), Color.Transparent),
        start = Offset.Zero, end = Offset(260f, 84f)) }
    val label = stringResource(R.string.soundprint_signature_label)
    val haptics = rememberHaptics()
    val switch = stringResource(if (onOpen == null) R.string.aura_change_finish else R.string.polish_open_aura)
    Box(modifier.fillMaxWidth().aspectRatio(AURA_ASPECT)
        .auraMotion(!reduce && onOpen == null, phase, reflection)
        .then(if (capture == null) Modifier else Modifier.drawWithContent {
            capture.record { this@drawWithContent.drawContent() }
            drawLayer(capture)
        }).clip(RoundedCornerShape(24.dp))
        .semantics { contentDescription = "$label, $listener, $detail" }
        .clickable(onClickLabel = switch) {
            if (onOpen != null) onOpen() else {
                silver = !silver
                haptics.play(Haptic.Select)
            }
        }) {
        // Record each static layer once. The timeline only updates its transform.
        val layers: List<AuraLayer?> = if (settled && !interactive) listOf(null) else AuraLayer.entries
        for (layer in layers) {
            Canvas(Modifier.matchParentSize().graphicsLayer {
                val p = when (layer) {
                    AuraLayer.NAME -> auraStage(assembly.value, .10f)
                    AuraLayer.PORTRAIT -> auraStage(assembly.value, .25f)
                    AuraLayer.WAVE -> auraStage(assembly.value, .40f)
                    AuraLayer.SERIAL -> auraStage(assembly.value, .58f)
                    else -> 1f
                }
                val typing = if (interactive && layer == AuraLayer.NAME) 1f - morph.value else 0f
                alpha = p * (1f - .14f * typing)
                translationX = if (layer == AuraLayer.NAME) (p - 1f) * 24.dp.toPx() else 0f
                translationY = (1f - p) * (if (layer == AuraLayer.PORTRAIT) -18.dp.toPx() else 10.dp.toPx()) + typing * 3.dp.toPx()
            }) {
                drawIntoCanvas {
                    val c = it.nativeCanvas
                    c.save()
                    c.scale(size.width / SOUNDPRINT_CARD_WIDTH, size.height / SOUNDPRINT_CARD_HEIGHT)
                    val bars = if (interactive && layer == AuraLayer.WAVE) {
                        val fraction = morph.value
                        for (i in samples.indices) {
                            currentBars[i] = soundprintInterpolatedLevel(previousBars[i], samples[i], fraction)
                        }
                        currentBars
                    } else samples
                    drawAuraPlate(c, context, listener, caption, detail, tagline, bars, silver, null, layer)
                    c.restore()
                }
            }
        }
        val strip = remember(silver) { auraStripPaint(silver) }
        Canvas(Modifier.matchParentSize()) {
            drawIntoCanvas {
                val c = it.nativeCanvas
                c.save()
                c.scale(size.width / SOUNDPRINT_CARD_WIDTH, size.height / SOUNDPRINT_CARD_HEIGHT)
                val t = if (reduce) 0f else phase.value
                drawAuraStrip(c, strip, t)
                c.restore()
            }
        }
        if (portrait != null) AsyncImage(
            model = android.net.Uri.parse(portrait), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(.237f).aspectRatio(1f)
                .graphicsLayer {
                    val p = auraStage(assembly.value, .25f)
                    translationX = -size.width * .874f
                    translationY = -size.height * .246f - (1f - p) * 18.dp.toPx()
                    alpha = p
                }
                .clip(CircleShape),
        )
        if (!reduce && onOpen == null) Canvas(Modifier.matchParentSize()) {
            val beat = glint?.invoke() ?: 1f
            val sweep = if (beat < 1f) beat * 1.6f - .3f else .5f - .72f * kotlin.math.cos(phase.value * 2f * PI).toFloat()
            val x = size.width * (sweep + reflection.floatValue / 60f)
            translate(left = x - 130f) {
                drawRect(sheen, topLeft = Offset(-size.height, 0f),
                    size = androidx.compose.ui.geometry.Size(size.height + 300f, size.height))
            }
        }
    }
}


private fun Modifier.previewCover(slot: Int) = drawWithCache {
    val w = size.width
    val h = size.height
    val sky = Brush.verticalGradient(when (slot) {
        0 -> listOf(Color(0xFF521956), Color(0xFFFF775E), Color(0xFFFFCB85))
        1 -> listOf(Color(0xFF053236), Color(0xFF188281))
        else -> listOf(Color(0xFFA994EB), Color(0xFF332364))
    })
    val orbit = Stroke(w * .018f)
    onDrawBehind {
        drawRect(sky)
        when (slot) {
            0 -> {
                drawCircle(Color(0xFFFFE4A3), w * .23f, Offset(w * .55f, h * .45f))
                repeat(5) { band ->
                    drawLine(Color(0xFF491943), Offset(0f, h * (.52f + band * .04f)),
                        Offset(w, h * (.52f + band * .04f)), h * (.009f + band * .004f))
                }
                drawCircle(Color(0xFF351336), w * .8f, Offset(w * .18f, h * 1.48f))
                drawCircle(Color(0xFF1B1539), w * .8f, Offset(w, h * 1.38f))
            }
            1 -> {
                repeat(12) { n ->
                    drawCircle(Color(0xFFB6FFDA), w * (.09f + .047f * n),
                        Offset(w * (.31f + .032f * n), h * .5f), style = orbit)
                }
                drawCircle(Color(0xFFFFB44C), .06f * w, Offset(.31f * w, .5f * h))
            }
            else -> {
                repeat(9) { n ->
                    val x = w * (n * .125f - .2f)
                    drawLine(if (n % 2 == 0) Color(0xFF251B48) else Color(0xFFE3D8FF),
                        Offset(x, h), Offset(x + w * .38f, 0f), w * .065f)
                }
                drawCircle(Color(0xFFFF564E), w * .26f, Offset(w * .5f, h * .5f))
                drawCircle(Color(0xFF241944), w * .09f, Offset(w * .5f, h * .5f))
            }
        }
    }
}
