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
    }

internal enum class SoundprintPage { WELCOME, TERMS, SIGN_IN, NAME, LANGUAGES, ARTISTS, APPEARANCE, READY }

internal fun SoundprintPage.canStartWelcomeCue(muted: Boolean, accepted: Boolean, completing: Boolean) =
    this == SoundprintPage.READY && !muted && accepted && !completing

internal fun SoundprintPage.previous(accepted: Boolean) = when (this) {
    SoundprintPage.WELCOME, SoundprintPage.TERMS -> SoundprintPage.WELCOME
    SoundprintPage.SIGN_IN -> if (accepted) SoundprintPage.WELCOME else SoundprintPage.TERMS
    SoundprintPage.NAME -> SoundprintPage.SIGN_IN
    SoundprintPage.LANGUAGES -> SoundprintPage.NAME
    SoundprintPage.ARTISTS -> SoundprintPage.LANGUAGES
    SoundprintPage.APPEARANCE -> SoundprintPage.ARTISTS
    SoundprintPage.READY -> SoundprintPage.APPEARANCE
}

internal fun SoundprintPage.progress(skipTerms: Boolean): Float {
    val skipped = if (skipTerms) 1 else 0
    val position = if (this == SoundprintPage.WELCOME) 0 else ordinal - skipped
    return onboardingStepProgress(position, SoundprintPage.entries.size - skipped)
}

internal const val TERMS_URL = "https://sonora-music-production.up.railway.app/terms"
internal const val PRIVACY_URL = "https://sonora-music-production.up.railway.app/privacy"

/** Ignore ScrollState's initial unmeasured sentinel; tolerate one pixel of rounding. */
internal fun soundprintTermsEndReached(maxScroll: Int, currentScroll: Int): Boolean =
    maxScroll in 0 until Int.MAX_VALUE && currentScroll >= (maxScroll - 1).coerceAtLeast(0)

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
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val lifecycle by owner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val acceptedVersion by AppSettings.acceptedOnboardingTermsVersion.collectAsStateWithLifecycle()
    val accepted = acceptedVersion == AppSettings.ONBOARDING_TERMS_VERSION
    val colors = MaterialTheme.colorScheme
    val accent = LocalDesignTokens.current.brandAccent(colors.background)
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    val finish by rememberUpdatedState(onFinish)

    // Keep the denominator stable when the user accepts terms during this run.
    var skipTerms by rememberSaveable(AppSettings.ONBOARDING_TERMS_VERSION) { mutableStateOf(accepted) }
    var page by rememberSaveable { mutableStateOf(SoundprintPage.WELCOME) }
    var name by rememberSaveable { mutableStateOf(limitOnboardingName(initialName)) }
    var termsChecked by rememberSaveable(AppSettings.ONBOARDING_TERMS_VERSION) { mutableStateOf(accepted) }
    var termsReviewed by rememberSaveable(AppSettings.ONBOARDING_TERMS_VERSION) { mutableStateOf(accepted) }
    var muted by rememberSaveable { mutableStateOf(false) }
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
    val forward = if (androidx.compose.ui.platform.LocalLayoutDirection.current ==
        androidx.compose.ui.unit.LayoutDirection.Rtl) -1 else 1

    // The position lives in the controller, so never restore a resume request without it.
    var resumeCue by remember(cue) { mutableStateOf(false) }

    fun pauseReveal() {
        if (cue.playbackSnapshot() != null) resumeCue = true
        cue.mute()
    }

    LaunchedEffect(page, muted, accepted, completing, owner, cue) {
        if (completing || muted || !accepted) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            when {
                page.canStartWelcomeCue(muted, accepted, completing) && chosen != null -> {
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
                // Prepare without playWhenReady. Appearance also covers a cancelled
                // preload after a background transition or a late unmute.
                !resumeCue && (page == SoundprintPage.NAME || page == SoundprintPage.APPEARANCE) ->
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
        page = page.previous(accepted)
        if (page == SoundprintPage.WELCOME) skipTerms = accepted
    }

    fun complete(continueCue: Boolean = false) {
        if (completing || chosen == null || !accepted) return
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
                page = SoundprintPage.NAME
            }
        } else if (connecting && !signInActive) connecting = false
    }
    LaunchedEffect(completing, reduceMotion) {
        if (completing) {
            if (AppSettings.acceptedOnboardingTermsVersion.value != AppSettings.ONBOARDING_TERMS_VERSION ||
                normalizeOnboardingName(name) == null) {
                cue.stop()
                completing = false
                page = if (AppSettings.acceptedOnboardingTermsVersion.value != AppSettings.ONBOARDING_TERMS_VERSION)
                    SoundprintPage.TERMS else SoundprintPage.NAME
                return@LaunchedEffect
            }
            if (reduceMotion) handoff.snapTo(1f)
            else handoff.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
            finish(continueAfterFinish)
        }
    }
    // Never restore a later screen after process recreation unless terms were actually accepted.
    LaunchedEffect(accepted, page) {
        if (AppSettings.acceptedOnboardingTermsVersion.value != AppSettings.ONBOARDING_TERMS_VERSION &&
            page.ordinal >= SoundprintPage.SIGN_IN.ordinal) {
            cue.stop()
            page = SoundprintPage.TERMS
        }
    }

    BackHandler(enabled = page != SoundprintPage.WELCOME && !signInActive, onBack = ::back)

    fun next() {
        if (completing || connecting || signInActive) return
        when (page) {
            SoundprintPage.WELCOME -> {
                haptics.play(Haptic.Tap)
                page = if (accepted) SoundprintPage.SIGN_IN else SoundprintPage.TERMS
            }
            SoundprintPage.TERMS -> {
                if (!termsReviewed || !termsChecked) return
                AppSettings.acceptOnboardingTerms()
                if (AppSettings.acceptedOnboardingTermsVersion.value != AppSettings.ONBOARDING_TERMS_VERSION) return
                haptics.play(Haptic.Tap)
                page = SoundprintPage.SIGN_IN
            }
            SoundprintPage.NAME -> {
                if (chosen == null || !accepted) return
                focus.clearFocus()
                haptics.play(Haptic.Tap)
                page = SoundprintPage.LANGUAGES
            }
            SoundprintPage.LANGUAGES -> {
                if (chosen == null || !accepted) return
                focus.clearFocus()
                haptics.play(Haptic.Tap)
                page = SoundprintPage.ARTISTS
            }
            SoundprintPage.ARTISTS -> {
                if (chosen == null || !accepted) return
                focus.clearFocus()
                haptics.play(Haptic.Tap)
                page = SoundprintPage.APPEARANCE
            }
            SoundprintPage.SIGN_IN -> {
                if (!signedIn) {
                    connecting = true
                    cue.fadeOutAndStop()
                    onSignIn()
                    return
                }
                page = SoundprintPage.NAME
            }
            SoundprintPage.APPEARANCE -> page = SoundprintPage.READY
            SoundprintPage.READY -> complete(continueCue = true)
        }
    }

    fun openPolicy(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { Toast.makeText(context, R.string.soundprint_policy_open_failed, Toast.LENGTH_SHORT).show() }
    }

    val brandPainter = sharedPainter(Res.drawable.ic_sonora_logo)
    val target = if (completing) homeLogoBounds() else null
    Box(modifier.fillMaxSize().onGloballyPositioned { origin = it.boundsInRoot() }) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val progress = handoff.value
                alpha = 1f - progress
                translationY = if (reduceMotion) 0f else -8.dp.toPx() * progress
            }
                .background(colors.background)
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
                                    .graphicsLayer { alpha = if (completing && !reduceMotion && target?.isEmpty == false) 0f else 1f },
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
                        steps = SoundprintPage.entries.size - (if (skipTerms) 1 else 0),
                        progress = page.progress(skipTerms),
                        reduceMotion = still,
                    )

                    AnimatedContent(
                        targetState = page,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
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
                        pageState.SaveableStateProvider(shown.name) {
                            when (shown) {
                                SoundprintPage.WELCOME -> WelcomeEditorial(
                                    reduceMotion = still,
                                    transfer = { SetupTransfer(suggestBlur, onImportPlaylist) },
                                )
                                SoundprintPage.TERMS -> TermsEditorial(
                                    reduceMotion = still,
                                    active = page == SoundprintPage.TERMS,
                                    reviewed = termsReviewed,
                                    onReviewed = { termsReviewed = true },
                                    checked = termsChecked,
                                    onChecked = { termsChecked = it },
                                    onTerms = { openPolicy(TERMS_URL) },
                                    onPrivacy = { openPolicy(PRIVACY_URL) },
                                )
                                SoundprintPage.NAME -> NameEditorial(
                                    finish = cardFinish,
                                    name = name,
                                    portrait = portrait.value,
                                    active = page == SoundprintPage.NAME && !signInActive,
                                    reduceMotion = still,
                                    onNameChange = { if (page == SoundprintPage.NAME) name = limitOnboardingName(it) },
                                    onDone = { focus.clearFocus() },
                                    extras = { SetupPhotoButton(portrait, enabled = page == SoundprintPage.NAME) },
                                )
                                SoundprintPage.LANGUAGES -> MusicLanguagePicker(
                                    enabled = page == SoundprintPage.LANGUAGES && !signInActive,
                                )
                                SoundprintPage.ARTISTS -> FavouriteArtistPicker(
                                    enabled = page == SoundprintPage.ARTISTS && !signInActive,
                                )
                                SoundprintPage.APPEARANCE -> AppearancePage(name, musicTaste, reduceMotion || lightweightMotion, page == shown)
                                SoundprintPage.SIGN_IN -> MusicSignInStep(signedIn, account)
                                SoundprintPage.READY -> ReadyEditorial(
                                    finish = cardFinish,
                                    name = chosen.orEmpty(),
                                    portrait = portrait.value,
                                    reduceMotion = still,
                                    cueStartedAt = if (muted) null else cueStartedAt,
                                    musicTaste = musicTaste,
                                    controlsEnabled = !completing && !connecting && !signInActive && page == SoundprintPage.READY,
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

                    Spacer(Modifier.height(12.dp))

                    val actionEnabled = !completing && !connecting && !signInActive && when (page) {
                        SoundprintPage.WELCOME -> true
                        SoundprintPage.TERMS -> termsReviewed && termsChecked
                        SoundprintPage.NAME, SoundprintPage.LANGUAGES, SoundprintPage.ARTISTS -> chosen != null && accepted
                        SoundprintPage.SIGN_IN -> accepted
                        SoundprintPage.APPEARANCE, SoundprintPage.READY -> chosen != null && accepted
                    }
                    val actionSource = remember { MutableInteractionSource() }
                    val pressed by actionSource.collectIsPressedAsState()
                    val buttonScale by animateFloatAsState(
                        if (!still && pressed) .973f else 1f,
                        animationSpec = if (still) snap() else spring(.72f, 650f),
                        label = "Next action",
                    )
                    Button(
                        onClick = ::next, enabled = actionEnabled, interactionSource = actionSource,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).graphicsLayer {
                            scaleX = buttonScale
                            scaleY = buttonScale
                        },
                        shape = if (LocalDesignTokens.current.isBrutalist) RoundedCornerShape(0.dp) else CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (LocalDesignTokens.current.isMaterialYou) colors.primary else colors.onBackground,
                            contentColor = if (LocalDesignTokens.current.isMaterialYou) colors.onPrimary else colors.background,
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
                            SoundprintPage.TERMS -> if (termsReviewed) R.string.soundprint_terms_accept else R.string.soundprint_terms_read_to_end
                            SoundprintPage.NAME -> R.string.taste_continue
                            SoundprintPage.LANGUAGES -> if (musicTaste.languages.isEmpty()) R.string.taste_skip else R.string.taste_continue
                            SoundprintPage.ARTISTS -> if (musicTaste.artists.isEmpty()) R.string.taste_skip else R.string.taste_continue
                            SoundprintPage.APPEARANCE -> R.string.taste_continue
                            SoundprintPage.SIGN_IN -> when {
                                connecting || signInActive -> R.string.pass_connecting
                                signedIn -> R.string.taste_continue
                                else -> R.string.sign_in_youtube_music
                            }
                            SoundprintPage.READY -> R.string.aura_start_listening
                        })
                        val actionLabel = when (page) {
                            SoundprintPage.WELCOME -> voiceText(VoiceLine.SETUP_BEGIN, localizedAction)
                            SoundprintPage.READY -> voiceText(VoiceLine.SETUP_FINISH, localizedAction)
                            else -> localizedAction
                        }
                        Text(if (showPicks) "$actionLabel · ${musicTaste.artists.size}" else actionLabel,
                            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    }
                    if (page == SoundprintPage.SIGN_IN && !signedIn) {
                        TextButton(
                            enabled = actionEnabled,
                            onClick = {
                                haptics.play(Haptic.Tap)
                        page = SoundprintPage.NAME
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(voiceText(VoiceLine.SETUP_LATER, stringResource(R.string.setup_not_now)), style = MaterialTheme.typography.titleMedium) }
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

@Composable
private fun PolicyLinks(active: Boolean, onTerms: () -> Unit, onPrivacy: () -> Unit) {
    val terms = stringResource(R.string.soundprint_terms_read)
    val privacy = stringResource(R.string.soundprint_privacy_read)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 320.dp || LocalDensity.current.fontScale >= 1.3f
        if (compact) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PolicyButton(terms, onTerms, active, Modifier.fillMaxWidth())
            PolicyButton(privacy, onPrivacy, active, Modifier.fillMaxWidth())
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PolicyButton(terms, onTerms, active, Modifier.weight(1f))
            PolicyButton(privacy, onPrivacy, active, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PolicyButton(label: String, action: () -> Unit, enabled: Boolean, modifier: Modifier) {
    val tokens = LocalDesignTokens.current
    OutlinedButton(
        onClick = action, enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp), shape = tokens.fieldShape,
        border = BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.outlineVariant),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Text(label, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
    }
}

/** Keep the name field and optional voice preview scrollable above the keyboard. */
// Keep the lighting outside the graphics layer used to export the pass.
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
    finish: MutableState<Boolean>,
    name: String,
    portrait: String?,
    active: Boolean,
    reduceMotion: Boolean,
    onNameChange: (String) -> Unit,
    onDone: () -> Unit,
    extras: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val accent = LocalDesignTokens.current.brandAccent(colors.background)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val roomy = maxHeight >= 420.dp

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(vertical = if (roomy) 20.dp else 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (roomy) 18.dp else 10.dp, Alignment.CenterVertically),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(voiceText(VoiceLine.SOUNDPRINT_NAME_TITLE, stringResource(R.string.soundprint_name_title)),
                    style = editorialHeading(34, 40, weight = FontWeight.SemiBold),
                    color = colors.onBackground, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                Text(voiceText(VoiceLine.SOUNDPRINT_NAME_BODY, stringResource(R.string.soundprint_name_body)), style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            Box(Modifier.fillMaxWidth().auraBackdrop(accent)) {
                AuraPass(name, portrait, reduceMotion, silverDefault = false, finish = finish)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val haptics = rememberHaptics()
                for (silver in listOf(false, true)) {
                    val selected = finish.value == silver
                    val label = stringResource(if (silver) R.string.aura_silver else R.string.aura_obsidian)
                    Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape)
                        .background(if (selected) accent.copy(alpha = .12f) else colors.surfaceContainer)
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
                        Text(label, style = MaterialTheme.typography.labelLarge, color = colors.onSurface,
                            modifier = Modifier.weight(1f, fill = false))
                    }
                }
                Box { extras() }
            }
            OutlinedTextField(
                value = name, onValueChange = onNameChange,
                isError = name.isNotEmpty() && name.isBlank(),
                modifier = Modifier.fillMaxWidth(),
                enabled = active,
                label = { Text(stringResource(R.string.pass_name_placeholder)) },
                singleLine = true, shape = RoundedCornerShape(LocalDesignTokens.current.fieldRadius),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (active) onDone() }),
                supportingText = if (name.isNotEmpty() && name.isBlank()) {
                    { Text(stringResource(R.string.echo_name_required)) }
                } else null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent, focusedLabelColor = accent, cursorColor = accent,
                    unfocusedBorderColor = colors.outlineVariant,
                    focusedContainerColor = colors.surfaceContainerLow, unfocusedContainerColor = colors.surfaceContainerLow,
                ),
            )

        }
    }
}

@Composable
private fun MusicSignInStep(signedIn: Boolean, account: moe.susil.sonora.data.model.Account?) {
    val colors = MaterialTheme.colorScheme
    val accent = LocalDesignTokens.current.brandAccent(colors.background)
    val name = account?.name?.takeIf { it.isNotBlank() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(stringResource(if (signedIn) R.string.setup_connected else R.string.setup_sign_in),
            style = editorialHeading(34, 40, FontWeight.SemiBold),
            textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(when {
            !signedIn -> stringResource(R.string.setup_sign_in_intro)
            name != null -> stringResource(R.string.setup_account_name, name)
            else -> stringResource(R.string.setup_account_ready)
        }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp))
        Box(Modifier.padding(vertical = 24.dp)
            .size(132.dp).clip(CircleShape)
            .background(Brush.linearGradient(listOf(accent.copy(alpha = .19f), colors.surfaceContainer)))
            .border(1.dp, accent.copy(alpha = .24f), CircleShape), contentAlignment = Alignment.Center) {
            if (signedIn) Icon(Icons.Rounded.Person, null, Modifier.size(72.dp), tint = accent)
            else Image(sharedPainter(Res.drawable.ic_sonora_logo), null, Modifier.size(72.dp),
                colorFilter = ColorFilter.tint(accent))
            if (signedIn && !account?.thumbnailUrl.isNullOrBlank()) AsyncImage(
                model = account?.thumbnailUrl, contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        listOf(R.string.setup_sign_in_library_benefit, R.string.setup_sign_in_home_benefit, R.string.setup_account_help).forEach { line ->
            Row(Modifier.widthIn(max = 380.dp).fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = accent)
                Text(stringResource(line), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** The same generative Aura settles into the final card; no extra step or wait. */
@Composable
private fun ReadyEditorial(
    finish: MutableState<Boolean>,
    portrait: String?,
    name: String,
    reduceMotion: Boolean,
    cueStartedAt: Long?,
    musicTaste: MusicTaste,
    controlsEnabled: Boolean,
    onEditTaste: () -> Unit,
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
        else reveal.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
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
                Text(stringResource(R.string.pass_granted), style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.4.sp, color = colors.onSurface)
            }
            // Never wait for a network stream to show the greeting. Its entrance
            // is immediate; the single accent lands when the cue is actually audible.
            Text(voiceText(VoiceLine.SOUNDPRINT_READY_TITLE, stringResource(R.string.soundprint_ready_title, name), name),
                style = editorialHeading(34, 40, weight = FontWeight.SemiBold),
                color = colors.onBackground, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }.graphicsLayer {
                    val p = if (reduceMotion) 1f else reveal.value
                    alpha = 0.72f + 0.28f * p
                    translationY = (1f - p) * 5.dp.toPx()
                    val accent = if (reduceMotion) 1f else audioAccent.value
                    scaleX = 1f + (accent - 1f) * 0.4f
                    scaleY = scaleX
                })
            Text(voiceText(VoiceLine.SOUNDPRINT_READY_BODY, stringResource(R.string.soundprint_ready_body)), style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    val p = if (reduceMotion) 1f else reveal.value
                    val delayed = ((p - 0.15f) / 0.85f).coerceIn(0f, 1f)
                    alpha = 0.65f + 0.35f * delayed
                    translationY = (1f - delayed) * 4.dp.toPx()
                })
            val capture = rememberGraphicsLayer()
            var assembled by remember(reduceMotion) { mutableStateOf(reduceMotion) }
            Box(Modifier.fillMaxWidth().auraBackdrop(accent).padding(vertical = 16.dp)) {
                AuraPass(name, portrait, reduceMotion, silverDefault = true, finish = finish,
                    capture = capture, onAssembled = { assembled = true }, modifier = Modifier.graphicsLayer {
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
            if (!musicTaste.isEmpty) ReadyTasteSummary(musicTaste, controlsEnabled, onEditTaste)
            Text(voiceText(VoiceLine.SOUNDPRINT_CARD_ONBOARDING_HINT, stringResource(R.string.soundprint_card_onboarding_hint)),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)

        }
    }
}

@Composable
private fun ReadyTasteSummary(taste: MusicTaste, enabled: Boolean, onEdit: () -> Unit) {
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val languages = taste.languages.sortedBy { it.ordinal }.map { it.label }
    val languageText = languages.take(3).joinToString(" · ")
    val remainder = (languages.size - 3).coerceAtLeast(0)
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = tokens.cardShape,
        color = colors.surfaceContainerLow, border = BorderStroke(tokens.borderWidth, colors.outlineVariant),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

/** The illustration is the hero, not a separate card. Compact windows remain scrollable. */
@Composable
private fun WelcomeEditorial(reduceMotion: Boolean, transfer: @Composable () -> Unit) {

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val largeText = LocalDensity.current.fontScale >= 1.3f
        val compact = maxHeight < 420.dp || maxWidth > maxHeight || largeText
        val portraitSize = minOf(maxWidth, (maxHeight * (if (compact) 0.55f else 0.65f)).coerceIn(132.dp, 360.dp))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 20.dp, Alignment.CenterVertically),
        ) {
            RecordSleeve(reduceMotion, Modifier.fillMaxWidth().height(portraitSize * .83f), cover = true)
            WelcomeHeadline()

            transfer()
        }
    }
}

@Composable
private fun WelcomeHeadline() {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            voiceText(VoiceLine.SOUNDPRINT_WELCOME_TITLE, stringResource(R.string.soundprint_welcome_title)),
            style = editorialHeading(44, 48, weight = FontWeight.SemiBold),
            color = colors.onBackground, textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            voiceText(VoiceLine.SOUNDPRINT_WELCOME_BODY, stringResource(R.string.soundprint_welcome_body)),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }
}

/** Make the existing policy sections readable offline; enable acceptance once the end is reached. */
@Composable
private fun TermsEditorial(
    reduceMotion: Boolean,
    active: Boolean,
    reviewed: Boolean,
    onReviewed: () -> Unit,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    onTerms: () -> Unit,
    onPrivacy: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val accent = LocalDesignTokens.current.brandAccent(colors.background)
    val scroll = rememberScrollState()
    var measured by remember { mutableStateOf(false) }
    val reportReviewed by rememberUpdatedState(onReviewed)
    LaunchedEffect(scroll, measured, active, reviewed) {
        if (!measured || !active || reviewed) return@LaunchedEffect
        // maxValue starts as Int.MAX_VALUE until the viewport has been measured.
        snapshotFlow { soundprintTermsEndReached(scroll.maxValue, scroll.value) }
            .first { it }
        reportReviewed()
    }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().weight(1f).onSizeChanged { measured = it.height > 0 }
                .verticalScroll(scroll).padding(top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RecordSleeve(reduceMotion, Modifier.size(104.dp, 72.dp))
                Text(stringResource(R.string.soundprint_terms_title),
                    style = editorialHeading(34, 40, weight = FontWeight.SemiBold),
                    textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.soundprint_terms_scope), style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            PolicyLinks(active, onTerms, onPrivacy)
            Text(
                stringResource(R.string.echo_terms_instruction),
                style = MaterialTheme.typography.bodyMedium,
                color = accent,
            )
            val sections = listOf(
                R.string.soundprint_terms_section_use to R.string.soundprint_terms_use,
                R.string.soundprint_terms_section_rooms to R.string.soundprint_terms_rooms,
                R.string.soundprint_terms_section_rights to R.string.soundprint_terms_rights,
                R.string.soundprint_terms_section_availability to R.string.soundprint_terms_availability,
            )
            Surface(
                shape = RoundedCornerShape(LocalDesignTokens.current.cardRadius),
                color = colors.surfaceContainerLow,
                border = BorderStroke(LocalDesignTokens.current.borderWidth, colors.outlineVariant),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    sections.forEachIndexed { index, (title, body) ->
                        if (index > 0) HorizontalDivider(color = colors.outlineVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.semantics { heading() })
                            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(LocalDesignTokens.current.fieldRadius))
                    .background(colors.surfaceContainerLow)
                    .toggleable(value = checked, enabled = reviewed && active, role = Role.Checkbox,
                        onValueChange = { if (active && reviewed) onChecked(it) })
                    .padding(vertical = 12.dp, horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = checked, enabled = reviewed && active, onCheckedChange = null,
                    colors = CheckboxDefaults.colors(checkedColor = accent, checkmarkColor = colors.background))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.soundprint_terms_checkbox),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (reviewed) colors.onBackground else colors.onSurfaceVariant)
            }
        }
        LinearProgressIndicator(
            progress = {
                val max = scroll.maxValue
                when {
                    !measured || max == Int.MAX_VALUE -> 0f
                    max <= 0 || reviewed -> 1f
                    else -> (scroll.value.toFloat() / max).coerceIn(0f, 1f)
                }
            },
            modifier = Modifier.fillMaxWidth().height(2.dp),
            color = accent, trackColor = colors.surfaceVariant,
        )
    }
}

@Composable
private fun RecordSleeve(reduceMotion: Boolean, modifier: Modifier, cover: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val accent = LocalDesignTokens.current.brandAccent(colors.background)
    val reveal = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (!reduceMotion) reveal.animateTo(1f, tween(760, easing = FastOutSlowInEasing))
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth / 1.56f, maxHeight * .88f)
            Canvas(Modifier.fillMaxSize()) {
                val glow = side.toPx() * .78f
                drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = .21f), Color.Transparent),
                    center, glow), glow)
            }
            Canvas(Modifier.size(side * .96f).graphicsLayer {
                translationX = side.toPx() * (.5f * reveal.value - .2f)
                rotationZ = 72f * reveal.value
            }) {
                val radius = size.minDimension / 2
                drawCircle(Brush.sweepGradient(listOf(Color(0xFF16151C), Color(0xFF494650),
                    Color(0xFF101015), Color(0xFF211F28), Color(0xFF514C59), Color(0xFF16151C))), radius)
                repeat(22) { ring ->
                    drawCircle(Color.White.copy(alpha = if (ring % 5 == 0) .22f else .09f),
                        radius * (.37f + ring * .029f), style = Stroke(.7.dp.toPx()))
                }
                drawCircle(accent, radius * .34f)
                drawCircle(Color.Black, radius * .045f)
            }
            Box(Modifier.size(side).graphicsLayer {
                translationX = -side.toPx() * .23f
                rotationZ = -6f + (1f - reveal.value) * 7f
                translationY = (1f - reveal.value) * side.toPx() * .08f
                shape = RoundedCornerShape(10.dp)
                shadowElevation = 8.dp.toPx()
                clip = true
            }.background(Brush.verticalGradient(listOf(Color(0xFF251B49),
                lerp(Color(0xFFDA527C), accent, .36f), Color(0xFFFFBC78)))),
                contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    drawCircle(Color(0xFFFFE3AF), w * .22f, Offset(w * .61f, w * .46f))
                    repeat(5) { layer ->
                        val y = w * (.52f + layer * .09f)
                        val bend = w * (if (layer % 2 == 0) .19f else -.17f)
                        val ridge = Path().apply {
                            moveTo(0f, y)
                            cubicTo(w * .32f, y - bend, w * .68f, y + bend, w, y - .08f * w)
                            lineTo(w, w)
                            lineTo(0f, w)
                            close()
                        }
                        drawPath(ridge, lerp(Color(0xFFC25474), Color(0xFF16132F), layer / 4f))
                    }
                }
                if (cover) {
                    moe.susil.sonora.ui.screens.SonoraMascot(
                        Modifier.align(Alignment.BottomEnd).size(side * .86f).graphicsLayer {
                            translationY = (1f - reveal.value) * size.height * .12f
                        })
                }
                Image(sharedPainter(Res.drawable.ic_sonora_logo), null,
                    Modifier.align(Alignment.TopStart).padding(side * .075f).size(side * .16f),
                    colorFilter = ColorFilter.tint(Color.White))
            }
        }
    }
}

@Composable
internal fun AuraPass(
    name: String, portrait: String?, reduce: Boolean, silverDefault: Boolean, modifier: Modifier = Modifier,
    capture: androidx.compose.ui.graphics.layer.GraphicsLayer? = null,
    finish: MutableState<Boolean>? = null,
    onAssembled: (() -> Unit)? = null,
    onOpen: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val taste by MusicTastePreferences.state.collectAsStateWithLifecycle()
    val samples = remember(name, taste) { auraSamples(soundprintSamples(name.ifBlank { "Sonora" }), taste) }

    val listener = if (name.isBlank()) stringResource(R.string.pass_wordmark) else name.trim()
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
        val layers: List<AuraLayer?> = if (settled) listOf(null) else AuraLayer.entries
        for (layer in layers) {
            Canvas(Modifier.matchParentSize().graphicsLayer {
                val p = when (layer) {
                    AuraLayer.NAME -> auraStage(assembly.value, .10f)
                    AuraLayer.PORTRAIT -> auraStage(assembly.value, .25f)
                    AuraLayer.WAVE -> auraStage(assembly.value, .40f)
                    AuraLayer.SERIAL -> auraStage(assembly.value, .58f)
                    else -> 1f
                }
                alpha = p
                translationX = if (layer == AuraLayer.NAME) (p - 1f) * 24.dp.toPx() else 0f
                translationY = (1f - p) * (if (layer == AuraLayer.PORTRAIT) -18.dp.toPx() else 10.dp.toPx())
            }) {
                drawIntoCanvas {
                    val c = it.nativeCanvas
                    c.save()
                    c.scale(size.width / SOUNDPRINT_CARD_WIDTH, size.height / SOUNDPRINT_CARD_HEIGHT)
                    drawAuraPlate(c, context, listener, caption, detail, tagline, samples, silver, null, layer)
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
            val sweep = .5f - .72f * kotlin.math.cos(phase.value * 2f * PI).toFloat()
            val x = size.width * (sweep + reflection.floatValue / 60f)
            translate(left = x - 130f) {
                drawRect(sheen, topLeft = Offset(-size.height, 0f),
                    size = androidx.compose.ui.geometry.Size(size.height + 300f, size.height))
            }
        }
    }
}

// Local cover art for empty slots. Artist images paint over these as they load.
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

@Composable
private fun AppearancePage(name: String, taste: MusicTaste, reduce: Boolean, active: Boolean) {
    val style by AppSettings.designStyle.collectAsStateWithLifecycle()
    val mode by AppSettings.themeMode.collectAsStateWithLifecycle()
    var library by rememberSaveable { mutableStateOf(false) }
    val previewArtists = remember(taste.artists) { taste.artists.take(3) }
    val styles = DesignStyle.entries
    val pager = rememberPagerState(initialPage = styles.indexOf(style)) { styles.size }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val accent = LocalDesignTokens.current.brandAccent(colors.background)
    val haptics = rememberHaptics()
    LaunchedEffect(pager.settledPage, active) {
        val choice = styles[pager.settledPage]
        if (active && choice != style) {
            AppSettings.setDesignStyle(choice)
            haptics.play(Haptic.Select)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
        Text(voiceText(VoiceLine.SETUP_APPEARANCE, stringResource(R.string.appearance)), style = editorialHeading(29, 34, FontWeight.SemiBold),
            textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        HorizontalPager(state = pager, userScrollEnabled = active,
            contentPadding = PaddingValues(horizontal = 6.dp), pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth()) { index ->
            val option = styles[index]
            val brutal = option == DesignStyle.BRUTALIST
            val material = option == DesignStyle.MATERIAL_YOU
            val shape = RoundedCornerShape(if (brutal) 0.dp else if (material) 28.dp else 20.dp)
            val ink = if (material) colors.onSecondaryContainer else colors.onSurface
            val surface by androidx.compose.animation.animateColorAsState(
                if (material) colors.secondaryContainer else colors.surfaceContainer,
                animationSpec = if (reduce) snap() else tween(230), label = "Preview surface")
            Surface(shape = shape, color = surface,
                contentColor = ink, border = BorderStroke(if (brutal) 2.dp else 1.dp,
                    if (brutal) ink else colors.outlineVariant),
                modifier = Modifier.fillMaxWidth().graphicsLayer {
                    val distance = if (reduce) 0f else kotlin.math.abs(
                        pager.currentPage - index + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                    scaleX = 1f - distance * .06f
                    scaleY = scaleX
                    alpha = 1f - distance * .22f
                }) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(if (library) R.string.setup_library else R.string.setup_home).let { if (brutal) it.uppercase() else it },
                            style = if (option == DesignStyle.MIDNIGHT) OnboardingType.display(26, 32, weight = FontWeight.Bold)
                                else MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(name.trim(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(.42f), textAlign = TextAlign.End)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(if (library) R.string.artists else R.string.speed_dial),
                            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (library) Text(taste.artists.size.toString(), style = MaterialTheme.typography.labelLarge)
                    }
                    androidx.compose.animation.Crossfade(library,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 92.dp),
                        animationSpec = if (reduce) snap() else tween(180), label = "Preview destination") { saved ->
                        if (saved) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (previewArtists.isEmpty()) {
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        moe.susil.sonora.ui.screens.SonoraMascot(Modifier.size(68.dp))
                                        Text(voiceText(VoiceLine.LIBRARY_NO_ARTISTS, stringResource(R.string.library_no_artists)),
                                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    }
                                }
                                previewArtists.forEach { artist ->
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        val url = artist.artwork ?: moe.susil.sonora.data.ArtistPortraits.cached(artist.id)
                                        Box(Modifier.size(38.dp).clip(if (brutal) RoundedCornerShape(0.dp) else CircleShape).background(colors.primaryContainer),
                                            contentAlignment = Alignment.Center) {
                                            Text(artist.name.take(1), color = colors.onPrimaryContainer)
                                            if (!url.isNullOrBlank()) AsyncImage(
                                                model = moe.susil.sonora.ui.home.rememberTileArtwork(url),
                                                contentDescription = null, contentScale = ContentScale.Crop,
                                                modifier = Modifier.matchParentSize())
                                        }
                                        Text(artist.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.titleSmall)
                                    }
                                }
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                repeat(3) { slot ->
                                    val artist = previewArtists.getOrNull(slot)
                                    val art = artist?.artwork ?: artist?.let { moe.susil.sonora.data.ArtistPortraits.cached(it.id) }
                                    val tile = if (material) CircleShape else RoundedCornerShape(if (brutal) 0.dp else 12.dp)
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.widthIn(max = 100.dp).fillMaxWidth().aspectRatio(1f)
                                            .clip(tile).previewCover(slot)) {
                                            if (!art.isNullOrBlank()) AsyncImage(
                                                model = moe.susil.sonora.ui.home.rememberTileArtwork(art),
                                                contentDescription = null, contentScale = ContentScale.Crop,
                                                modifier = Modifier.matchParentSize())
                                        }
                                        val label = artist?.name ?: taste.languages.elementAtOrNull(slot)?.nativeLabel
                                            ?: stringResource(when (slot) {
                                                0 -> R.string.home_dial_feed
                                                1 -> R.string.radio
                                                else -> R.string.replay
                                            })
                                        Text(if (brutal) label.uppercase() else label,
                                            style = MaterialTheme.typography.labelMedium, maxLines = 1,
                                            textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().background(ink.copy(alpha = .06f), shape).padding(3.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf(R.string.setup_home, R.string.setup_library).forEachIndexed { tab, label ->
                            val selected = library == (tab == 1)
                            val highlight by androidx.compose.animation.animateColorAsState(
                                if (selected) ink else Color.Transparent,
                                animationSpec = if (reduce) snap() else tween(160), label = "Preview tab")
                            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(shape)
                                .background(highlight)
                                .selectable(selected, enabled = active, role = Role.Tab, onClick = {
                                    if (!selected) {
                                        library = tab == 1
                                        haptics.play(Haptic.Select)
                                    }
                                }), contentAlignment = Alignment.Center) {
                                Text(stringResource(label), color = if (selected) surface else ink, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            styles.forEachIndexed { index, option ->
                val selected = pager.currentPage == index
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .background(if (selected) accent.copy(alpha = .13f) else Color.Transparent)
                    .selectable(selected, enabled = active, role = Role.RadioButton,
                    onClick = { scope.launch {
                        if (reduce) pager.scrollToPage(index) else pager.animateScrollToPage(index)
                    } }).heightIn(min = 48.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Text(option.label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                        color = if (selected) colors.onBackground else colors.onSurfaceVariant)
                    if (selected) Box(Modifier.padding(top = 4.dp).size(18.dp, 2.dp)
                        .background(accent, CircleShape))
                }
            }
        }
        Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ThemeMode.entries.forEach { option ->
                val selected = mode == option
                Column(Modifier.weight(1f).selectable(selected, enabled = active, role = Role.RadioButton,
                    onClick = { AppSettings.setThemeMode(option); haptics.play(Haptic.Select) }).padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Canvas(Modifier.size(42.dp)) {
                        val r = size.minDimension / 2 - 4.dp.toPx()
                        drawCircle(when (option) {
                            ThemeMode.SYSTEM, ThemeMode.LIGHT -> Color.White
                            ThemeMode.DARK -> Color(0xFF393843)
                            ThemeMode.AMOLED -> Color.Black
                        }, r)
                        if (option == ThemeMode.SYSTEM) drawArc(Color(0xFF393843), -90f, 180f, true,
                            topLeft = Offset(center.x - r, center.y - r),
                            size = androidx.compose.ui.geometry.Size(2*r, 2*r))
                        drawCircle(if (selected) accent else colors.outline, r + 3.dp.toPx(),
                            style = Stroke(if (selected) 2.dp.toPx() else 1.dp.toPx()))
                    }
                    Text(stringResource(when (option) {
                        ThemeMode.SYSTEM -> R.string.system
                        ThemeMode.LIGHT -> R.string.light
                        ThemeMode.DARK -> R.string.dark
                        ThemeMode.AMOLED -> R.string.amoled
                    }), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
