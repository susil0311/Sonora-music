package moe.susil.sonora.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import moe.susil.sonora.ui.theme.LocalDesignTokens
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.susil.sonora.sharedui.resources.*
import moe.susil.sonora.data.listentogether.PartyMember
import moe.susil.sonora.ui.components.ListenTogetherAvatar
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState

/**
 * Who's in the party right now, from the same button that used to drop
 * straight into Settings.
 *
 * A [PlayerDrawer] rather than the settings page itself: the settings page
 * (party size, server, activity log) is a lot to land on for a listener who
 * only wanted to see who else is here. [onManage] is the escape hatch to that
 * page for the host actions this drawer doesn't have room for — resizing the
 * party, switching servers, leaving.
 */
@Composable
internal fun ListenTogetherMembersSheet(
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by PlayerPlatform.host.party.collectAsStateWithLifecycle()

    PlayerDrawer(
        hazeState = hazeState,
        title = stringResource(Res.string.listen_together),
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            state.members.forEach { member ->
                MemberDrawerRow(member = member, isYou = member.memberId == state.you?.memberId)
            }
        }

        Spacer(Modifier.height(10.dp))
        ManageRow(code = state.code, onClick = onManage)
    }
}

/** One member. The playing style mirrors [OutputRow] — a lit row for the one that's you. */
@Composable
private fun MemberDrawerRow(member: PartyMember, isYou: Boolean) {
    val tokens = LocalDesignTokens.current
    val rowShape = if (tokens.isBrutalist) tokens.cardShape else ROW_SHAPE
    val avatarShape = if (tokens.isBrutalist) tokens.fieldShape else CircleShape
    val mint = tokens.brutalistMint(Color(0xFF151515))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(
                if (tokens.isBrutalist) {
                    if (isYou) Color(0xFF1F1F1F) else Color(0xFF151515)
                } else {
                    Color.White.copy(alpha = if (isYou) 0.10f else 0.05f)
                },
            )
            .then(
                if (tokens.isBrutalist) {
                    Modifier.border(
                        width = if (isYou) tokens.borderWidth else 1.5.dp,
                        color = if (member.isHost) mint else if (isYou) tokens.brutalistYellow else Color(0xFFF4F2EC).copy(alpha = 0.65f),
                        shape = rowShape,
                    )
                } else Modifier,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(avatarShape)
                .background(
                    when {
                        tokens.isBrutalist && member.isHost -> mint
                        tokens.isBrutalist && isYou -> tokens.brutalistYellow
                        tokens.isBrutalist -> Color(0xFF262626)
                        else -> Color.White.copy(alpha = 0.08f)
                    },
                )
                .then(
                    if (tokens.isBrutalist) Modifier.border(1.5.dp, Color(0xFFF4F2EC), avatarShape)
                    else Modifier,
                ),
            contentAlignment = Alignment.Center,
        ) {
            val avatarUrl = member.avatarUrl
            if (avatarUrl != null) {
                ListenTogetherAvatar(avatarUrl, 40.dp)
            } else {
                Text(
                    text = member.displayName.take(1).uppercase(),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (tokens.isBrutalist) FontWeight.Bold else FontWeight.W600,
                    ),
                    color = when {
                        tokens.isBrutalist && member.isHost -> tokens.brutalistOnAccent(mint)
                        tokens.isBrutalist && isYou -> tokens.brutalistOnAccent(tokens.brutalistYellow)
                        else -> Color.White.copy(alpha = 0.85f)
                    },
                )
            }
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = member.displayName,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isYou || tokens.isBrutalist) FontWeight.Bold else FontWeight.Normal,
                ),
                color = Color.White.copy(alpha = if (isYou) 1f else 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // "Away" rather than "offline": the slot is still theirs, and the
            // server holds it through a grace period precisely so a tunnel or
            // a locked screen does not read to everyone else as leaving.
            val subtitle = when {
                isYou && member.isHost -> stringResource(Res.string.listen_together_host)
                isYou -> stringResource(Res.string.listen_together_you)
                !member.connected -> stringResource(Res.string.listen_together_away)
                member.isHost -> stringResource(Res.string.listen_together_host)
                else -> null
            }
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (tokens.isBrutalist) subtitle.uppercase() else subtitle,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (tokens.isBrutalist) FontWeight.Bold else FontWeight.W600,
                    ),
                    color = if (tokens.isBrutalist && member.isHost) mint else Color.White.copy(alpha = 0.55f),
                )
            }
        }
    }
}

/** Drills into the full Listen Together settings page — party size, server, leaving. */
@Composable
private fun ManageRow(code: String?, onClick: () -> Unit) {
    val tokens = LocalDesignTokens.current
    val rowShape = if (tokens.isBrutalist) tokens.cardShape else ROW_SHAPE
    val badgeShape = if (tokens.isBrutalist) tokens.fieldShape else CircleShape
    val haptics = rememberHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(if (tokens.isBrutalist) Color(0xFF151515) else Color.White.copy(alpha = 0.05f))
            .then(
                if (tokens.isBrutalist) Modifier.border(1.5.dp, Color(0xFFF4F2EC), rowShape)
                else Modifier,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptics.play(Haptic.Select)
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(badgeShape)
                .background(if (tokens.isBrutalist) tokens.brutalistSky else Color.White.copy(alpha = 0.08f))
                .then(
                    if (tokens.isBrutalist) Modifier.border(1.5.dp, Color(0xFFF4F2EC), badgeShape)
                    else Modifier,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = null,
                tint = if (tokens.isBrutalist) tokens.brutalistOnAccent(tokens.brutalistSky) else Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.listen_together_manage).let {
                    if (tokens.isBrutalist) it.uppercase() else it
                },
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (tokens.isBrutalist) FontWeight.Bold else FontWeight.Normal,
                ),
                color = Color.White.copy(alpha = if (tokens.isBrutalist) 1f else 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (code != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(Res.string.listen_together_in_party, code),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (tokens.isBrutalist) tokens.brutalistYellow else Color.White.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = if (tokens.isBrutalist) Color(0xFFF4F2EC) else Color.White.copy(alpha = 0.35f),
            modifier = Modifier.size(20.dp),
        )
    }
}
