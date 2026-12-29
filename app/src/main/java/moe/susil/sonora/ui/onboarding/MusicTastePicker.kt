package moe.susil.sonora.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.unit.sp
import coil3.request.crossfade
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import moe.susil.sonora.ui.home.rememberTileArtwork
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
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
            Text(it, style = editorialHeading(34, 40, FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { heading() })
        }
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun MusicLanguagePicker(enabled: Boolean, modifier: Modifier = Modifier, showHeading: Boolean = true) {
    val taste by MusicTastePreferences.state.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val reduce = rememberOnboardingReduceMotion() || moe.susil.sonora.data.settings.AppSettings.lightweightMotion.collectAsStateWithLifecycle().value
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    val suggested = remember(locale) {
        val label = java.util.Locale.forLanguageTag(locale).getDisplayLanguage(java.util.Locale.ENGLISH)
        MusicLanguage.entries.firstOrNull { it.label.equals(label, ignoreCase = true) }
    }
    val ordered = remember(taste.languages, suggested) {
        MusicLanguage.entries.sortedBy { when {
            it in taste.languages -> 0
            it == suggested -> 1
            else -> 2
        } }
    }
    val title = if (showHeading) stringResource(R.string.setup_languages_question) else null
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f) 190.dp else 144.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "intro", span = { GridItemSpan(maxLineSpan) }) {
            TasteHeader(title, stringResource(if (showHeading) R.string.setup_languages_hint else R.string.taste_languages_body))
        }
        gridItems(ordered, key = { it.name }) { language ->
            LanguageTile(language, language in taste.languages, enabled, language == suggested,
                reduce, if (reduce) Modifier else Modifier.animateItem()) {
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
private fun LanguageTile(language: MusicLanguage, selected: Boolean, enabled: Boolean, suggested: Boolean, reduce: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val tint by androidx.compose.animation.animateColorAsState(
        if (selected) colors.primary else colors.surfaceContainerLow,
        animationSpec = if (reduce) snap() else tween(240), label = "Language selection")
    val halo by animateFloatAsState(if (selected) 8f else 0f,
        animationSpec = if (reduce) snap() else tween(240), label = "Language glow")
    Surface(
        modifier = modifier.graphicsLayer {
            shape = tokens.cardShape
            shadowElevation = halo.dp.toPx()
            ambientShadowColor = colors.primary
            spotShadowColor = colors.primary
        },
        shape = tokens.cardShape,
        color = tint,
        contentColor = if (selected) colors.onPrimary else colors.onSurface,
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp)
                .toggleable(selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(language.nativeLabel, style = MaterialTheme.typography.titleMedium,
                    fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
                if (language.nativeLabel != language.label) Text(language.label, style = MaterialTheme.typography.bodySmall)
                if (suggested && !selected) Text(stringResource(R.string.setup_device_language),
                    style = MaterialTheme.typography.labelSmall, color = colors.primary)
            }
            Box(Modifier.size(20.dp).graphicsLayer {
                val amount = (halo / 8f).coerceIn(0f, 1f)
                alpha = amount
                scaleX = .65f + .35f * amount
                scaleY = scaleX
            }) { Icon(Icons.Rounded.Check, null, Modifier.fillMaxSize()) }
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
    var searchRetry by remember { mutableIntStateOf(0) }
    var suggestionRetry by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf(emptyList<FavouriteArtist>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var completedQuery by remember { mutableStateOf("") }
    val input = query.trim()
    val languages = remember(taste.languages) {
        taste.languages.filter { it != MusicLanguage.OTHER }.sortedBy { it.ordinal }
            .ifEmpty { listOf(MusicLanguage.OTHER) }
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
        delay(350)
        val page = withTimeoutOrNull(8_000L) {
            YtMusicRepository.searchPage(input, SearchFilter.ARTISTS, anonymous = true)
        }
        error = page == null || page.isFailure
        results = catalogueArtists(page?.getOrNull()?.rows.orEmpty()).take(40)
        completedQuery = input
        loading = false
    }

    val reduce = rememberOnboardingReduceMotion() || moe.susil.sonora.data.settings.AppSettings.lightweightMotion.collectAsStateWithLifecycle().value
    val scope = rememberCoroutineScope()
    val permits = remember { Semaphore(3) }
    val gridState = rememberLazyGridState()
    val searchState = rememberLazyGridState()
    val grid = remember(languages) { mutableStateListOf<FavouriteArtist>().apply { addAll(taste.artists) } }
    val reasons = remember(languages) { mutableStateMapOf<String, String>() }
    val growing = remember(languages) { mutableStateMapOf<String, Job>() }
    val suggestions = remember(languages) { mutableStateMapOf<MusicLanguage, LanguageArtists>() }
    val nextPages = remember(languages) { mutableStateMapOf<MusicLanguage, Int>() }
    val failures = remember(languages) { mutableStateMapOf<MusicLanguage, Int>() }
    var paging by remember(languages) { mutableStateOf(false) }
    val loadingSeeds = languages.any { suggestions[it] == null || suggestions[it] == LanguageArtists.Loading }
    val failedSeeds = failures.isNotEmpty()
    val searching = input.isNotEmpty()
    LaunchedEffect(input) {
        if (searching) searchState.scrollToItem(0)
    }
    // Keep the cursor per language so search cancellation and retries don't replay completed pages.
    LaunchedEffect(languages, enabled, searching, suggestionRetry) {
        if (!enabled || searching) return@LaunchedEffect
        val slots = Semaphore(2)
        if (suggestionRetry > 0 && grid.isEmpty() && failures.isEmpty()) nextPages.clear()
        failures.clear()
        try {
            while (true) {
                val pending = languages.filter { language ->
                    val size = (suggestions[language] as? LanguageArtists.Ready)?.artists?.size ?: 0
                    (nextPages[language] ?: 0) < artistDiscoveryPages &&
                        size < ARTISTS_PER_LANGUAGE && !failures.containsKey(language)
                }
                if (pending.isEmpty()) break
                val initial = pending.filter { nextPages[it] == null }
                if (initial.isEmpty()) {
                    snapshotFlow {
                        val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                        grid.isEmpty() || last >= grid.size - 10
                    }.first { it }
                    paging = true
                }
                coroutineScope {
                    initial.ifEmpty { pending }.forEach { language ->
                        launch {
                            slots.withPermit {
                                val page = nextPages[language] ?: 0
                                if (page == 0) suggestions[language] = LanguageArtists.Loading
                                val result = FavouriteArtistDiscovery.forLanguage(language, page)
                                val previous = (suggestions[language] as? LanguageArtists.Ready)?.artists.orEmpty()
                                result.fold(
                                    onSuccess = { batch ->
                                        val merged = mergeArtistPage(previous, batch)
                                        suggestions[language] = LanguageArtists.Ready(merged)
                                        // Append only new IDs, including after concurrent inline recommendations.
                                        val existing = grid.mapTo(hashSetOf()) { it.id }
                                        grid.addAll(merged.drop(previous.size).filter { existing.add(it.id) })
                                        nextPages[language] = page + 1
                                    },
                                    onFailure = {
                                        failures[language] = page
                                        if (page == 0) suggestions[language] = LanguageArtists.Failed
                                    },
                                )
                            }
                        }
                    }
                }
                paging = false
                // Avoid a tight loop when cached pages contain only duplicates.
                if (initial.isEmpty()) delay(120)
            }
        } finally {
            paging = false
        }
    }

    fun toggle(artist: FavouriteArtist) {
        if (!enabled) return
        val picked = taste.artists.any { it.id == artist.id }
        if (!picked && taste.artists.size >= MusicTastePreferences.MAX_ARTISTS) return
        haptics.play(Haptic.Select)
        MusicTastePreferences.toggle(if (artist.artwork == null) artist.copy(artwork = ArtistPortraits.cached(artist.id)) else artist)
        if (picked) {
            growing.remove(artist.id)?.cancel()
            return
        }
        if (searching) {
            if (grid.none { it.id == artist.id }) grid.add(artist)
            query = ""
            focus.clearFocus()
        }
        if (growing.containsKey(artist.id)) return
        val task = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                val page = permits.withPermit {
                    withTimeoutOrNull(4500L) { YtMusicRepository.artistLanding(artist.id).getOrNull() }
                }
                val candidates = page?.let { relatedArtists(it, setOf(artist.id), limit = 48) }.orEmpty()
                fun available(items: List<FavouriteArtist>): List<FavouriteArtist> {
                    val selected = MusicTastePreferences.state.value.artists.mapTo(hashSetOf()) { it.id }
                    val at = grid.indexOfFirst { it.id == artist.id }
                    if (at < 0 || artist.id !in selected) return emptyList()
                    val last = grid.lastIndex
                    return recommendationsForPick(items, grid, selected + reasons.keys, maxOf(at, last))
                }
                val direct = available(candidates)
                val collaborators = if (direct.isEmpty()) {
                    permits.withPermit {
                        withTimeoutOrNull(4500L) {
                            val rows = YtMusicRepository.searchPage(artist.name, SearchFilter.SONGS, anonymous = true)
                                .getOrNull()?.rows.orEmpty()
                            artistCollaborators(artist.id, rows)
                        }.orEmpty()
                    }
                } else emptyList()
                currentCoroutineContext().ensureActive()
                val picks = direct.ifEmpty { available(candidates + collaborators) }
                if (picks.isEmpty()) return@launch
                // Never relocate a tile, even if another request filled it while we waited.
                val ids = grid.mapTo(hashSetOf()) { it.id }
                val fresh = picks.filter { ids.add(it.id) }
                fresh.forEach { reasons[it.id] = artist.name }
                grid.addAll(fresh)
            } finally {
                if (growing[artist.id] === coroutineContext[Job]) growing.remove(artist.id)
            }
        }
        growing[artist.id] = task
        task.start()
    }
    val visible: List<FavouriteArtist> = if (!searching) grid else if (completedQuery == input && !loading && !error) results else emptyList()
    val english = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "en"
    BoxWithConstraints(modifier.fillMaxSize()) {
        val compact = maxHeight < 410.dp || maxHeight < 520.dp &&
            androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f
        Column(Modifier.fillMaxSize().padding(top = 10.dp)) {
            if (showHeading && !compact) {
                TasteHeader(stringResource(R.string.setup_headphone_picks), stringResource(R.string.setup_artists_hint))
                Spacer(Modifier.height(14.dp))
            }
            TextField(
                value = query, onValueChange = { query = it.take(100) }, enabled = enabled,
                modifier = Modifier.fillMaxWidth(), singleLine = true, shape = tokens.fieldShape,
                label = if (compact && showHeading) {
                    { Text(stringResource(R.string.taste_artists_tab), Modifier.semantics { heading() }) }
                } else null,
                placeholder = { Text(stringResource(R.string.taste_artist_search)) },
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = colors.surfaceContainer, unfocusedContainerColor = colors.surfaceContainer,
                ),
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton(onClick = { query = "" }, enabled = enabled) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.taste_clear_search))
                    } }
                } else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(104.dp),
                state = if (searching) searchState else gridState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 12.dp),
            ) {
                if (searching && input.length < 2) item(key = "short", span = { GridItemSpan(maxLineSpan) }) {
                    Text(stringResource(R.string.taste_search_minimum), color = colors.onSurfaceVariant)
                }
                if ((searching && input.length >= 2 && (loading || completedQuery != input)) ||
                    (!searching && visible.isEmpty() && (loadingSeeds || paging))) {
                    items(12, key = { "placeholder:$it" }) {
                        Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1f).padding(6.dp)
                                .background(colors.surfaceContainerHigh, CircleShape))
                            Box(Modifier.padding(top = 10.dp).size(64.dp, 12.dp)
                                .background(colors.surfaceContainerHigh, CircleShape))
                        }
                    }
                }
                if (searching && input.length >= 2 && completedQuery == input && !loading && error) {
                    item(key = "search-error", span = { GridItemSpan(maxLineSpan) }) {
                        ArtistPickerMessage(stringResource(R.string.taste_search_failed), enabled) { searchRetry++ }
                    }
                }
                if (searching && input.length >= 2 && completedQuery == input && !loading && !error && visible.isEmpty()) {
                    item(key = "empty-search", span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            moe.susil.sonora.ui.screens.SonoraMascot(Modifier.size(84.dp))
                            Text(voiceText(VoiceLine.ARTIST_EMPTY, stringResource(R.string.taste_no_artists)), color = colors.onSurfaceVariant)
                        }
                    }
                }

                gridItems(visible, key = { "artist:${it.id}" }) { artist ->
                    val selected = taste.artists.any { it.id == artist.id }
                    val motion = if (reduce) Modifier else Modifier.animateItem(
                        fadeInSpec = tween(320, delayMillis = 60),
                        placementSpec = spring(dampingRatio = .85f, stiffness = 380f),
                        fadeOutSpec = tween(160),
                    )
                    ArtistTile(artist, selected,
                        enabled && (selected || taste.artists.size < MusicTastePreferences.MAX_ARTISTS),
                        motion, reduce, growing.containsKey(artist.id),
                        if (searching) null else reasons[artist.id], english) { toggle(artist) }
                }
                if (!searching && paging && grid.isNotEmpty()) {
                    item(key = "more-artists", span = { GridItemSpan(maxLineSpan) }) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
                if (!searching && (failedSeeds || (grid.isEmpty() && !loadingSeeds && !paging))) {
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
private fun ArtistTile(artist: FavouriteArtist, selected: Boolean, enabled: Boolean, modifier: Modifier,
    reduce: Boolean, busy: Boolean, reason: String?, english: Boolean, onToggle: () -> Unit) {
    val tokens = LocalDesignTokens.current
    val colors = MaterialTheme.colorScheme
    val accent = tokens.brandAccent(colors.background)
    var portrait by remember(artist.id, artist.artwork) {
        mutableStateOf(artist.artwork?.takeIf { it.isNotBlank() } ?: ArtistPortraits.cached(artist.id))
    }
    LaunchedEffect(artist.id, artist.artwork, enabled) {
        if (enabled && portrait == null) portrait = ArtistPortraits.load(artist.id)
    }
    val tile = rememberTileArtwork(portrait)
    val artwork = remember(tile, reduce) {
        if (reduce) tile else tile?.newBuilder()?.crossfade(180)?.build()
    }
    val scale by animateFloatAsState(if (selected) .96f else 1f,
        animationSpec = if (reduce) snap() else spring(dampingRatio = .55f, stiffness = 420f),
        label = "artist portrait")
    val ring by androidx.compose.animation.animateColorAsState(
        if (selected) accent else Color.Transparent,
        animationSpec = if (reduce) snap() else tween(180), label = "artist selection")
    Column(modifier.padding(horizontal = 2.dp, vertical = 8.dp)
        .toggleable(selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() }),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            Box(Modifier.fillMaxSize().border(3.dp, ring, CircleShape).padding(4.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(CircleShape).background(colors.primaryContainer), contentAlignment = Alignment.Center) {
                Text(artist.name.take(1).uppercase(), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer)
                if (artwork != null) AsyncImage(model = artwork, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            if (busy && !reduce) CircularProgressIndicator(Modifier.fillMaxSize(),
                color = colors.onSurface, strokeWidth = 3.dp, trackColor = Color.Transparent)
            androidx.compose.animation.AnimatedVisibility(
                visible = selected, modifier = Modifier.align(Alignment.BottomEnd),
                enter = if (reduce) androidx.compose.animation.EnterTransition.None else
                    androidx.compose.animation.scaleIn(spring(dampingRatio = .5f, stiffness = 500f)) +
                        androidx.compose.animation.fadeIn(),
                exit = if (reduce) androidx.compose.animation.ExitTransition.None else
                    androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut(),
            ) {
                Box(Modifier.size(28.dp).border(2.dp, colors.background, CircleShape)
                    .background(accent, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = colors.background)
                }
            }
        }
        Text(artist.name, modifier = Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center, maxLines = if (reason == null) 2 else 1, overflow = TextOverflow.Ellipsis)
        if (reason != null) Text(if (english) "Like $reason" else stringResource(R.string.taste_related_to, reason),
            style = MaterialTheme.typography.labelSmall, color = accent, maxLines = 1,
            textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
    }
}
