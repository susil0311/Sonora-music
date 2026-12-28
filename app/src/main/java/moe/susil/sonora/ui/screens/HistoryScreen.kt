package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.personality.CrushAside
import moe.susil.sonora.ui.personality.occasional

import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import moe.susil.sonora.R

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.UiState
import moe.susil.sonora.data.model.playingRowMatcher
import moe.susil.sonora.ui.components.MessageState
import moe.susil.sonora.ui.components.ROW_DIVIDER_INSET
import moe.susil.sonora.ui.components.SongRow
import moe.susil.sonora.ui.components.songListSkeleton

/**
 * What the account has been listening to, most recent first.
 *
 * A plain list rather than a page with a header: no single cover stands for a
 * history, and borrowing one — the newest track's, say — would claim the page
 * belonged to it.
 *
 * Tapping a row plays it with the rest of the history behind it, so the list
 * doubles as a queue that has already been approved once. That is the useful
 * reading of a history: not a receipt, but everything worth playing again.
 */
@Composable
fun HistoryScreen(
    state: UiState<List<Song>>,
    listState: LazyListState,
    onSongClick: (List<Song>, Int) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onSongSwipe: (Song) -> Unit,
    onRetry: () -> Unit,
    onOpenHome: () -> Unit,
    contentPadding: PaddingValues,
    currentSong: Song? = null,
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        when (state) {
            is UiState.Loading -> songListSkeleton(count = 10, keyPrefix = "skeleton:history")

            is UiState.Error -> item(key = "history:message") {
                MessageState(
                    message = state.message,
                    actionLabel = stringResource(R.string.try_again),
                    onAction = onRetry,
                )
            }

            is UiState.Success -> {
                val songs = state.data
                if (songs.isEmpty()) {
                    item(key = "history:empty") {
                        MessageState(
                            message = voiceText(VoiceLine.HISTORY_EMPTY, stringResource(R.string.history_empty)),
                            actionLabel = stringResource(R.string.home),
                            onAction = onOpenHome,
                        )
                    }
                } else {
                    item(key = "history:summary") {
                        androidx.compose.material3.Text(
                            text = "${songs.size} ${if (songs.size == 1) "track" else "tracks"} · Most recent first" +
                                CrushAside.HISTORY.occasional("").let { if (it.isEmpty()) it else "\n$it" },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                start = moe.susil.sonora.ui.components.PAGE_GUTTER,
                                end = moe.susil.sonora.ui.components.PAGE_GUTTER,
                                top = 4.dp,
                                bottom = 10.dp,
                            ),
                        )
                    }
                }
                val isCurrentRow = playingRowMatcher(songs, currentSong)
                // The videoId alone is not a key here: the feed is deduplicated
                // on it, but a list keyed on something that could repeat is one
                // bad response away from a crash. The index makes it total.
                itemsIndexed(songs) { index, song ->
                    SongRow(
                        song = song,
                        onClick = { onSongClick(songs, index) },
                        onLongPress = { onSongLongPress(song) },
                        onSwipeToQueue = { onSongSwipe(song) },
                        isCurrent = isCurrentRow(song),
                        isPlaying = isCurrentRow(song) && isPlaying,
                        searchPlayingStyle = true,
                    )
                    if (index < songs.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = ROW_DIVIDER_INSET),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                }
            }
        }
    }
}

/** Keyed on both, for the reason given at the call site. */
private fun androidx.compose.foundation.lazy.LazyListScope.itemsIndexed(
    songs: List<Song>,
    row: @Composable (Int, Song) -> Unit,
) = items(
    count = songs.size,
    key = { "${songs[it].videoId}:$it" },
) { index -> row(index, songs[index]) }
