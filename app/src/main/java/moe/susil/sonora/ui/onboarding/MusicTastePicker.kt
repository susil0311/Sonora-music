package moe.susil.sonora.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import moe.susil.sonora.R
import moe.susil.sonora.data.*
import moe.susil.sonora.data.model.SearchFilter
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.personality.VoiceLine
import moe.susil.sonora.ui.personality.voiceText
import moe.susil.sonora.ui.theme.LocalDesignTokens

@Composable
private fun TasteHeader(title: String?, body: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        title?.let {
            Text(it, style = editorialHeading(32, 38, FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() })
        }
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun MusicLanguagePicker(enabled: Boolean, modifier: Modifier = Modifier, showHeading: Boolean = true) {
    val taste by MusicTastePreferences.state.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val title = if (showHeading) voiceText(VoiceLine.TASTE_LANGUAGES_TITLE,
        stringResource(R.string.taste_languages_title)) else null
    LazyVerticalGrid(
        columns = GridCells.Adaptive(132.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "intro", span = { GridItemSpan(maxLineSpan) }) {
            TasteHeader(title, stringResource(R.string.taste_languages_body))
        }
        gridItems(MusicLanguage.entries, key = { it.name }) { language ->
            LanguageTile(language, language in taste.languages, enabled) {
                haptics.play(Haptic.Select)
                MusicTastePreferences.toggle(language)
            }
        }
        item(key = "optional", span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (MusicLanguage.OTHER in taste.languages) Text(stringResource(R.string.taste_other_help),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                Text(stringResource(R.string.taste_optional), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun LanguageTile(language: MusicLanguage, selected: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val accent = tokens.brandAccent(colors.background)
    Surface(
        shape = tokens.cardShape,
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        border = BorderStroke(if (selected) tokens.borderWidth.coerceAtLeast(1.5.dp) else tokens.borderWidth,
            if (selected) accent else colors.outlineVariant),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp)
                .toggleable(selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(language.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (language.nativeLabel != language.label) Text(language.nativeLabel,
                    style = MaterialTheme.typography.bodySmall)
            }
            if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
        }
    }
}

private sealed interface LanguageArtists {
    data object Loading : LanguageArtists
    data class Ready(val artists: List<FavouriteArtist>) : LanguageArtists
    data object Failed : LanguageArtists
}

@Composable
internal fun FavouriteArtistPicker(enabled: Boolean, modifier: Modifier = Modifier, showHeading: Boolean = true) {
    val taste by MusicTastePreferences.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val haptics = rememberHaptics()
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var languageFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var searchRetry by remember { mutableIntStateOf(0) }
    var suggestionRetry by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf(emptyList<FavouriteArtist>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var completedQuery by remember { mutableStateOf("") }
    val suggestions = remember { mutableStateMapOf<MusicLanguage, LanguageArtists>() }
    val portraitPermits = remember { Semaphore(2) }
    val portraits = remember { mutableMapOf<String, String?>() }
    val input = query.trim()
    val languages = remember(taste.languages) {
        taste.languages.filter { it != MusicLanguage.OTHER }.sortedBy { it.ordinal }
    }
    val activeLanguage = languages.find { it.name == languageFilter }
    val languagesInView = activeLanguage?.let { listOf(it) } ?: languages

    // One independent metadata lookup per chosen language, two in flight.
    // Stop suggestions while the listener searches or leaves this screen.
    // Already completed results survive typing; the process cache covers Back.
    LaunchedEffect(languages, enabled, input.isEmpty(), suggestionRetry) {
        suggestions.keys.toList().filterNot { it in languages }.forEach { suggestions.remove(it) }
        if (!enabled || input.isNotEmpty()) return@LaunchedEffect
        val pending = languages.filter { suggestions[it] !is LanguageArtists.Ready }
        val permits = Semaphore(2)
        coroutineScope {
            pending.forEach { language ->
                suggestions[language] = LanguageArtists.Loading
                launch {
                    permits.withPermit {
                        val found = FavouriteArtistDiscovery.forLanguage(language)
                        suggestions[language] = found.fold(
                            onSuccess = { LanguageArtists.Ready(it) },
                            onFailure = { LanguageArtists.Failed },
                        )
                    }
                }
            }
        }
    }

    // The manual search is independent of the language filter. A listener can
    // always add artists outside their selected languages, without signing in.
    LaunchedEffect(input, searchRetry, enabled) {
        if (!enabled || input.length < 2) {
            results = emptyList()
            completedQuery = ""
            loading = false
            error = false
            return@LaunchedEffect
        }
        loading = true
        error = false
        delay(320)
        val page = withTimeoutOrNull(8_000L) {
            YtMusicRepository.searchPage(input, SearchFilter.ARTISTS, anonymous = true)
        }
        error = page == null || page.isFailure
        results = catalogueArtists(page?.getOrNull()?.rows.orEmpty()).take(40)
        completedQuery = input
        loading = false
    }

    // Keep scroll and search saved across onboarding-page navigation; reset
    // the result position only when the query or language actually changes.
    val gridState = rememberLazyGridState()
    var previousFilterKey by rememberSaveable { mutableStateOf("") }
    val filterKey = if (input.isNotEmpty()) "search:$input" else "language:${activeLanguage?.name.orEmpty()}"
    LaunchedEffect(filterKey) {
        if (previousFilterKey != filterKey) {
            gridState.scrollToItem(0)
            previousFilterKey = filterKey
        }
    }

    val anchor = taste.artists.lastOrNull()
    val relatedCache = remember { linkedMapOf<String, List<FavouriteArtist>>() }
    var related by remember(anchor?.id) { mutableStateOf(emptyList<FavouriteArtist>()) }
    LaunchedEffect(anchor?.id, enabled, input.isEmpty(), taste.artists.size) {
        if (!enabled || input.isNotEmpty() || anchor == null ||
            taste.artists.size >= MusicTastePreferences.MAX_ARTISTS) return@LaunchedEffect
        relatedCache[anchor.id]?.let { related = it; return@LaunchedEffect }
        delay(280)
        val page = withTimeoutOrNull(4_500L) {
            YtMusicRepository.artistLanding(anchor.id).getOrNull()
        } ?: return@LaunchedEffect
        val found = relatedArtists(page, setOf(anchor.id))
        if (found.isNotEmpty()) {
            if (relatedCache.size >= 20) relatedCache.remove(relatedCache.keys.first())
            relatedCache[anchor.id] = found
            related = found
        }
    }

    fun toggle(artist: FavouriteArtist) {
        if (!enabled) return
        val selected = taste.artists.any { it.id == artist.id }
        if (!selected && taste.artists.size >= MusicTastePreferences.MAX_ARTISTS) return
        haptics.play(Haptic.Select)
        MusicTastePreferences.toggle(artist)
        // Keep the current results and viewport while picking multiple artists.
    }

    val suggestedArtists = wovenArtists(languagesInView.map { language ->
        (suggestions[language] as? LanguageArtists.Ready)?.artists.orEmpty()
    })
    val suggestionLoading = languagesInView.any { suggestions[it] == null || suggestions[it] == LanguageArtists.Loading }
    val suggestionFailed = languagesInView.any { suggestions[it] == LanguageArtists.Failed }
    val searching = input.isNotEmpty()
    val visible = if (searching) {
        if (completedQuery == input && !loading && !error) results else emptyList()
    } else suggestedArtists
    // Deduplicate the footer, never remove or reorder tiles in the main grid.
    val recommendations = if (!searching && taste.artists.size < MusicTastePreferences.MAX_ARTISTS) {
        val excluded = suggestedArtists.mapTo(mutableSetOf()) { it.id }
        taste.artists.mapTo(excluded) { it.id }
        related.filterNot { it.id in excluded }
    } else emptyList()
    val title = if (showHeading) voiceText(VoiceLine.TASTE_ARTISTS_TITLE,
        stringResource(R.string.taste_artists_title)) else null

    BoxWithConstraints(modifier.fillMaxSize()) {
        val compact = maxHeight < 350.dp
        val showSelected = maxHeight >= 200.dp
        Column(Modifier.fillMaxSize().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!compact) TasteHeader(title, stringResource(R.string.taste_artists_body))
            OutlinedTextField(
                value = query, onValueChange = { query = it.take(100) }, enabled = enabled,
                modifier = Modifier.fillMaxWidth(), singleLine = true, shape = tokens.fieldShape,
                label = { Text(stringResource(R.string.taste_artist_search)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton(onClick = { query = "" }, enabled = enabled) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.taste_clear_search))
                    } }
                } else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            )
            if (showSelected) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item {
                        Text(stringResource(R.string.taste_artist_count, taste.artists.size, MusicTastePreferences.MAX_ARTISTS),
                            color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    }
                    rowItems(taste.artists, key = { it.id }) { artist ->
                        InputChip(selected = true, enabled = enabled, onClick = { toggle(artist) },
                            shape = tokens.fieldShape, label = {
                                Text(artist.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 140.dp))
                            }, trailingIcon = {
                                Icon(Icons.Rounded.Close, stringResource(R.string.taste_remove_artist, artist.name),
                                    Modifier.size(16.dp))
                            })
                    }
                }
            }
            if (!searching && languages.isNotEmpty() && !compact) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item(key = "all") {
                        FilterChip(selected = activeLanguage == null, enabled = enabled, shape = tokens.fieldShape,
                            onClick = { haptics.play(Haptic.Select); languageFilter = null },
                            label = { Text(stringResource(R.string.taste_all_languages)) })
                    }
                    rowItems(languages, key = { it.name }) { language ->
                        FilterChip(selected = activeLanguage == language, enabled = enabled, shape = tokens.fieldShape,
                            onClick = { haptics.play(Haptic.Select); languageFilter = language.name },
                            label = { Text(language.label) })
                    }
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(100.dp),
                state = gridState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (searching && input.length < 2) item(key = "short", span = { GridItemSpan(maxLineSpan) }) {
                    Text(stringResource(R.string.taste_search_minimum), color = colors.onSurfaceVariant)
                }
                if (searching && input.length >= 2 && (loading || completedQuery != input)) {
                    item(key = "searching", span = { GridItemSpan(maxLineSpan) }) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
                if (searching && input.length >= 2 && completedQuery == input && !loading && error) {
                    item(key = "search-error", span = { GridItemSpan(maxLineSpan) }) {
                        ArtistPickerMessage(stringResource(R.string.taste_search_failed), enabled) { searchRetry++ }
                    }
                }
                if (searching && input.length >= 2 && completedQuery == input && !loading && !error && visible.isEmpty()) {
                    item(key = "empty-search", span = { GridItemSpan(maxLineSpan) }) {
                        Text(stringResource(R.string.taste_no_artists), color = colors.onSurfaceVariant)
                    }
                }

                if (!searching && languages.isNotEmpty()) {
                    item(key = "suggestions-heading", span = { GridItemSpan(maxLineSpan) }) {
                        Text(stringResource(R.string.taste_suggested_artists),
                            style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                    }
                    if (suggestionLoading) item(key = "suggestion-loading", span = { GridItemSpan(maxLineSpan) }) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
                if (!searching && languages.isEmpty() && recommendations.isEmpty()) {
                    item(key = "no-languages", span = { GridItemSpan(maxLineSpan) }) {
                        Text(stringResource(R.string.taste_artist_hint), color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (!searching && languages.isNotEmpty() && !suggestionLoading && !suggestionFailed && suggestedArtists.isEmpty()) {
                    item(key = "empty-suggestions", span = { GridItemSpan(maxLineSpan) }) {
                        Text(stringResource(R.string.taste_suggestions_empty), color = colors.onSurfaceVariant)
                    }
                }
                gridItems(visible, key = { "artist:${it.id}" }) { artist ->
                    val selected = taste.artists.any { it.id == artist.id }
                    ArtistTile(artist, portraits, portraitPermits, selected, enabled && (selected || taste.artists.size < MusicTastePreferences.MAX_ARTISTS)) {
                        toggle(artist)
                    }
                }
                if (anchor != null && recommendations.isNotEmpty()) {
                    item(key = "related-title", span = { GridItemSpan(maxLineSpan) }) {
                        Text(stringResource(R.string.taste_related_to, anchor.name),
                            style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                    }
                    gridItems(recommendations, key = { "related:${it.id}" }) { artist ->
                        ArtistTile(artist, portraits, portraitPermits, false, enabled) { toggle(artist) }
                    }
                }
                if (!searching && suggestionFailed) {
                    item(key = "suggestion-error", span = { GridItemSpan(maxLineSpan) }) {
                        ArtistPickerMessage(stringResource(R.string.taste_suggestions_failed), enabled) { suggestionRetry++ }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistPickerMessage(message: String, enabled: Boolean, retry: () -> Unit) {
    Column {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = retry, enabled = enabled) { Text(stringResource(R.string.retry)) }
    }
}

@Composable
private fun ArtistTile(artist: FavouriteArtist, portraits: MutableMap<String, String?>,
    permits: Semaphore, selected: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val accent = tokens.brandAccent(colors.background)
    var portrait by remember(artist.id, artist.artwork) {
        mutableStateOf(artist.artwork?.takeIf { it.isNotBlank() } ?: portraits[artist.id])
    }
    LaunchedEffect(artist.id, artist.artwork, enabled) {
        if (!enabled || portrait != null || portraits.containsKey(artist.id)) return@LaunchedEffect
        delay(350)
        permits.withPermit {
            if (!portraits.containsKey(artist.id)) {
                val page = withTimeoutOrNull(4500L) {
                    YtMusicRepository.artistLanding(artist.id).getOrNull()
                } ?: return@withPermit
                if (portraits.size >= 96) portraits.clear()
                portraits[artist.id] = page.thumbnailUrl?.takeIf { it.startsWith("https://") }
            }
            portrait = portraits[artist.id]
        }
    }
    Surface(
        shape = tokens.cardShape,
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        border = BorderStroke(if (selected) tokens.borderWidth.coerceAtLeast(1.5.dp) else tokens.borderWidth,
            if (selected) accent else colors.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth()
            .toggleable(selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(tokens.artworkShape)
                .background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
                Text(artist.name.take(1).uppercase(), color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.headlineMedium)
                if (portrait != null) AsyncImage(model = portrait, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (selected) Surface(
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(26.dp),
                    shape = tokens.fieldShape, color = colors.surface, contentColor = colors.onSurface,
                    border = BorderStroke(1.dp, accent),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
                Text(artist.name, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
