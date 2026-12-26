package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.theme.MidnightTokens
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.lerp
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.ui.theme.rememberArtworkPalette
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import moe.susil.sonora.ui.theme.brutalistHardShadow
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.data.settings.AppSettings
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.susil.sonora.R
import moe.susil.sonora.data.listentogether.ListenTogether
import moe.susil.sonora.data.listentogether.PartyPreview
import moe.susil.sonora.ui.components.PillTextField
import moe.susil.sonora.ui.components.ListenTogetherAvatar
import moe.susil.sonora.ui.components.QrCode

/**
 * Which of the party sheets is up, if any.
 *
 * One nullable value rather than a boolean each: they are alternatives — a
 * create sheet and a join sheet can never both be open — and a set of flags
 * that must not both be true is a bug waiting for the one path that sets the
 * second without clearing the first.
 */
internal sealed interface PartySheet {
    /** Name and size, then create. */
    data object Create : PartySheet

    /** Six cells, to look a party up. */
    data object JoinCode : PartySheet

    /**
     * Who is in the party this device is about to commit a slot to.
     *
     * [server] rides along because an invite may point at somebody's own
     * server, and the join that follows has to go to the same place the
     * preview came from.
     */
    data class Confirm(val preview: PartyPreview, val server: String) : PartySheet

    /** A link and a square, for getting somebody else in. */
    data object Invite : PartySheet
}

/**
 * This device's own face, lit from behind.
 *
 * The glow is the whole of the decoration on the landing screen, and it is one
 * blurred circle rather than a pattern: the listener's picture is the subject,
 * and a field of shapes around it — the obvious thing to reach for — competes
 * with the one element that is actually about them.
 *
 * It breathes on a long, offset pair of animations so the rise and the fade do
 * not turn over together, which is what a single looping scale reads as: a
 * pulse rather than something lit.
 */
@Composable
internal fun GlowingAvatar(
    url: String?,
    modifier: Modifier = Modifier,
    size: Dp = 104.dp,
    glow: Color = MaterialTheme.colorScheme.primary,
) {
    val lightEffects = moe.susil.sonora.ui.theme.LocalDesignTokens.current.reduceDynamicBlur(
        AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle().value,
    )
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val reduced = rememberMixtapeReduceMotion() || lightweightMotion
    val breathe = if (reduced || lightEffects) null else rememberInfiniteTransition(label = "partyGlow")
    val spread = breathe?.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(2_600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "partyGlowSpread",
    )
    val intensity = breathe?.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            // Deliberately not the spread's period: equal periods make the
            // brightest frame always the widest one, which reads as one object
            // throbbing instead of light moving.
            animation = tween(3_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "partyGlowIntensity",
    )

    Box(
        modifier = modifier.size(size * 2.1f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size * 1.75f)
                .graphicsLayer {
                    scaleX = spread?.value ?: 1f
                    scaleY = scaleX
                    alpha = intensity?.value ?: .4f
                }
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glow,
                            glow.copy(alpha = .35f),
                            Color.Transparent,
                        ),
                    ),
                    shape = CircleShape,
                ),
        )
        if (url != null) {
            ListenTogetherAvatar(
                url = url,
                size = size,
                modifier = Modifier.border(2.dp, Color.White.copy(alpha = 0.12f), CircleShape),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(2.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(size * 0.45f),
                )
            }
        }
    }
}

/**
 * What the screen is when there is no party yet.
 *
 * Two doors rather than one, and they are not equals: creating is the common
 * case and gets the filled button; joining is what somebody does who already
 * has a code, and a text button is enough for a person who arrived looking for
 * it.
 */
@Composable
internal fun PartyLanding(
    avatarUrl: String?,
    signedIn: Boolean,
    enabled: Boolean,
    onSignIn: () -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val shape = if (tokens.isBrutalist) tokens.cardShape else RoundedCornerShape(MidnightTokens.sheetRadius)
        val badgeShape = if (tokens.isBrutalist) tokens.fieldShape else CircleShape
        val lightPaper = tokens.isBrutalist && colors.background.luminance() > 0.5f
        val mint = if (lightPaper) tokens.brutalistCardFillAt(1, colors.background) else tokens.brutalistMint(colors.background)
        val joinFill = if (lightPaper) tokens.brutalistCardFillAt(5, colors.background) else tokens.brutalistPink
        Column(
            Modifier.fillMaxWidth()
                .let { mod ->
                    if (tokens.isBrutalist) {
                        mod.brutalistHardShadow(tokens.hardShadowOffset, tokens.shadowColor(colors.background), tokens.cardRadius)
                    } else mod
                }
                .clip(shape)
                .then(
                    if (tokens.isBrutalist) {
                        Modifier
                            .background(colors.surface)
                            .border(tokens.borderWidth, colors.outline, shape)
                    } else {
                        Modifier
                            .background(Brush.verticalGradient(listOf(lerp(colors.surfaceContainerHigh, colors.primary, .14f), colors.surfaceContainer)))
                            .border(1.dp, colors.outlineVariant.copy(alpha = .5f), shape)
                    },
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(46.dp)
                        .clip(badgeShape)
                        .background(if (tokens.isBrutalist) tokens.brutalistSky else colors.primaryContainer, badgeShape)
                        .then(
                            if (tokens.isBrutalist) Modifier.border(1.5.dp, colors.outline, badgeShape)
                            else Modifier,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Headphones, null, Modifier.size(23.dp),
                        tint = if (tokens.isBrutalist) tokens.brutalistOnAccent(tokens.brutalistSky) else colors.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (avatarUrl != null && signedIn) ListenTogetherAvatar(url = avatarUrl, size = 42.dp)
            }
            Text(
                "Listen from anywhere",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = if (tokens.isBrutalist) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = colors.onSurface,
            )
            Text("Play the same music with friends, wherever they are. Share a queue, chat and discover songs together.",
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            if (!signedIn) Text("Sign in to YouTube Music to create or join an online room.",
                color = colors.onSurface, style = MaterialTheme.typography.bodySmall)
        }
        val btnShape = if (tokens.isBrutalist) tokens.cardShape else RoundedCornerShape(MidnightTokens.chromeRadius)
        Button(
            onClick = if (signedIn) onCreate else onSignIn,
            enabled = enabled,
            shape = btnShape,
            colors = if (tokens.isBrutalist) {
                androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = mint,
                    contentColor = tokens.brutalistOnAccent(mint),
                )
            } else {
                androidx.compose.material3.ButtonDefaults.buttonColors()
            },
            border = if (tokens.isBrutalist) androidx.compose.foundation.BorderStroke(tokens.borderWidth, colors.outline) else null,
            modifier = Modifier.fillMaxWidth().then(if (tokens.isBrutalist) Modifier.heightIn(min = 52.dp) else Modifier.height(52.dp)),
        ) {
            Icon(if (signedIn) Icons.Rounded.GroupAdd else Icons.Rounded.Person, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(if (signedIn) R.string.listen_together_create_action else R.string.sign_in_youtube_music),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (tokens.isBrutalist) FontWeight.Bold else FontWeight.SemiBold,
            )
        }
        if (signedIn) OutlinedButton(
            onClick = onJoin,
            enabled = enabled,
            shape = btnShape,
            colors = if (tokens.isBrutalist) {
                androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                    containerColor = joinFill,
                    contentColor = tokens.brutalistOnAccent(joinFill),
                )
            } else {
                androidx.compose.material3.ButtonDefaults.outlinedButtonColors()
            },
            border = if (tokens.isBrutalist) androidx.compose.foundation.BorderStroke(tokens.borderWidth, colors.outline) else androidx.compose.material3.ButtonDefaults.outlinedButtonBorder(enabled),
            modifier = Modifier.fillMaxWidth().then(if (tokens.isBrutalist) Modifier.heightIn(min = 50.dp) else Modifier.height(50.dp)),
        ) {
            Text(
                "Join with a room code",
                Modifier.weight(1f),
                fontWeight = if (tokens.isBrutalist) FontWeight.Bold else FontWeight.SemiBold,
            )
            Icon(Icons.Rounded.ArrowForward, null, Modifier.size(19.dp))
        }
    }

}

/** The shared head of every sheet here: a title, and an optional line under it. */
@Composable
private fun SheetHeader(title: String, subtitle: String? = null) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    if (subtitle != null) {
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Why the last attempt from this sheet did not work, said inside the sheet.
 *
 * On the page behind it there is nothing to read: a drawer covers the bottom
 * half of the screen and a line of red underneath it is a line nobody sees,
 * which is how "no party with that code" turned into a button that appeared to
 * do nothing at all. The message belongs next to the control that produced it.
 */
@Composable
private fun SheetError(message: String?) {
    if (message.isNullOrBlank()) return
    Spacer(Modifier.height(14.dp))
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Name and size, asked once, before a party exists.
 *
 * Both are changeable afterwards from the party's own page — this is not the
 * only chance to set them — but they are the two things somebody starting a
 * party tends to have an opinion about, and asking here costs one sheet rather
 * than a trip into settings after the fact.
 */
@Composable
internal fun CreatePartySheet(
    avatarUrl: String?,
    nickname: String,
    onNicknameChange: (String) -> Unit,
    maxMembers: Int,
    onMaxMembersChange: (Int) -> Unit,
    busy: Boolean,
    enabled: Boolean,
    error: String?,
    onCreate: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SheetHeader(
            title = stringResource(R.string.listen_together_create),
            subtitle = stringResource(R.string.listen_together_create_sheet_subtitle),
        )
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PartySheetAvatar(url = avatarUrl)
            Spacer(Modifier.width(ICON_GAP))
            PillTextField(
                value = nickname,
                onValueChange = onNicknameChange,
                placeholder = stringResource(R.string.listen_together_display_name_optional),
                container = MaterialTheme.colorScheme.surfaceVariant,
                enabled = enabled,
                keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            )
        }
        Text(
            text = stringResource(R.string.listen_together_display_name_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.listen_together_party_size),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    stringResource(R.string.listen_together_party_size_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StepperButton("−", enabled = enabled && maxMembers > 2) {
                onMaxMembersChange(maxMembers - 1)
            }
            Text(
                "$maxMembers",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.width(32.dp),
                textAlign = TextAlign.Center,
            )
            StepperButton("+", enabled = enabled && maxMembers < 10) {
                onMaxMembersChange(maxMembers + 1)
            }
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onCreate,
            enabled = enabled && !busy,
            shape = RoundedCornerShape(MidnightTokens.chromeRadius),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text(
                text = stringResource(
                    if (busy) R.string.listen_together_creating else R.string.listen_together_create_action,
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        SheetError(error)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun StepperButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) {
        Text(label, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** The avatar as the sheets draw it — larger than a settings row's glyph. */
@Composable
private fun PartySheetAvatar(url: String?, size: Dp = 40.dp) {
    if (url != null) {
        ListenTogetherAvatar(url, size)
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.5f),
            )
        }
    }
}

/**
 * Six characters, and the button that looks them up.
 *
 * Looking up rather than joining: what this sheet hands back is a party to
 * *consider*, and [JoinConfirmSheet] is where the slot is actually taken.
 */
@Composable
internal fun JoinPartySheet(
    code: String,
    onCodeChange: (String) -> Unit,
    busy: Boolean,
    enabled: Boolean,
    error: String?,
    onSubmit: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SheetHeader(
            title = stringResource(R.string.listen_together_join),
            subtitle = stringResource(R.string.listen_together_code_hint),
        )
        Spacer(Modifier.height(22.dp))
        PartyCodeField(
            code = code,
            onCodeChange = onCodeChange,
            enabled = enabled && !busy,
            onSubmit = onSubmit,
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onSubmit,
            enabled = enabled && !busy && code.length == ListenTogether.CODE_LENGTH,
            shape = RoundedCornerShape(MidnightTokens.chromeRadius),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text(
                text = stringResource(
                    if (busy) R.string.listen_together_joining else R.string.listen_together_join_action,
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        SheetError(error)
        Spacer(Modifier.height(16.dp))
    }
}

/**
 * The faces already in a party, overlapped, with a count for the rest.
 *
 * Three and a number rather than all of them: the row has to stay the same
 * width at two members and at ten, and past three faces nobody is identifying
 * anyone — they are reading "a few people", which the number says better.
 */
@Composable
internal fun MemberAvatarStack(
    members: List<Pair<String, String?>>,
    total: Int,
    modifier: Modifier = Modifier,
    faceSize: Dp = 52.dp,
    shown: Int = 3,
) {
    val faces = members.take(shown)
    val extra = (total - faces.size).coerceAtLeast(0)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy((-12).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        faces.forEach { (name, avatar) ->
            Box(
                modifier = Modifier
                    .size(faceSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (avatar != null) {
                    ListenTogetherAvatar(avatar, faceSize)
                } else {
                    Text(
                        text = name.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (extra > 0) {
            Box(
                modifier = Modifier
                    .size(faceSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$extra",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

/**
 * The last step before a device slot is committed: who is in there, and a way
 * out that is not the back button.
 */
@Composable
internal fun JoinConfirmSheet(
    preview: PartyPreview,
    avatarUrl: String?,
    nickname: String,
    onNicknameChange: (String) -> Unit,
    busy: Boolean,
    error: String?,
    onJoin: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MemberAvatarStack(
            members = preview.members.map { it.displayName to it.avatarUrl },
            total = preview.memberCount,
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = preview.hostName.takeIf { it.isNotBlank() }
                ?.let { stringResource(R.string.listen_together_join_question, it) }
                ?: stringResource(R.string.listen_together_join_question_unnamed),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        // Only when the server actually told us. A party looked up on a server
        // with no preview endpoint comes back as a code and nothing else, and
        // "0 of 5 listening" would be this screen inventing a fact about a
        // party it cannot see into. See ListenTogether.previewParty.
        if (preview.memberCount > 0) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        R.string.listen_together_listening,
                        preview.memberCount,
                        preview.maxMembers,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PartySheetAvatar(url = avatarUrl)
            Spacer(Modifier.width(ICON_GAP))
            PillTextField(
                value = nickname,
                onValueChange = onNicknameChange,
                placeholder = stringResource(R.string.listen_together_display_name_optional),
                container = MaterialTheme.colorScheme.surfaceVariant,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            )
        }
        Text(
            text = stringResource(R.string.listen_together_display_name_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onJoin,
            enabled = !busy && !preview.isFull,
            shape = RoundedCornerShape(MidnightTokens.chromeRadius),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text(
                text = stringResource(
                    when {
                        preview.isFull -> R.string.listen_together_full
                        busy -> R.string.listen_together_joining
                        else -> R.string.listen_together_join_action
                    },
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        SheetError(error)
        Spacer(Modifier.height(4.dp))
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Text(
                text = stringResource(R.string.listen_together_not_now),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.listen_together_preview_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
    }
}

/**
 * How somebody else gets in: a link to send, or a square to point a camera at.
 *
 * No tap-to-join over NFC, which the obvious reference for this sheet has.
 * Android's side of that is a foreground-dispatch dance that needs both phones
 * awake, unlocked, and in the app, which is a lot of explaining for something
 * slower than reading six characters aloud.
 */
@Composable
internal fun InviteSheet(
    state: ListenTogether.State,
    link: String,
    onShareLink: () -> Unit,
    onCopyCode: () -> Unit,
) {
    val code = state.code.orEmpty()
    val song = state.playback.track
    val haptics = rememberHaptics()
    val shape = RoundedCornerShape(MidnightTokens.cardRadius)
    val accent = rememberArtworkPalette(song?.thumbnailUrl).accent
    Column(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SheetHeader(title = stringResource(R.string.listen_together_invite_title))
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(lerp(Color.Black, accent, .30f), Color(0xFF18151B))))
            .border(1.dp, Color.White.copy(alpha = .15f), shape)
            .padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    MemberAvatarStack(state.members.map { it.displayName to it.avatarUrl },
                        state.members.size, faceSize = 28.dp, shown = 2)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.listen_together_listening, state.members.size, state.maxMembers),
                        style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
                TextButton(onClick = { haptics.play(Haptic.Select); onCopyCode() }) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(code, color = Color.White, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 2.sp, fontFeatureSettings = "tnum"))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(SfIcons.ContentCopy, null, Modifier.size(14.dp), tint = Color.White)
                            Text(stringResource(R.string.copy_code), Modifier.padding(start = 5.dp),
                                style = MaterialTheme.typography.bodySmall, color = Color.White)
                        }
                    }
                }
            }
            if (song != null) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PartyCover(song, Modifier.size(56.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(song.title, color = Color.White, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, color = Color.White.copy(alpha = .85f), maxLines = 1,
                            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { haptics.play(Haptic.Tap); onShareLink() },
            shape = RoundedCornerShape(MidnightTokens.chromeRadius),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.listen_together_share_link),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(24.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text(
                    text = stringResource(R.string.listen_together_scan_qr),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.listen_together_scan_qr_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            QrCode(content = link, size = 132.dp)
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** @see ListenTogether.myAvatarUrl */
@Composable
internal fun rememberMyAvatar(): String? = ListenTogether.myAvatarUrl()

