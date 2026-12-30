package com.mochyy.mochymusic.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.constants.PlayerHorizontalPadding
import com.mochyy.mochymusic.lyrics.LyricsUtils
import com.mochyy.mochymusic.ui.player.styles.rememberStyleLyrics

@Composable
internal fun SonoraPreview(visible: () -> Boolean, open: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val lyrics = rememberStyleLyrics(readings = true)
    val metadata by connection.mediaMetadata.collectAsState()
    val lines = lyrics.lines
    if (lines.isEmpty() || lyrics.mediaId != metadata?.id) return
    val progress = connection.progressState.collectAsState()
    val offset = connection.lyricsOffsetMs.collectAsState()
    val current by remember(lines, connection) {
        derivedStateOf {
            LyricsUtils.findCurrentLineIndex(lines, progress.value.position + offset.value)
                .coerceIn(0, lines.lastIndex)
        }
    }
    // Reserve the same space through page transitions so the seek bar stays anchored.
    Box(Modifier.fillMaxWidth().height(44.dp)) {
        if (visible()) {
            Row(
                Modifier.fillMaxSize().clickable(onClick = open)
                    .padding(horizontal = PlayerHorizontalPadding).padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    lines[current].text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.8f), modifier = Modifier.weight(1f, fill = false),
                )
                Text("  ›", fontSize = 20.sp, color = Color.White.copy(alpha = 0.65f))
            }
        }
    }
}

@Composable
internal fun SonoraOrigin(modifier: Modifier, open: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val queue by connection.queueSnapshot.collectAsState()
    val title = queue.title?.takeIf { it.isNotBlank() } ?: return
    Text(
        text = androidx.compose.ui.res.stringResource(com.mochyy.mochymusic.R.string.s3_playing_from, title),
        color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
        fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(
            color = Color.Black, blurRadius = 8f,
        )),
        modifier = modifier.widthIn(max = 280.dp).clickable(onClick = open).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
