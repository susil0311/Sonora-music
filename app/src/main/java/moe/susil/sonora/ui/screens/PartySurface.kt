package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.theme.LocalNocturne
import moe.susil.sonora.ui.theme.Nocturne

import moe.susil.sonora.ui.theme.MidnightTokens
import moe.susil.sonora.ui.theme.LocalDesignTokens
import moe.susil.sonora.ui.theme.brutalistHardShadow
import androidx.compose.animation.core.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import kotlin.math.sin
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.interaction.MutableInteractionSource
import moe.susil.sonora.ui.components.pressScale
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.rememberIsForeground
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import moe.susil.sonora.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import moe.susil.sonora.data.listentogether.*
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.ui.theme.rememberArtworkAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PartySheetFrame(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lerp(containerColor, accent, .07f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(
            topStart = moe.susil.sonora.ui.theme.LocalDesignTokens.current.sheetRadius,
            topEnd = moe.susil.sonora.ui.theme.LocalDesignTokens.current.sheetRadius,
        ),
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 600.dp).padding(horizontal = 22.dp)) {
            ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) { title() }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.weight(1f, fill = false)) { text() }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.End) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }
}

@Composable
internal fun PartyCover(track: PartyTrack?, modifier: Modifier) {
    val url = track?.thumbnailUrl?.takeIf { it.isNotBlank() }
        ?: track?.videoId?.takeIf { it.matches(Regex("[a-zA-Z0-9_-]{11}")) }?.let { "https://i.ytimg.com/vi/$it/mqdefault.jpg" }
    var loading by remember(url) { mutableStateOf(url != null) }
    val reduced = rememberMixtapeReduceMotion()
    val reducedBlur = moe.susil.sonora.ui.theme.LocalDesignTokens.current.reduceDynamicBlur(
        AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle().value,
    )
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val lightEffects = reducedBlur || lightweightMotion
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val foreground = rememberIsForeground()
    val pulse = if (loading && foreground && !reduced && !lightEffects) rememberInfiniteTransition(label = "cover")
        .animateFloat(.06f, .18f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "loading") else null
    Box(modifier.clip(LocalDesignTokens.current.artworkShape)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        // Read the pulse during drawing, not during composition of the image.
        .drawBehind { drawRect(ink.copy(alpha = pulse?.value ?: .08f)) },
        contentAlignment = Alignment.Center) {
        Icon(SfIcons.MusicNote, null, tint = ink)
        if (url != null) key(url) {
            AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                onSuccess = { loading = false }, onError = { loading = false })
        }
    }
}

/**
 * A single artwork-derived colour for the room. No full-screen image decode,
 * continuous blur or shader: the art stays sharp in the player card.
 */
@Composable
internal fun roomArtworkAccent(state: ListenTogether.State, active: Boolean): Color {
    if (LocalNocturne.current) return Nocturne.champagne
    val colors = MaterialTheme.colorScheme
    val art = rememberArtworkAccent(state.playback.track?.thumbnailUrl.takeIf { active })
    // The artwork accent has its own transition; do not animate the
    // intermediate animated colours a second time.
    return if (active) lerp(colors.primary, art, .72f) else colors.primary
}

@Composable
internal fun roomAtmosphere(accent: Color, active: Boolean): Modifier {
    val colors = MaterialTheme.colorScheme
    val reducedBlur = moe.susil.sonora.ui.theme.LocalDesignTokens.current.reduceDynamicBlur(
        AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle().value,
    )
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val lightEffects = reducedBlur || lightweightMotion
    if (!active) return Modifier
    // This modifier is placed outside the scrolling content; its size is the
    // visible screen, not the height of every member row and setting.
    return Modifier.drawWithCache {
        val wash = Brush.verticalGradient(
            colors = listOf(lerp(colors.background, accent, if (lightEffects) .07f else .14f),
                colors.background),
            endY = minOf(size.height, 560.dp.toPx()).coerceAtLeast(1f)
        )
        val halo = if (lightEffects) null else Brush.radialGradient(
            colors = listOf(accent.copy(alpha = .11f), Color.Transparent),
            center = Offset(size.width * .82f, size.height * .12f),
            radius = (size.width * .9f).coerceAtLeast(1f)
        )
        onDrawBehind {
            drawRect(colors.background)
            drawRect(wash)
            halo?.let { drawRect(it) }
        }
    }
}

/** Entry-only animation; the outgoing screen is disposed immediately, so
 * nearby discovery, pairing dialogs and network effects never overlap. */
@Composable
internal fun partyArrival(identity: Any?, reduced: Boolean, distance: Dp = 9.dp,
    scale: Boolean = false, animate: Boolean = true): Modifier {
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val progress = remember(identity, reduced) { Animatable(if (reduced || !animate) 1f else 0f) }
    LaunchedEffect(identity, reduced, lightweightMotion) {
        if (reduced) progress.snapTo(1f)
        else if (progress.value < 1f) progress.animateTo(1f,
            tween(durationMillis = if (lightweightMotion) 130 else if (scale) MidnightTokens.standardMotionMs else MidnightTokens.quickMotionMs, easing = FastOutSlowInEasing))
    }
    return Modifier.graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * distance.toPx()
        if (scale) {
            scaleX = .84f + .16f * p
            scaleY = scaleX
        }
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

@Composable
internal fun PartyHero(state: ListenTogether.State, title: String, position: String, connection: String, progress: Float?,
    privatePlayback: Boolean = false, accent: Color = rememberArtworkAccent(state.playback.track?.thumbnailUrl)) {
    val song = state.playback.track
    val foreground = rememberIsForeground()
    val reduced = rememberMixtapeReduceMotion()
    val reducedBlur = moe.susil.sonora.ui.theme.LocalDesignTokens.current.reduceDynamicBlur(
        AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle().value,
    )
    val lightweightMotion by AppSettings.lightweightMotion.collectAsStateWithLifecycle()
    val lightEffects = reducedBlur || lightweightMotion
    // Use the already extracted palette, not a second image decode and a live blur.
    val tokens = LocalDesignTokens.current
    val shape = tokens.cardShape
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < .5f
    val ground = colors.surfaceContainer
    val ink = colors.onSurface
    val secondaryInk = colors.onSurfaceVariant
    val synchronizedInk = if (dark) Color(0xFFA0E8C4) else Color(0xFF23664B)
    val waitingInk = if (dark) Color(0xFFFFCA8A) else Color(0xFF865018)
    val orbit = LocalNocturne.current && song != null && !privatePlayback && state.members.isNotEmpty()
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp)
        .let { mod -> if (tokens.isBrutalist) mod.brutalistHardShadow(tokens.hardShadowOffset, tokens.shadowColor(colors.background), tokens.cardRadius) else mod }
        .clip(shape)
        .then(if (tokens.isBrutalist) Modifier.background(ground) else Modifier.background(
            Brush.verticalGradient(listOf(lerp(ground, accent, if (dark) .18f else .09f), ground))
        ))
        .drawWithCache {
            val halo = if (lightEffects) null else Brush.radialGradient(
                colors = listOf(accent.copy(alpha = if (dark) .12f else .06f), Color.Transparent),
                center = Offset(size.width * .09f, size.height * .64f),
                radius = (size.width * .72f).coerceAtLeast(1f)
            )
            onDrawBehind { halo?.let { drawRect(it) } }
        }
        .border(if (tokens.isBrutalist) tokens.borderWidth else 1.dp, if (tokens.isBrutalist) colors.outline else colors.outlineVariant, shape)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy((-8).dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val members = state.members
                    val initialIds = remember(state.code) { members.map { it.memberId }.toSet() }
                    if (!orbit) members.take(3).forEach { person ->
                        key(state.code, person.memberId) {
                            Box(partyArrival(person.memberId, reduced, 5.dp, scale = true,
                                animate = person.memberId !in initialIds)) {
                                PartyMemberPortrait(person, lerp(accent, Color.White, .5f), 34.dp)
                            }
                        }
                    }
                    if (orbit) {
                    Text(state.members.size.toString() + " • " + position, color = secondaryInk, style = MaterialTheme.typography.labelMedium)
                } else if (members.size > 3) {
                        Box(Modifier.size(32.dp).background(colors.surfaceContainerHighest, CircleShape)
                            .border(1.dp, colors.outlineVariant, CircleShape),
                            contentAlignment = Alignment.Center) {
                            Text("+" + (members.size - 3), color = ink,
                                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                val synced = state.canSyncPlayback && state.clockSynced && state.roundTripMs < 350L
                val playingTogether = synced && !privatePlayback && state.playback.isPlaying && song != null
                Row(Modifier.widthIn(max = 146.dp).background(colors.surfaceContainerHigh, CircleShape)
                    .border(1.dp, colors.outlineVariant, CircleShape)
                    .padding(horizontal = 9.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val phase = if (playingTogether && foreground && !reduced && !lightEffects)
                        rememberInfiniteTransition(label = "Together playback").animateFloat(
                            0f, 6.283185f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "Wave")
                    else null
                    Canvas(Modifier.size(16.dp)) {
                        val color = if (privatePlayback) secondaryInk else if (synced) synchronizedInk else waitingInk
                        if (playingTogether) repeat(3) { index ->
                            val x = (4f + 4f * index).dp.toPx()
                            val half = (3.4f + 2.1f * sin((phase?.value ?: 0f) + index * 2f)).dp.toPx()
                            drawLine(color, Offset(x, center.y - half), Offset(x, center.y + half),
                                strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                        } else drawCircle(color, 3.dp.toPx())
                    }
                    Spacer(Modifier.width(5.dp))
                    Text(if (playingTogether) stringResource(R.string.room_playing_together) else connection,
                        style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(18.dp))
            if (orbit && song != null) {
                ListenerOrbit(state, accent, reduced || lightEffects)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, style = MaterialTheme.typography.headlineMedium, color = ink,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = secondaryInk,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.animation.Crossfade(targetState = song, animationSpec = tween(if (reduced || lightEffects) 0 else MidnightTokens.standardMotionMs),
                    label = "Party artwork") { cover -> PartyCover(cover, Modifier.size(94.dp)) }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(stringResource(if (song == null) R.string.room_ready_to_listen
                        else if (state.playback.isPlaying) R.string.listen_together_now_playing else R.string.room_playback_paused),
                        color = secondaryInk, style = MaterialTheme.typography.labelMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(5.dp))
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = ink,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (song != null) {
                        Text(song.artist, color = secondaryInk, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(position, color = secondaryInk, style = MaterialTheme.typography.labelMedium)
                    } else {
                        Text(stringResource(if (state.you?.isHost == true) R.string.room_host_play_prompt else R.string.room_waiting_for_music),
                            color = secondaryInk, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (progress != null) LinearProgressIndicator(progress = { progress },
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp).height(4.dp),
                color = if (LocalNocturne.current) Nocturne.champagne else tokens.brandAccent(ground), trackColor = colors.surfaceContainerHighest)
        }
    }
}

/** Keep the full member list and moderation controls below the artwork. */
@Composable
private fun ListenerOrbit(state: ListenTogether.State, accent: Color, reduced: Boolean) {
    val listeners = state.members.take(4)
    BoxWithConstraints(Modifier.fillMaxWidth().height(202.dp), contentAlignment = Alignment.Center) {
        val radius = minOf(78.dp, (maxWidth / 2 - 22.dp).coerceAtLeast(0.dp))
        Canvas(Modifier.size(radius * 2)) {
            repeat(3) { band ->
                drawCircle(accent.copy(alpha = .32f - .09f * band), size.minDimension * (.5f - .06f * band),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(.8.dp.toPx()))
            }
        }
        androidx.compose.animation.Crossfade(
            targetState = state.playback.track,
            animationSpec = tween(if (reduced) 0 else MidnightTokens.standardMotionMs),
            label = "Room sleeve",
        ) { PartyCover(it, Modifier.size(radius)) }
        listeners.forEachIndexed { i, member ->
            key(member.memberId) {
                val angle = kotlin.math.PI * (2.0 * i / listeners.size - .75)
                Box(Modifier.offset(radius * kotlin.math.cos(angle).toFloat(), radius * kotlin.math.sin(angle).toFloat())
                    .then(partyArrival(member.memberId, reduced, 5.dp, scale = true, animate = !reduced))) {
                    PartyMemberPortrait(member, accent, 38.dp)
                }
            }
        }
    }
}

@Composable
internal fun PartyShortcuts(state: ListenTogether.State, invite: () -> Unit, accent: Color) {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalDesignTokens.current
    var queue by remember(state.code) { mutableStateOf(false) }
    val haptics = rememberHaptics()
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        listOf(stringResource(R.string.listen_together_invite), stringResource(R.string.queue)).forEachIndexed { i, label ->
            val interaction = remember { MutableInteractionSource() }
            val fill = if (tokens.isBrutalist) tokens.brutalistCardFillAt(i + 1, colors.background) else
                lerp(colors.surfaceContainerHigh, accent, .09f)
            val foreground = if (tokens.isBrutalist) tokens.brutalistOnAccent(fill) else colors.onSurface
            Column(Modifier.weight(1f).pressScale(interaction)
                .let { mod -> if (tokens.isBrutalist) mod.brutalistHardShadow(tokens.hardShadowOffset, tokens.brutalistShadowAt(i + 1, colors.background), tokens.artworkRadius) else mod }
                .clip(tokens.artworkShape)
                .background(fill)
                .border(if (tokens.isBrutalist) tokens.borderWidth else 1.dp,
                    if (tokens.isBrutalist) colors.outline else colors.outlineVariant.copy(alpha = .5f), tokens.artworkShape)
                .clickable(role = Role.Button, interactionSource = interaction, indication = LocalIndication.current) {
                    haptics.play(Haptic.Tap)
                    when (i) {
                        0 -> invite()
                        else -> queue = true
                    }
                }.padding(vertical = 11.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(38.dp).background(if (tokens.isBrutalist) fill else colors.surfaceContainerHighest,
                    if (tokens.isBrutalist) tokens.thumbnailShape else CircleShape), contentAlignment = Alignment.Center) {
                    Icon(if (i == 0) SfIcons.Share else SfIcons.PlaylistPlay, null, Modifier.size(22.dp), tint = foreground)
                }
                Text(label, Modifier.padding(top = 4.dp), color = foreground, style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (queue) PartySheetFrame(onDismissRequest = { queue = false }, accent = accent,
        title = { Text(stringResource(R.string.room_queue)) }, confirmButton = { TextButton(onClick = { queue = false }) { Text(stringResource(R.string.done)) } },
        text = {
            val queueReady = state.queue.seq == state.playback.queueSeq
            val upcoming = remember(state.queue, state.playback.queueIndex, queueReady) {
                if (queueReady) state.queue.items.drop((state.playback.queueIndex + 1).coerceAtLeast(0)) else emptyList()
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                state.playback.track?.let { playing ->
                    item(key = "current-track") { PartyQueueTrackRow(playing, current = true) }
                }
                if (upcoming.isEmpty()) item(key = "empty") {
                    Text(stringResource(if (queueReady) R.string.room_queue_empty else R.string.room_queue_syncing), Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                itemsIndexed(upcoming, key = { index, track -> "upcoming:$index:${track.videoId}" }) { _, track ->
                    PartyQueueTrackRow(track, current = false)
                }
            }
        })
}




/** A status dot sits outside the image, so avatar quality and crop stay intact. */
@Composable
internal fun PartyMemberPortrait(member: PartyMember, accent: Color, size: Dp, allowRoomAvatar: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val statusColor = if (member.connected) {
        if (colors.background.luminance() < .5f) Color(0xFFA0E8C4) else Color(0xFF23664B)
    } else colors.onSurfaceVariant
    Box(Modifier.size(size)) {
        Portrait(member.displayName, member.avatarUrl, accent, size)
        val avatar = member.avatarUrl
        if (allowRoomAvatar && !avatar.isNullOrBlank() && !avatar.startsWith("https://", true)) {
            moe.susil.sonora.ui.components.ListenTogetherAvatar(avatar, size)
        }
        Box(Modifier.align(Alignment.BottomEnd).size(11.dp)
            .background(statusColor, CircleShape)
            .border(2.dp, colors.surfaceContainer, CircleShape))
    }
}

@Composable
private fun PartyQueueTrackRow(track: PartyTrack, current: Boolean) {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalDesignTokens.current
    val shape = tokens.fieldShape
    val fill = if (current && tokens.isBrutalist) tokens.brutalistCardFillAt(0, colors.background)
        else if (current) colors.primary.copy(alpha = 0.12f) else colors.surfaceContainer
    val ink = if (tokens.isBrutalist) tokens.brutalistOnAccent(fill) else colors.onSurface
    val secondaryInk = if (tokens.isBrutalist) tokens.brutalistReadableAccent(colors.onSurfaceVariant, fill) else colors.onSurfaceVariant
    Row(Modifier.fillMaxWidth().clip(shape)
        .background(fill)
        .then(if (tokens.isBrutalist) Modifier.border(if (current) tokens.borderWidth else 1.dp, colors.outline, shape) else Modifier)
        .padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        PartyCover(track, Modifier.size(48.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            if (current) Text(stringResource(R.string.listen_together_now_playing),
                style = MaterialTheme.typography.labelMedium, color = if (tokens.isBrutalist) ink else colors.primary)
            Text(track.title.ifBlank { track.videoId }, style = MaterialTheme.typography.titleMedium,
                color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (track.artist.isNotBlank()) Text(track.artist, style = MaterialTheme.typography.bodyMedium,
                color = secondaryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
