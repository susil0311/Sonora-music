package moe.susil.sonora.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.key
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource as androidPainterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.susil.sonora.R
import moe.susil.sonora.sharedui.resources.Res
import moe.susil.sonora.sharedui.resources.ic_sonora_logo
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.icons.SonoraIcons
import org.jetbrains.compose.resources.painterResource

private val TicketShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
private val StubShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
private val FieldShape = RoundedCornerShape(14.dp)
private val ButtonShape = RoundedCornerShape(16.dp)

/**
 * Entrance progress for the first-open choreography. Owned by the screen, so it plays once and is
 * not replayed when the listener comes back from TRACK 02.
 */
internal class FirstTrackIntro(initial: Float) {
    val vinyl = Animatable(initial)
    val headline = Animatable(initial)
    val accent = Animatable(initial)
    /** Degrees the record is nudged while TRACK 01 slides away; eased back on return. */
    val turn = Animatable(0f)

    suspend fun play() = coroutineScope {
        launch { delay(80); vinyl.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
        launch { headline.animateTo(1f, tween(330, easing = LinearOutSlowInEasing)) }
        launch { delay(50); accent.animateTo(1f, tween(330, easing = LinearOutSlowInEasing)) }
    }

    suspend fun finish() {
        vinyl.snapTo(1f); headline.snapTo(1f); accent.snapTo(1f)
    }
}

/**
 * The shared pass: one header and one ticket surface for both tracks. Only the body and the stub
 * change. Both faces share the taller body and stub so the perforation stays in place.
 */
@Composable
internal fun FirstTrackTicket(
    welcomed: Boolean,
    name: String,
    skipName: Boolean,
    signedIn: Boolean,
    connecting: Boolean,
    interactive: Boolean,
    reduceMotion: Boolean,
    intro: FirstTrackIntro,
    tearProgress: () -> Float,
    onNameChange: (String) -> Unit,
    onClaim: () -> Unit,
    onConnect: () -> Unit,
    onComplete: () -> Unit,
) {
    val claimReveal = remember { BringIntoViewRequester() }
    var emptyAttempts by remember { mutableStateOf(0) }
    // IME Next and the main action follow the same validation path.
    val claim: () -> Unit = {
        if (name.isBlank()) emptyAttempts++ else onClaim()
    }
    val flip by animateFloatAsState(
        if (welcomed) 1f else 0f, if (reduceMotion) snap() else tween(380), label = "passTurn",
    )
    Column(Modifier.fillMaxWidth().graphicsLayer {
        val arc = 4f * flip * (1f - flip)
        rotationY = -12f * arc
        cameraDistance = 24.dp.toPx()
        scaleY = 1f - 0.025f * arc
    }) {
        Column(
            Modifier.fillMaxWidth()
                .shadow(
                    4.dp, TicketShape,
                    ambientColor = Color(0x33000000), spotColor = Color(0x40000000),
                )
                .clip(TicketShape).background(OnboardingColors.Paper).paperGrain()
                .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 14.dp),
        ) {
            TicketHeader(welcomed, reduceMotion)
            Spacer(Modifier.height(16.dp))
            PassFaces(welcomed, { flip }) { second ->
                if (second) {
                    // Keep the measurement copy silent. Start its effects only on entry.
                    key(welcomed) {
                        TrackTwoContent(onboardingNameToSave(name, skipName).orEmpty(), reduceMotion || !welcomed)
                    }
                } else {
                    TrackOneContent(name, interactive && !welcomed, reduceMotion, intro, claimReveal, emptyAttempts, onNameChange, claim)
                }
            }
        }
        TicketPerforation({ intro.vinyl.value }, tearProgress)
        Column(
            Modifier.fillMaxWidth().graphicsLayer {
                val separation = ((tearProgress() - 0.15f) / 0.85f).coerceIn(0f, 1f)
                translationY = 58.dp.toPx() * separation * separation
                rotationZ = 5f * separation
                alpha = 1f - separation
            }.clip(StubShape).background(OnboardingColors.Stub).paperGrain()
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 18.dp),
        ) {
            PassFaces(welcomed, { flip }, alignTop = true) { showWelcome ->
                val live = interactive && showWelcome == welcomed
                if (showWelcome) {
                    TrackTwoStub(signedIn, connecting, live, reduceMotion, onConnect, onComplete)
                } else {
                    TrackOneStub(name.trim(), live, reduceMotion, claimReveal, claim, onSkip = onClaim)
                }
            }
        }
    }
}

/** Only place the visible face. Hidden controls cannot take touches or accessibility focus. */
@Composable
private fun PassFaces(
    welcomed: Boolean,
    progress: () -> Float,
    alignTop: Boolean = false,
    content: @Composable (Boolean) -> Unit,
) {
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            repeat(2) { index ->
                val second = index == 1
                Box(if (second == welcomed) Modifier else Modifier.clearAndSetSemantics { }) {
                    content(second)
                }
            }
        },
    ) { children, constraints ->
        val faces = children.map { it.measure(constraints.copy(minHeight = 0)) }
        val height = faces.maxOf { it.height }
        layout(constraints.maxWidth, height) {
            val turn = progress()
            val second = turn >= 0.5f
            val face = faces[if (second) 1 else 0]
            val visibility = kotlin.math.abs(2f * turn - 1f)
            face.placeRelativeWithLayer(0, if (alignTop) 0 else (height - face.height) / 2) {
                alpha = visibility
                translationX = (if (second) 1f else -1f) * (1f - visibility) * 20.dp.toPx()
            }
        }
    }
}

@Composable
private fun TicketHeader(welcome: Boolean, reduceMotion: Boolean) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(Res.drawable.ic_sonora_logo), null, Modifier.size(44.dp))
        Column(Modifier.weight(1f)) {
            Text(
                buildAnnotatedString {
                    append(stringResource(R.string.pass_wordmark))
                    withStyle(SpanStyle(color = OnboardingColors.Cherry)) { append(".") }
                },
                style = OnboardingType.ui(24, FontWeight.ExtraBold, 27, (-0.5).sp),
                color = OnboardingColors.Ink, maxLines = 1,
            )
            Text(
                stringResource(R.string.pass_access),
                style = OnboardingType.mono(9, letterSpacing = 0.4.sp),
                color = OnboardingColors.Cherry, maxLines = 1,
            )
        }
        TrackIndicator(welcome, reduceMotion)
    }
}

@Composable
private fun TrackIndicator(welcome: Boolean, reduceMotion: Boolean) {
    val description = stringResource(R.string.pass_step_description, if (welcome) 2 else 1)
    Column(
        Modifier.clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.End,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.pass_track_word) + " ",
                style = OnboardingType.mono(10, FontWeight.Bold, 0.4.sp), color = OnboardingColors.Secondary,
                maxLines = 1, softWrap = false,
            )
            AnimatedContent(
                targetState = welcome,
                transitionSpec = {
                    if (reduceMotion) {
                        (EnterTransition.None togetherWith ExitTransition.None).using(null)
                    } else {
                        val dir = if (targetState) 1 else -1
                        (fadeIn(tween(235)) + slideInVertically(tween(235)) { dir * it / 2 }) togetherWith
                            (fadeOut(tween(150)) + slideOutVertically(tween(235)) { -dir * it / 2 })
                    }
                },
                modifier = Modifier.clipToBounds(),
                label = "trackNumber",
            ) { second ->
                Text(
                    stringResource(if (second) R.string.pass_track_two else R.string.pass_track_one),
                    style = OnboardingType.mono(11, FontWeight.Bold, 0.4.sp), color = OnboardingColors.Cherry,
                    maxLines = 1, softWrap = false,
                )
            }
        }
        Spacer(
            Modifier.padding(top = 3.dp).width(26.dp).height(1.5.dp)
                .background(OnboardingColors.Cherry.copy(alpha = 0.35f), CircleShape),
        )
    }
}

@Composable
private fun TrackOneContent(
    name: String,
    interactive: Boolean,
    reduceMotion: Boolean,
    intro: FirstTrackIntro,
    claimReveal: BringIntoViewRequester,
    emptyAttempts: Int,
    onNameChange: (String) -> Unit,
    onClaim: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fontScale = LocalDensity.current.fontScale
            val vinyl = ((maxWidth - 184.dp * fontScale) / 0.62f).coerceIn(46.dp, 120.dp)
            if (maxWidth >= 160.dp) {
                VinylRecordArtwork(
                    vinyl, { intro.vinyl.value }, Modifier.matchParentSize(),
                    style = VinylStyle.SideA, turn = { intro.turn.value },
                )
            }
            Column(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.semantics(mergeDescendants = true) { heading() },
                ) {
                    Text(
                        stringResource(R.string.pass_claim_headline_lead),
                        style = OnboardingType.display(32, 38), color = OnboardingColors.Ink,
                        modifier = Modifier.graphicsLayer {
                            val p = intro.headline.value
                            alpha = p; translationY = 10.dp.toPx() * (1f - p)
                        },
                    )
                    Text(
                        stringResource(R.string.pass_claim_headline_accent),
                        style = OnboardingType.display(34, 38, italic = true), color = OnboardingColors.Cherry,
                        modifier = Modifier.graphicsLayer {
                            val p = intro.accent.value
                            alpha = p; translationY = 10.dp.toPx() * (1f - p)
                        },
                    )
                }
                Text(
                    stringResource(R.string.pass_claim_subtitle),
                    style = OnboardingType.ui(14, FontWeight.Medium, 19), color = OnboardingColors.Secondary,
                    modifier = Modifier.padding(top = 7.dp),
                )
            }
        }
        ListenerNameField(name, interactive, reduceMotion, claimReveal, emptyAttempts, onNameChange, onClaim)
        DecorativeAudioWaveform()
    }
}

@Composable
private fun ListenerNameField(
    name: String,
    enabled: Boolean,
    reduceMotion: Boolean,
    claimReveal: BringIntoViewRequester,
    emptyAttempts: Int,
    onNameChange: (String) -> Unit,
    onClaim: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val ime = LocalSoftwareKeyboardController.current
    val shake = remember { Animatable(0f) }
    LaunchedEffect(emptyAttempts) {
        if (emptyAttempts == 0 || !enabled || name.isNotBlank()) return@LaunchedEffect
        focus.requestFocus()
        ime?.show()
        if (!reduceMotion) {
            shake.snapTo(0f)
            for (x in listOf(-6f, 5f, -4f, 2f, 0f)) shake.animateTo(x, tween(48))
        }
    }
    val reveal = remember { BringIntoViewRequester() }
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime.getBottom(density)
    LaunchedEffect(focused, keyboard, enabled) {
        if (focused && enabled && keyboard > 0) {
            // Wait for the IME resize, then reveal the action below the field where space allows.
            delay(80)
            claimReveal.bringIntoView()
            // On short landscape screens the field takes priority. IME Next still works.
            reveal.bringIntoView()
        }
    }
    val colorSpec = if (reduceMotion) snap<Color>() else tween<Color>(180)
    val border by animateColorAsState(
        if (focused) OnboardingColors.Cherry else OnboardingColors.FieldBorder, colorSpec, label = "nameBorder",
    )
    val label = stringResource(R.string.pass_name_label)
    val inputStyle = OnboardingType.ui(16, FontWeight.Medium).copy(color = OnboardingColors.Ink)
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            label,
            style = OnboardingType.ui(11, FontWeight.SemiBold, 16, 0.5.sp),
            color = if (focused) OnboardingColors.Cherry else OnboardingColors.Cherry.copy(alpha = 0.85f),
        )
        BasicTextField(
            value = name, onValueChange = onNameChange, enabled = enabled, singleLine = true,
            textStyle = inputStyle, cursorBrush = SolidColor(OnboardingColors.Cherry),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words, autoCorrectEnabled = false, imeAction = ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(onNext = { onClaim() }, onDone = { onClaim() }),
            modifier = Modifier.fillMaxWidth().bringIntoViewRequester(reveal)
                .focusRequester(focus)
                .graphicsLayer { translationX = shake.value.dp.toPx() }
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = label },
            decorationBox = { field ->
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 54.dp)
                    .shadow(if (focused) 5.dp else 0.dp, FieldShape,
                        ambientColor = OnboardingColors.Cherry, spotColor = OnboardingColors.Cherry)
                    .clip(FieldShape)
                        .background(OnboardingColors.Field)
                        .border(if (focused) 1.5.dp else 1.dp, border, FieldShape)
                        .padding(horizontal = 15.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (name.isEmpty()) {
                        Text(
                            stringResource(R.string.pass_name_placeholder),
                            style = OnboardingType.ui(15, FontWeight.Normal), color = OnboardingColors.Muted,
                        )
                    }
                    field()
                }
            },
        )
        Text(
            stringResource(R.string.pass_name_help),
            style = OnboardingType.ui(12, FontWeight.Normal, 18), color = OnboardingColors.Secondary,
            modifier = Modifier.padding(top = 1.dp),
        )
    }
}

@Composable
private fun TrackTwoContent(name: String, reduceMotion: Boolean) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fontScale = LocalDensity.current.fontScale
            val vinyl = ((maxWidth - 180.dp * fontScale) / 0.62f).coerceIn(44.dp, 104.dp)
            if (maxWidth >= 160.dp) {
                val reveal = remember { Animatable(if (reduceMotion) 1f else 0f) }
                LaunchedEffect(reduceMotion) {
                    if (reduceMotion) reveal.snapTo(1f)
                    else if (reveal.value < 1f) {
                        delay(140)
                        reveal.animateTo(1f, tween(460, easing = FastOutSlowInEasing))
                    }
                }
                VinylRecordArtwork(
                    vinyl, { reveal.value }, Modifier.matchParentSize(), style = VinylStyle.SideB,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AccessGrantedStamp(reduceMotion)
                PersonalizedWelcome(name, reduceMotion)
            }
        }
        CreatorNote(reduceMotion)
    }
}

@Composable
private fun PersonalizedWelcome(name: String, reduceMotion: Boolean) {
    val progress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) progress.snapTo(1f)
        else if (progress.value < 1f) {
            delay(150)
            progress.animateTo(1f, tween(330, easing = LinearOutSlowInEasing))
        }
    }
    Column(
        Modifier.fillMaxWidth().graphicsLayer {
            alpha = progress.value
            translationY = 9.dp.toPx() * (1f - progress.value)
        },
    ) {
        Column(Modifier.semantics(mergeDescendants = true) { heading(); liveRegion = LiveRegionMode.Polite }) {
            if (name.isBlank()) {
                Text(
                    stringResource(R.string.pass_welcome_fallback),
                    style = OnboardingType.display(31, 38), color = OnboardingColors.Ink,
                )
            } else {
                Text(
                    stringResource(R.string.pass_welcome_prefix),
                    style = OnboardingType.display(31, 38), color = OnboardingColors.Ink,
                )
                val greeting = stringResource(R.string.pass_welcome_name, name)
                val measurer = rememberTextMeasurer()
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val width = constraints.maxWidth
                    val style = remember(greeting, width, measurer) {
                        listOf(36, 33, 30, 27).map { OnboardingType.display(it, it + 5, italic = true) }
                            .firstOrNull {
                                measurer.measure(greeting, style = it, constraints = Constraints(maxWidth = width))
                                    .lineCount <= 2
                            } ?: OnboardingType.display(26, 31, italic = true)
                    }
                    Text(
                        greeting,
                        modifier = Modifier.graphicsLayer {
                            alpha = ((progress.value - 0.28f) / 0.72f).coerceIn(0f, 1f)
                        },
                        style = style, color = OnboardingColors.Cherry,
                    )
                }
            }
        }
        Text(
            stringResource(R.string.pass_welcome_subtitle),
            style = OnboardingType.ui(14, FontWeight.Medium, 19), color = OnboardingColors.Secondary,
            modifier = Modifier.padding(top = 7.dp),
        )
    }
}

@Composable
private fun AccessGrantedStamp(reduceMotion: Boolean) {
    val progress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val haptics = rememberHaptics()
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) progress.snapTo(1f)
        else if (progress.value < 1f) {
            delay(170)
            progress.animateTo(0.76f, tween(220, easing = FastOutSlowInEasing))
            haptics.play(Haptic.Tap)
            progress.animateTo(1f, tween(100, easing = LinearOutSlowInEasing))
        }
    }
    Row(
        Modifier.graphicsLayer {
            val p = progress.value
            val scale = if (p < 0.76f) 1.24f - 0.30f * p / 0.76f else 0.94f + (p - 0.76f) * 0.25f
            scaleX = scale
            scaleY = scale
            alpha = p
            rotationZ = -10f + 5f * p
        }.border(1.2.dp, OnboardingColors.Cherry, RoundedCornerShape(5.dp))
            .padding(horizontal = 11.dp, vertical = 5.5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.pass_granted),
            style = OnboardingType.mono(11, FontWeight.Bold), color = OnboardingColors.Cherry,
        )
        Icon(SonoraIcons.Check, null, tint = OnboardingColors.Cherry, modifier = Modifier.size(13.dp))
    }
}

@Composable
private fun CreatorNote(reduceMotion: Boolean) {
    val signature = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val handwriting = remember { FontFamily(Font(R.font.sessions_caveat)) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) signature.snapTo(1f)
        else if (signature.value < 1f) {
            delay(460)
            signature.animateTo(1f, tween(650, easing = LinearOutSlowInEasing))
        }
    }
    val progress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) progress.snapTo(1f)
        else if (progress.value < 1f) {
            delay(230)
            progress.animateTo(1f, tween(240, easing = LinearOutSlowInEasing))
        }
    }
    Column(
        Modifier.fillMaxWidth().graphicsLayer {
            alpha = progress.value
            translationY = 6.dp.toPx() * (1f - progress.value)
        },
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(R.string.pass_creator_label),
                style = OnboardingType.mono(10, FontWeight.Bold, 0.4.sp), color = OnboardingColors.Cherry,
            )
            Spacer(Modifier.weight(1f).height(1.dp).background(OnboardingColors.Line))
        }
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                stringResource(R.string.pass_creator_note_lead),
                style = OnboardingType.ui(13, FontWeight.Medium, 20), color = OnboardingColors.Ink,
            )
            Text(
                stringResource(R.string.pass_creator_note_close),
                style = OnboardingType.ui(13, FontWeight.Medium, 20), color = OnboardingColors.Ink,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(
                androidPainterResource(R.drawable.developer_avatar), null,
                Modifier.size(40.dp).clip(CircleShape), contentScale = ContentScale.Crop,
            )
            Column {
                Text(
                    stringResource(R.string.pass_signature),
                    style = OnboardingType.ui(26, FontWeight.Normal, 32).copy(fontFamily = handwriting),
                    color = OnboardingColors.Cherry,
                    modifier = Modifier.drawWithContent {
                        clipRect(right = size.width * signature.value) { this@drawWithContent.drawContent() }
                    },
                )
                Text(
                    stringResource(R.string.pass_creator_role),
                    style = OnboardingType.ui(12, FontWeight.Normal, 16), color = OnboardingColors.Secondary,
                )
            }
        }
    }
}

@Composable
private fun TrackOneStub(
    name: String,
    live: Boolean,
    reduceMotion: Boolean,
    claimReveal: BringIntoViewRequester,
    onClaim: () -> Unit,
    onSkip: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().bringIntoViewRequester(claimReveal)) {
            OnboardingPrimaryButton(
                stringResource(R.string.pass_claim), live, reduceMotion, onClaim,
                muted = name.isBlank(),
            )
        }
        if (name.isBlank()) {
            OnboardingSecondaryButton(stringResource(R.string.pass_skip), live, reduceMotion, onSkip)
        }
        Text(
            if (name.isBlank()) stringResource(R.string.pass_side_a) else stringResource(R.string.pass_preview, name),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics { },
            style = OnboardingType.mono(9, letterSpacing = 1.sp),
            color = OnboardingColors.Cherry.copy(alpha = 0.85f), textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TrackTwoStub(
    signedIn: Boolean,
    connecting: Boolean,
    live: Boolean,
    reduceMotion: Boolean,
    onConnect: () -> Unit,
    onComplete: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (signedIn && !connecting) {
            OnboardingPrimaryButton(stringResource(R.string.pass_start), live, reduceMotion, onComplete)
        } else {
            OnboardingPrimaryButton(stringResource(R.string.pass_start), live && !connecting, reduceMotion, onComplete)
            Spacer(Modifier.height(8.dp))
            OnboardingPrimaryButton(
                stringResource(R.string.onboarding_connect_music), live && !connecting, reduceMotion, onConnect,
                provider = true, loading = connecting,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                stringResource(R.string.pass_optional),
                style = OnboardingType.ui(11, FontWeight.Normal, 15), color = OnboardingColors.Secondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Perforated seam. The notches are real cut-outs, so the animated background shows through. */
@Composable
private fun TicketPerforation(entrance: () -> Float, tearProgress: () -> Float) {
    Spacer(
        Modifier.fillMaxWidth().height(22.dp).drawWithCache {
            val y = size.height / 2f
            val notch = 9.dp.toPx()
            val holes = Path().apply {
                addOval(Rect(Offset(0f, y), notch))
                addOval(Rect(Offset(size.width, y), notch))
            }
            val inset = notch + 6.dp.toPx()
            val dashes = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
            onDrawBehind {
                val tear = tearProgress()
                val highlight = (tear / 0.15f).coerceIn(0f, 1f)
                val separation = ((tear - 0.15f) / 0.85f).coerceIn(0f, 1f)
                clipPath(holes, ClipOp.Difference) {
                    drawRect(OnboardingColors.Stub, alpha = 1f - separation)
                    drawRect(OnboardingColors.Paper, size = Size(size.width, y))
                    drawLine(
                        lerp(OnboardingColors.Perforation, OnboardingColors.Cherry, highlight),
                        Offset(inset + (size.width - 2f * inset) * separation, y), Offset(inset + (size.width - 2f * inset) * maxOf(entrance(), separation), y),
                        strokeWidth = (1f + highlight * 0.45f).dp.toPx(), pathEffect = dashes,
                    )
                }
            }
        },
    )
}

@Composable
private fun OnboardingPrimaryButton(
    label: String,
    enabled: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    provider: Boolean = false,
    loading: Boolean = false,
    muted: Boolean = false,
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val active = (enabled && !muted) || loading
    val scale by animateFloatAsState(
        if (active && pressed) 0.98f else 1f,
        if (reduceMotion) snap() else tween(if (pressed) 90 else 140), label = "passPress",
    )
    val fillSpec = if (reduceMotion) snap<Color>() else tween<Color>(210)
    // Subtle tonal gradient (top-left lighter, bottom-right deeper); flat when disabled or pressed.
    val fillTop by animateColorAsState(
        when { !active -> OnboardingColors.DisabledFill; pressed -> Color(0xFF7F2238); else -> Color(0xFFA1324D) },
        fillSpec, label = "passFillTop",
    )
    val fillMid by animateColorAsState(
        when { !active -> OnboardingColors.DisabledFill; pressed -> OnboardingColors.DeepCherry; else -> OnboardingColors.Cherry },
        fillSpec, label = "passFillMid",
    )
    val fillEnd by animateColorAsState(
        when { !active -> OnboardingColors.DisabledFill; pressed -> Color(0xFF681A2E); else -> Color(0xFF822039) },
        fillSpec, label = "passFillEnd",
    )
    val ink by animateColorAsState(
        if (!active) OnboardingColors.DisabledText else if (provider) OnboardingColors.Cherry else OnboardingColors.ButtonText,
        if (reduceMotion) snap() else tween(210), label = "passButtonInk",
    )
    // Arrow nudge plays once when the button turns valid, never per keystroke.
    val nudge = remember { Animatable(0f) }
    var wasEnabled by remember { mutableStateOf(active) }
    LaunchedEffect(active) {
        if (active && !wasEnabled && !reduceMotion) {
            nudge.animateTo(3f, tween(100))
            nudge.animateTo(0f, tween(110))
        }
        wasEnabled = active
    }
    val connecting = stringResource(R.string.pass_connecting)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(ButtonShape)
            .then(
                if (provider) Modifier.border(1.dp, ink.copy(alpha = 0.55f), ButtonShape)
                else Modifier.background(Brush.linearGradient(listOf(fillTop, fillMid, fillEnd)))
            )
            .clickable(
                enabled = enabled && !loading, interactionSource = interactions,
                indication = androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick,
            )
            .semantics { if (loading) { stateDescription = connecting; liveRegion = LiveRegionMode.Polite } }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(18.dp), color = ink, strokeWidth = 2.dp)
        } else if (provider) {
            Icon(androidPainterResource(R.drawable.ic_onboarding_youtube_music), null, Modifier.size(20.dp), tint = ink)
        }
        Text(
            label, Modifier.weight(1f, fill = false),
            style = OnboardingType.ui(15, FontWeight.SemiBold, 20), color = ink, textAlign = TextAlign.Center,
        )
        if (!loading && !provider) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowForward, null, tint = ink,
                modifier = Modifier.size(20.dp).offset { IntOffset(nudge.value.dp.roundToPx(), 0) },
            )
        }
    }
}

@Composable
private fun OnboardingSecondaryButton(label: String, enabled: Boolean, reduceMotion: Boolean, onClick: () -> Unit) {
    val ink by animateColorAsState(
        if (enabled) OnboardingColors.Cherry else OnboardingColors.DisabledText,
        if (reduceMotion) snap() else tween(210), label = "passSecondaryInk",
    )
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(ButtonShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = OnboardingType.ui(14, FontWeight.SemiBold, 18), color = ink, textAlign = TextAlign.Center)
    }
}

/** Sits outside the ticket so the header stays balanced; shown on TRACK 02 only. */
@Composable
internal fun OnboardingBackButton(visible: Boolean, enabled: Boolean, reduceMotion: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val alpha by animateFloatAsState(
        if (visible) 1f else 0f, if (reduceMotion) snap() else tween(200), label = "backAlpha",
    )
    if (alpha <= 0f) return
    Box(
        modifier.size(48.dp).graphicsLayer { this.alpha = alpha }.clip(CircleShape)
            .clickable(enabled = enabled && visible, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(38.dp).background(OnboardingColors.Paper.copy(alpha = 0.08f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.pass_edit_name),
                tint = OnboardingColors.Paper, modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun PassProgress(welcome: Boolean, reduceMotion: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier.clearAndSetSemantics { },
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(2) { index ->
            val active = welcome == (index == 1)
            val width by animateDpAsState(
                if (active) 20.dp else 6.dp, if (reduceMotion) snap() else tween(250), label = "passStepWidth",
            )
            val color by animateColorAsState(
                if (active) OnboardingColors.Paper else OnboardingColors.Paper.copy(alpha = 0.30f),
                if (reduceMotion) snap() else tween(250), label = "passStepColor",
            )
            Spacer(Modifier.width(width).height(5.dp).background(color, CircleShape))
        }
    }
}
