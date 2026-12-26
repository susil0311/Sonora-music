package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import moe.susil.sonora.R
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.settings.LibrarySort
import moe.susil.sonora.data.spotify.SpotifyLibrary
import moe.susil.sonora.data.spotify.SpotifyPlaylist
import moe.susil.sonora.sharedui.resources.Res
import moe.susil.sonora.sharedui.resources.spotify_logo
import moe.susil.sonora.ui.components.MessageState
import moe.susil.sonora.ui.components.PAGE_GUTTER
import moe.susil.sonora.ui.components.PullToRefresh
import moe.susil.sonora.ui.components.rememberFilteredPlaylists
import moe.susil.sonora.ui.icons.SonoraIcons
import org.jetbrains.compose.resources.painterResource

/**
 * The signed-in Spotify account's playlists. A tap opens one as an ordinary
 * playlist page ([onOpenPlaylist]) — this screen is only the way in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotifyLibraryScreen(
    onOpenPlaylist: (SpotifyPlaylist) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenTokenSetup: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cookie by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()
    // The token stays in memory only. Changing it invalidates every result
    // and pending error before the new account's request starts.
    var playlists by remember(cookie) { mutableStateOf<List<SpotifyPlaylist>>(emptyList()) }
    var loading by remember(cookie) { mutableStateOf(cookie.isNotBlank()) }
    var loaded by remember(cookie) { mutableStateOf(false) }
    var refreshing by remember(cookie) { mutableStateOf(false) }
    var error by remember(cookie) { mutableStateOf<String?>(null) }
    var reloadKey by remember(cookie) { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.DEFAULT) }
    val pullState = rememberPullToRefreshState()

    LaunchedEffect(cookie, reloadKey) {
        if (cookie.isBlank()) {
            playlists = emptyList()
            error = null
            loading = false
            refreshing = false
            return@LaunchedEffect
        }
        val account = cookie
        if (!loaded) loading = true else refreshing = true
        error = null
        try {
            val result = SpotifyLibrary.playlists()
            coroutineContext.ensureActive()
            if (AppSettings.spotifySpdcToken.value == account) {
                playlists = result
                loaded = true
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            coroutineContext.ensureActive()
            if (AppSettings.spotifySpdcToken.value == account) {
                error = failure.message ?: context.getString(R.string.spotify_library_load_failed)
            }
        } finally {
            if (AppSettings.spotifySpdcToken.value == account) {
                loading = false
                refreshing = false
            }
        }
    }

    val ordered = remember(playlists, sort) {
        when (sort) {
            LibrarySort.DEFAULT -> playlists
            LibrarySort.TITLE_ASC -> playlists.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            LibrarySort.TITLE_DESC -> playlists.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.name })
        }
    }
    val shownPlaylists = rememberFilteredPlaylists(ordered, query) { it.name }

    PullToRefresh(
        refreshing = refreshing,
        onRefresh = { reloadKey++ },
        state = pullState,
        modifier = modifier,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            item(key = "header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = PAGE_GUTTER, end = PAGE_GUTTER, top = 8.dp, bottom = 10.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.spotify_logo),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(38.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.spotify),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        if (cookie.isNotBlank() && playlists.isNotEmpty()) {
                            Text(
                                text = pluralStringResource(R.plurals.spotify_playlists_count, playlists.size, playlists.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (cookie.isNotBlank() && playlists.isNotEmpty()) {
                        val nextSort = when (sort) {
                            LibrarySort.DEFAULT -> LibrarySort.TITLE_ASC
                            LibrarySort.TITLE_ASC -> LibrarySort.TITLE_DESC
                            LibrarySort.TITLE_DESC -> LibrarySort.DEFAULT
                        }
                        Surface(
                            onClick = { sort = nextSort },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = stringResource(R.string.sort_library),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = when (sort) {
                                        LibrarySort.DEFAULT -> stringResource(R.string.sort_default)
                                        LibrarySort.TITLE_ASC -> "A–Z"
                                        LibrarySort.TITLE_DESC -> "Z–A"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            if (cookie.isBlank()) {
                item(key = "connect") {
                    Column(Modifier.padding(horizontal = PAGE_GUTTER)) {
                        Text(
                            text = stringResource(R.string.spotify_connect_subtitle),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onOpenLogin) {
                            Text(stringResource(R.string.spotify_sign_in))
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onOpenTokenSetup) {
                            Text(stringResource(R.string.spotify_use_spdc_token))
                        }
                    }
                }
            } else {
                if (playlists.isNotEmpty()) {
                    item(key = "filter") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PAGE_GUTTER)
                                .padding(bottom = 10.dp)
                                .height(44.dp)
                                .clip(RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.fieldRadius))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                .border(
                                    0.5.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.fieldRadius),
                                )
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = SonoraIcons.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Box(Modifier.weight(1f)) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.spotify_filter_hint),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BasicTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onBackground,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (query.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable { query = "" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.clear_search),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (loading) {
                    item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                error?.let { message ->
                    item(key = "error") {
                        MessageState(
                            message = message,
                            actionLabel = stringResource(R.string.retry),
                            onAction = { reloadKey++ },
                        )
                    }
                }
                if (loaded && !loading && !refreshing && error == null && playlists.isEmpty()) {
                    item(key = "empty-account") {
                        MessageState(
                            message = voiceText(VoiceLine.SPOTIFY_LIBRARY_EMPTY, stringResource(R.string.spotify_library_empty)),
                            actionLabel = stringResource(R.string.retry),
                            onAction = { reloadKey++ },
                        )
                    }
                }
                if (!loading && error == null && playlists.isNotEmpty() && shownPlaylists.isEmpty()) {
                    item(key = "empty-filter") {
                        MessageState(message = stringResource(R.string.spotify_no_playlists_match, query))
                    }
                }
                items(shownPlaylists, key = { it.id }) { item ->
                    LibraryRow(
                        title = item.name,
                        subtitle = item.owner.orEmpty(),
                        imageUrl = item.imageUrl,
                        onClick = { onOpenPlaylist(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(
    title: String,
    subtitle: String,
    imageUrl: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(moe.susil.sonora.ui.theme.MidnightTokens.thumbnailRadius)),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
