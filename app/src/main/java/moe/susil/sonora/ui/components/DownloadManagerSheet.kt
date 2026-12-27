package moe.susil.sonora.ui.components

import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import moe.susil.sonora.R
import moe.susil.sonora.data.model.ROW_ART_PX
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.model.artworkAt
import moe.susil.sonora.download.DownloadProgress
import moe.susil.sonora.download.DownloadSession
import moe.susil.sonora.download.Downloads
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics

/**
 * The download indicator in the top bar, beside the account photo.
 *
 * Absent until something is actually downloading, and absent again once the user
 * has looked at the result — neither of which is this composable's decision.
 * [DownloadSession.State.visible] owns both, because "should this be on screen"
 * is a question about a batch of work rather than about a bar, and the same
 * answer has to hold whichever page is showing.
 *
 * It draws the batch's overall progress rather than the running track's. The
 * track is what the notification reports on; from here the interesting number is
 * how much of the *album* is left, and a ring that restarts from zero forty
 * times says nothing about that. Once the queue is quiet the ring is dropped for
 * a tick or a warning — a full circle and a finished job look identical, and only
 * one of them is worth walking over to.
 */
@Composable
fun TopBarDownloadButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val session by DownloadSession.state.collectAsStateWithLifecycle()
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()

    val haptics = rememberHaptics()
    // Animated, because the fraction lands in steps — one track at a time, plus
    // whatever the running one reports — and a ring that jumps in twenty-fifths
    // reads as a stutter rather than as progress.
    val progress by animateFloatAsState(
        targetValue = session.fraction,
        animationSpec = if (reduceMotion) snap() else tween(300),
        label = "downloadRingProgress",
    )
    val failed = session.failed > 0
    val tint by animateColorAsState(
        targetValue = when {
            failed -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = if (reduceMotion) snap() else tween(220),
        label = "downloadRingTint",
    )

    AnimatedVisibility(
        visible = session.visible,
        modifier = modifier,
        // Open the slot first; the glyph arrives as the pill approaches its
        // new width. Siblings move with the expanding slot and make room rather
        // than jumping directly to their final positions.
        enter = if (reduceMotion) EnterTransition.None else expandHorizontally(
            animationSpec = tween(260),
            expandFrom = Alignment.End,
        ) + fadeIn(
            animationSpec = tween(durationMillis = 160, delayMillis = 100),
        ),
        exit = if (reduceMotion) ExitTransition.None else fadeOut(
            animationSpec = tween(120),
        ) + shrinkHorizontally(
            animationSpec = tween(durationMillis = 220, delayMillis = 60),
            shrinkTowards = Alignment.End,
        ),
    ) {
        IconButton(
            onClick = {
                haptics.play(Haptic.Select)
                onClick()
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (session.busy) {
                    CircularProgressIndicator(
                        // Never quite zero: a ring pinned at nothing reads as
                        // stalled where the first sliver reads as starting.
                        progress = { progress.coerceAtLeast(0.02f) },
                        modifier = Modifier.size(RING_SIZE),
                        color = tint,
                        trackColor = tint.copy(alpha = 0.22f),
                        strokeWidth = 2.dp,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                    )
                }
                Icon(
                    imageVector = when {
                        failed -> Icons.Rounded.ErrorOutline
                        // A bare arrow inside the ring, not the tray-and-arrow: the
                        // ring is already saying "downloading", and a second glyph
                        // that says it too is detail nobody can resolve at 15dp.
                        session.busy -> Icons.Rounded.ArrowDownward
                        else -> Icons.Rounded.DownloadDone
                    },
                    contentDescription = when {
                        session.busy -> stringResource(
                            R.string.downloads_progress,
                            (session.fraction * 100).toInt(),
                        )
                        failed -> pluralStringResource(
                            R.plurals.downloads_failed_count,
                            session.failed,
                            session.failed,
                        )
                        else -> stringResource(R.string.downloads_finished)
                    },
                    tint = tint,
                    modifier = Modifier.size(if (session.busy) GLYPH_IN_RING else GLYPH_SIZE),
                )
            }
        }
    }
}

/**
 * The list behind that indicator: every track asked for this session, what
 * became of it, and a way out of the ones still going.
 *
 * A list rather than a single line because the thing being reported on is a
 * batch. `SongActionsMenu`'s download row already answers "what about *this*
 * song" perfectly well and is the right size for that question; the question
 * here is the one it cannot answer — forty tracks were asked for, which of them
 * arrived — and that has as many answers as there were tracks.
 *
 * Rows carry the cover, the title and the credit because a filename is not how
 * anybody remembers a song, and because a batch download is precisely when a
 * user cannot tell from a name whether the right thing is being fetched: the
 * track that fails is one of forty and the only way to recognise it is to see it.
 *
 * A page on the back stack, so leaving it is whatever leaves any other page.
 * Leaving is also what marks the batch seen and takes the indicator down, and
 * marking it on the way *out* rather than on the way in is deliberate: it is the
 * outcome the user is signing off on, and while the page is up there may not be
 * one yet.
 *
 * @param onCleared leaves the page once its list has been cleared, there being
 *   nothing left on it to read.
 */
@Composable
fun DownloadManagerPage(
    onCleared: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val session by DownloadSession.state.collectAsStateWithLifecycle()
    // Newest ask last, the order the queue will actually reach them in.
    val items = remember(session.items) { session.items.sortedBy { it.sequence } }

    DisposableEffect(Unit) {
        onDispose { DownloadSession.markSeen() }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        item(key = "header") {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The title is the bar's, in the same style as the new-playlist
                    // form's; a second one here would only repeat it.
                    Text(
                        text = session.summary(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (session.failed > 0 && !session.busy) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (session.busy) {
                        TextButton(
                            onClick = {
                                // Only what is still going. Cancelling a finished
                                // row would drop it from the list, which is the
                                // one thing this page exists to still be showing.
                                items.filterNot { it.progress.settled }
                                    .forEach { Downloads.cancel(it.videoId) }
                            },
                        ) {
                            Text(stringResource(R.string.cancel_all))
                        }
                    } else {
                        TextButton(
                            onClick = {
                                DownloadSession.clear()
                                onCleared()
                            },
                        ) {
                            Text(stringResource(R.string.clear))
                        }
                    }
                }

                // The batch's own bar, under the heading it belongs to. The
                // per-row bars below are about one track each; this is the one
                // that answers "how much longer", which is what someone opening
                // this page mid-album wants.
                if (session.busy) {
                    LinearProgressIndicator(
                        progress = { session.fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .height(3.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                    Spacer(Modifier.height(8.dp))
                }

                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
            }
        }

        items(items, key = { it.videoId }, contentType = { "download-row" }) { item ->
            DownloadManagerRow(
                item = item,
                onCancel = { Downloads.cancel(item.videoId) },
                onRetry = { Downloads.enqueue(context, item.song, item.from) },
            )
        }
    }
}

/** One track: its cover, what it is, and where it has got to. */
@Composable
private fun DownloadManagerRow(
    item: DownloadSession.Item,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
) {
    val tokens = moe.susil.sonora.ui.theme.LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val rowShape = tokens.fieldShape
    val thumbShape = if (tokens.isBrutalist) tokens.thumbnailShape else RoundedCornerShape(8.dp)
    val progress = item.progress
    val failed = progress as? DownloadProgress.Failed

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (tokens.isBrutalist) {
                    Modifier
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(rowShape)
                        .background(colors.surface)
                        .border(1.5.dp, colors.outline, rowShape)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                } else {
                    Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(ART_SIZE), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = item.song.artworkAt(ROW_ART_PX),
                contentDescription = null,
                modifier = Modifier
                    .size(ART_SIZE)
                    .clip(thumbShape)
                    .then(
                        if (tokens.isBrutalist) Modifier.border(tokens.borderWidth, colors.outline, thumbShape)
                        else Modifier.thumbnailBorder(thumbShape),
                    )
                    .background(colors.surfaceVariant),
            )
            // A finished or failed track is stated over its own cover rather
            // than in a fourth column: the list is scanned for the odd one out,
            // and a mark on the artwork is what the eye actually lands on.
            if (progress.settled) {
                Box(
                    modifier = Modifier
                        .size(ART_SIZE)
                        .clip(thumbShape)
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (failed != null) {
                            Icons.Rounded.ErrorOutline
                        } else {
                            Icons.Rounded.DownloadDone
                        },
                        contentDescription = null,
                        tint = if (failed != null) {
                            colors.error
                        } else {
                            Color.White
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            ExplicitSongTitle(
                song = item.song,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground,
            )
            Text(
                // The release is worth naming where there is one: in a list of
                // forty rows off three albums, the credit alone does not say
                // which batch a row belongs to.
                text = listOfNotNull(
                    item.song.artist.takeIf { it.isNotBlank() },
                    item.from?.takeIf { it.isNotBlank() && it != item.song.artist },
                ).joinToString(" · ").ifBlank { stringResource(R.string.unknown_artist) },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            when (progress) {
                is DownloadProgress.Queued -> RowStatus(stringResource(R.string.queued))
                is DownloadProgress.Running -> {
                    LinearProgressIndicator(
                        // Indeterminate until the first response names a
                        // length — a bar frozen at nothing reads as broken.
                        progress = { progress.fraction },
                        color = if (tokens.isBrutalist) tokens.brandAccent(colors.surface) else colors.primary,
                        trackColor = if (tokens.isBrutalist) colors.surfaceVariant else colors.primary.copy(alpha = 0.18f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (tokens.isBrutalist) 8.dp else 3.dp)
                            .then(
                                if (tokens.isBrutalist) {
                                    Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .border(1.5.dp, colors.outline, RoundedCornerShape(4.dp))
                                } else Modifier,
                            ),
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                    Spacer(Modifier.height(3.dp))
                    RowStatus(
                        if (progress.fraction > 0f) {
                            stringResource(R.string.downloading_progress, (progress.fraction * 100).toInt())
                        } else {
                            stringResource(R.string.starting)
                        },
                    )
                }
                is DownloadProgress.Done -> RowStatus(stringResource(R.string.saved_to_sonora_folder))
                is DownloadProgress.Failed ->
                    RowStatus(progress.reason, MaterialTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.width(8.dp))
        // One control, and which one it is follows the row's state: a running
        // track can be stopped, a failed one can be asked for again, and a
        // finished one needs nothing at all.
        when {
            failed != null -> RowAction(Icons.Rounded.Refresh, stringResource(R.string.retry), onRetry)
            !progress.settled -> RowAction(Icons.Rounded.Close, stringResource(R.string.cancel), onCancel)
            else -> Spacer(Modifier.width(36.dp))
        }
    }
}

@Composable
private fun RowStatus(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun RowAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * The one line under the heading — what state the batch as a whole is in.
 *
 * Counts rather than a percentage: the page already draws the percentage as a
 * bar, and what a percentage cannot say is that thirty-nine of forty arrived and
 * one did not, which is the only outcome anybody needs to act on.
 */
@Composable
private fun DownloadSession.State.summary(): String {
    val waitingText = if (waiting > 0) {
        pluralStringResource(R.plurals.download_waiting_count, waiting, waiting)
    } else null
    val finishedText = if (finished > 0) {
        pluralStringResource(R.plurals.download_done_count, finished, finished)
    } else null
    val failedText = if (failed > 0) {
        pluralStringResource(R.plurals.download_failed_count, failed, failed)
    } else null
    val parts = listOfNotNull(waitingText, finishedText, failedText)
    return when {
        parts.isEmpty() -> voiceText(VoiceLine.NOTHING_DOWNLOADING, stringResource(R.string.nothing_downloading))
        busy -> parts.joinToString(" · ")
        failed > 0 -> parts.joinToString(" · ")
        else -> pluralStringResource(R.plurals.all_songs_downloaded, finished, finished)
    }
}

/** The progress ring in the bar, sized to the account photo beside it. */
private val RING_SIZE = 26.dp

/** The glyph inside that ring, small enough to leave the stroke clear. */
private val GLYPH_IN_RING = 15.dp

/** With no ring around it, the glyph is a normal bar icon. */
private val GLYPH_SIZE = 22.dp

/** A row's cover: under a track row's 52dp, since this is a status list. */
private val ART_SIZE = 44.dp
