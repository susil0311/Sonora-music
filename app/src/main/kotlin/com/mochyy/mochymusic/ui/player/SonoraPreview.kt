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
import com.mochyy.mochymusic.R
import androidx.compose.ui.res.stringResource
import com.mochyy.mochymusic.lyrics.LyricsUtils
import com.mochyy.mochymusic.ui.player.styles.rememberStyleLyrics

@Composable
internal fun SonoraPreview(
    lyricsOpen: Boolean,
    open: () -> Unit,
    changeSource: () -> Unit,
) {
    val connection = LocalPlayerConnection.current ?: return
    val lyrics = rememberStyleLyrics(readings = true)
    val metadata by connection.mediaMetadata.collectAsState()
    val lines = lyrics.lines
    val entity by connection.currentLyrics.collectAsState(initial = null)
    val loaded = metadata != null && entity?.id == metadata?.id
    val progress = connection.progressState.collectAsState()
    val offset = connection.lyricsOffsetMs.collectAsState()
    val current by remember(lines, connection) {
        derivedStateOf {
            if (lines.isEmpty()) -1 else LyricsUtils.findCurrentLineIndex(lines, progress.value.position + offset.value)
        }
    }
    val provider = entity?.provider?.takeIf {
        loaded && it.isNotBlank() && it != "Unknown" &&
            it != com.mochyy.mochymusic.lyrics.LyricsHelper.NoConnectionProvider &&
            it != com.mochyy.mochymusic.lyrics.LyricsHelper.NotReadyProvider
    }
    val label = when {
        lyricsOpen -> provider ?: stringResource(R.string.settings_lyrics_sources)
        !loaded || lyrics.mediaId != metadata?.id -> stringResource(R.string.widget_np_lyrics_loading)
        else -> lines.getOrNull(current)?.text ?: stringResource(R.string.lyrics)
    }
    // Keep the same measured line while fetching, switching songs or viewing the queue.
    Row(
        Modifier.fillMaxWidth().heightIn(min = 32.dp)
            .clickable(onClick = if (lyricsOpen) changeSource else open)
            .padding(horizontal = SonoraGutter, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.8f), modifier = Modifier.weight(1f, fill = false),
        )
        Text("  ›", fontSize = 20.sp, lineHeight = 24.sp, color = Color.White.copy(alpha = 0.65f))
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

@Composable
internal fun SonoraStreamStats(open: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val metadata by connection.mediaMetadata.collectAsState()
    val id = metadata?.id ?: return
    key(id) {
        val facts by remember(connection, id) { connection.streamFacts(id) }.collectAsState(initial = null)
        val format by connection.currentFormat.collectAsState()
        val stream = facts
        if (stream != null) {
            val label = stream.describe(format?.takeIf { it.id == id && !stream.fromModule })
            if (label != null) {
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = androidx.compose.ui.text.TextStyle(
                        shadow = androidx.compose.ui.graphics.Shadow(color = Color.Black, blurRadius = 8f),
                    ),
                    modifier = Modifier.clickable(onClick = open).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
