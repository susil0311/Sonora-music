package moe.susil.sonora.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import moe.susil.sonora.R
import moe.susil.sonora.data.*
import moe.susil.sonora.data.model.BrowseType
import moe.susil.sonora.data.model.SearchFilter
import moe.susil.sonora.data.model.SearchResult
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.theme.LocalDesignTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MusicLanguagePicker(enabled: Boolean, modifier: Modifier = Modifier, showHeading: Boolean = true) {
    val taste by MusicTastePreferences.state.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val shape = LocalDesignTokens.current.fieldShape
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (showHeading) Text(stringResource(R.string.taste_languages_title), style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.taste_languages_body), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MusicLanguage.entries.forEach { language ->
                FilterChip(selected = language in taste.languages, enabled = enabled, shape = shape,
                    onClick = {
                        haptics.play(Haptic.Select)
                        MusicTastePreferences.toggle(language)
                    }, label = { Text(language.label) })
            }
        }
        Text(stringResource(R.string.taste_optional), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FavouriteArtistPicker(enabled: Boolean, modifier: Modifier = Modifier, showHeading: Boolean = true) {
    val taste by MusicTastePreferences.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val haptics = rememberHaptics()
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf(emptyList<FavouriteArtist>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var completedQuery by remember { mutableStateOf("") }
    val input = query.trim()
    LaunchedEffect(input, retry, enabled) {
        results = emptyList()
        completedQuery = ""
        error = false
        loading = false
        if (!enabled || input.length < 2) return@LaunchedEffect
        loading = true
        delay(320)
        val page = withTimeoutOrNull(8_000L) {
            YtMusicRepository.searchPage(input, SearchFilter.ARTISTS, anonymous = true)
        }
        error = page == null || page.isFailure
        results = page?.getOrNull()?.rows.orEmpty().mapNotNull { result ->
            val item = (result as? SearchResult.Browse)?.item ?: return@mapNotNull null
            if (item.type != BrowseType.ARTIST) return@mapNotNull null
            FavouriteArtist(item.browseId, item.title, item.thumbnailUrl)
                .takeIf(MusicTastePreferences::valid)
        }.distinctBy { it.id }.take(30)
        completedQuery = input
        loading = false
    }
    fun toggle(artist: FavouriteArtist) {
        if (!enabled) return
        haptics.play(Haptic.Select)
        MusicTastePreferences.toggle(artist)
    }

    LazyColumn(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 8.dp)) {
        item(key = "intro") {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (showHeading) Text(stringResource(R.string.taste_artists_title), style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { heading() })
                Text(stringResource(R.string.taste_artists_body), style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
        item(key = "search") {
            OutlinedTextField(query, { query = it.take(100) }, enabled = enabled,
                modifier = Modifier.fillMaxWidth(), singleLine = true, shape = tokens.fieldShape,
                label = { Text(stringResource(R.string.taste_artist_search)) })
        }
        if (taste.artists.isNotEmpty()) item(key = "chosen") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.taste_artist_count, taste.artists.size, MusicTastePreferences.MAX_ARTISTS),
                    style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    taste.artists.forEach { artist ->
                        FilterChip(selected = true, enabled = enabled, onClick = { toggle(artist) }, shape = tokens.fieldShape,
                            label = { Text(artist.name, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                    }
                }
            }
        }
        if (input.isEmpty()) item(key = "hints") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.taste_artist_hint), style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    taste.languages.filter { it != MusicLanguage.OTHER }.sortedBy { it.ordinal }.forEach { language ->
                        AssistChip(enabled = enabled, onClick = {
                            query = "${language.label} music"
                            focus.clearFocus()
                        }, label = { Text(language.label) }, shape = tokens.fieldShape)
                    }
                }
            }
        }
        if (input.length >= 2 && (loading || completedQuery != input)) item(key = "loading") {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (input.length >= 2 && completedQuery == input && error) item(key = "error") {
            Column {
                Text(stringResource(R.string.taste_search_failed), color = colors.onSurfaceVariant)
                TextButton(enabled = enabled, onClick = { retry++ }) { Text(stringResource(R.string.retry)) }
            }
        }
        if (input.length >= 2 && completedQuery == input && !error && results.isEmpty()) item(key = "empty") {
            Text(stringResource(R.string.taste_no_artists), color = colors.onSurfaceVariant)
        }
        if (completedQuery == input) items(results, key = { "artist:" + it.id }) { artist ->
            val selected = taste.artists.any { it.id == artist.id }
            val available = enabled && (selected || taste.artists.size < MusicTastePreferences.MAX_ARTISTS)
            val shape = tokens.cardShape
            Surface(shape = shape, color = colors.surfaceContainerLow,
                border = if (selected) BorderStroke(tokens.borderWidth.coerceAtLeast(1.dp),
                    tokens.brandAccent(colors.background)) else null) {
                Row(Modifier.fillMaxWidth().toggleable(selected, enabled = available, role = Role.Checkbox,
                    onValueChange = { toggle(artist) }).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(modifier = Modifier.size(52.dp), shape = tokens.artworkShape, color = colors.surfaceVariant) {
                        if (artist.artwork != null) AsyncImage(model = artist.artwork, contentDescription = null,
                            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Box(contentAlignment = Alignment.Center) {
                            Text(artist.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Text(artist.name, Modifier.weight(1f), color = colors.onSurface,
                        style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Checkbox(selected, onCheckedChange = null, enabled = available)
                }
            }
        }
    }
}
