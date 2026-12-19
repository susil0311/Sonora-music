package moe.susil.sonora

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.collect
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import moe.susil.sonora.ui.theme.rememberArtworkPalette
import moe.susil.sonora.ui.onboarding.OnboardingType

private val palettes = listOf("Classic", "Midnight", "Pearl", "Aurora", "Dynamic")
private val accents = listOf("Auto", "Coral", "Iris", "Ocean", "Jade")
private val LocalLook = staticCompositionLocalOf { Triple(0, 0, { _: Int, _: Int -> Unit }) }

@Composable
internal fun BrowseDesign(art: String?, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("browse_design", 0) }
    var style by remember { mutableIntStateOf(prefs.getInt("style", 0).coerceIn(0,4)) }
    var accent by remember { mutableIntStateOf(prefs.getInt("accent", 0).coerceIn(0,4)) }
    val dark = MaterialTheme.colorScheme.background.luminance() < .45f
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val ink = if (dark) Color(0xFFF9F8FC) else Color(0xFF18171D)
    val artwork = if (style == 4) rememberArtworkPalette(art).accent else Color(0xFFFF5364)
    val seed = when (style) {
        1 -> Color(0xFF859FFF)
        2 -> Color(0xFFE59B76)
        3 -> Color(0xFFA587FF)
        else -> artwork
    }
    val raw = listOf(seed, Color(0xFFFF5364), Color(0xFF9976FF), Color(0xFF288CF5), Color(0xFF129979))[accent]
    val reduced by moe.susil.sonora.data.settings.AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val haptics = moe.susil.sonora.ui.haptics.rememberHaptics()
    val mainTarget = if (dark) lerp(raw, Color.White, .20f) else lerp(raw, Color.Black, .31f)
    val floorTarget = when {
        style == 1 && dark -> Color.Black
        style == 2 && !dark -> Color(0xFFFFFAF5)
        else -> lerp(if (dark) Color(0xFF08080C) else Color.White, seed, if (style >= 3) .105f else .025f)
    }
    val main by androidx.compose.animation.animateColorAsState(mainTarget,
        androidx.compose.animation.core.tween(if (reduced) 0 else 230), label = "Accent")
    val floor by androidx.compose.animation.animateColorAsState(floorTarget,
        androidx.compose.animation.core.tween(if (reduced) 0 else 230), label = "Browse background")
    val panel = lerp(floor, ink, if (dark) .085f else .055f)
    val soft = lerp(floor, main, .18f)
    val scheme = base.copy(background = floor, surface = floor, onBackground = ink, onSurface = ink,
        surfaceVariant = panel, onSurfaceVariant = lerp(ink, floor, .30f), primary = main,
        onPrimary = if (main.luminance() > .18f) Color.Black else Color.White,
        primaryContainer = soft, onPrimaryContainer = ink, secondaryContainer = panel,
        onSecondaryContainer = ink, secondary = main, tertiary = main, outline = lerp(floor,ink,.25f),
        outlineVariant = lerp(floor,ink,.12f), surfaceTint = main)
    val type = MaterialTheme.typography
    val change: (Int,Int) -> Unit = { p,c ->
        if (style != p || accent != c) haptics.play(moe.susil.sonora.ui.haptics.Haptic.Select)
        style = p
        accent = c
        prefs.edit().putInt("style",p).putInt("accent",c).apply()
    }
    CompositionLocalProvider(LocalLook provides Triple(style,accent,change)) {
        MaterialTheme(colorScheme = scheme, typography = type.copy(
            displayLarge = OnboardingType.display(38, 44, italic = false),
            headlineLarge = OnboardingType.display(32, 38, italic = false),
            headlineMedium = type.headlineMedium.copy(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
            titleLarge = type.titleLarge.copy(fontSize = 21.sp, lineHeight = 26.sp, letterSpacing = (-.45).sp)
        ), content = content)
    }
}

@Composable
internal fun BrowseChoices() {
    val (p,c,change) = LocalLook.current
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        listOf(palettes, accents).forEachIndexed { i, choices ->
            Text(if (i == 0) "Browse palette" else "Accent", Modifier.padding(horizontal = 18.dp),
                style = MaterialTheme.typography.titleMedium)
            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(choices) { j, label ->
                    FilterChip(selected = j == (if (i == 0) p else c),
                        onClick = { if (i == 0) change(j,c) else change(p,j) }, label = { Text(label) })
                }
            }
        }
        Text("Dynamic uses the current cover. Light and dark follow your theme.",
            Modifier.padding(horizontal = 18.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun BrowseRail(labels: List<String>, covers: Map<String, String> = emptyMap(), choose: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(labels) { index, label ->
            val tint = listOf(scheme.primary, Color(0xFF6252BB), Color(0xFF147F83), Color(0xFFB64961))[index % 4]
            Box(Modifier.width(152.dp).heightIn(min = 94.dp).clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(lerp(tint,Color.Black,.2f),lerp(tint,Color.Black,.55f))))
                .browseTap { choose(index) }) {
                covers[label]?.let { url ->
                    coil3.compose.AsyncImage(url, null, Modifier.matchParentSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                        listOf(tint.copy(.30f), Color.Black.copy(.86f)))))
                }
                Text(label, color = Color.White, style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.align(androidx.compose.ui.Alignment.BottomStart).padding(14.dp))
            }
        }
    }
}

@Composable
internal fun FolderMenu(scope: String, tracks: List<moe.susil.sonora.data.model.ShelfItem>,
    filter: (Set<String>?) -> Unit) {
    val context = LocalContext.current
    val prefs = remember(scope) { context.getSharedPreferences("folders_" + scope, 0) }
    var name by remember(scope) { mutableStateOf("") }
    var dialog by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf(false) }
    var original by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    var ids by remember { mutableStateOf(emptySet<String>()) }
    fun select(value: String) {
        name = value
        filter(if (value.isEmpty()) null else prefs.getStringSet(value, emptySet()).orEmpty().toSet())
        dialog = false
    }
    TextButton(onClick = { edit = false; dialog = true }) {
        Text(name.ifBlank { "Folders" }, maxLines = 1, modifier = Modifier.widthIn(max = 100.dp))
    }
    if (dialog) AlertDialog(onDismissRequest = { dialog = false },
        title = { Text(if (edit) "Choose playlists" else "Playlist folders") },
        text = {
            Column {
                if (edit) OutlinedTextField(draft, { draft = it.take(48) }, singleLine = true,
                    label = { Text("Folder name") })
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    if (!edit) {
                        item { TextButton(onClick = { select("") }) { Text("All playlists") } }
                        val folders = prefs.all.keys.sorted()
                        items(folders.size) { i ->
                            val key = folders[i]
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                TextButton(onClick = { select(key) }, modifier = Modifier.weight(1f)) { Text(key) }
                                TextButton(onClick = {
                                    original = key
                                    draft = key
                                    ids = prefs.getStringSet(key, emptySet()).orEmpty().toSet()
                                    edit = true
                                }) { Text("Edit") }
                            }
                        }
                    } else items(tracks.size) { i ->
                        val track = tracks[i]
                        val id = track.browseId
                        if (id != null) Row(Modifier.fillMaxWidth().clickable {
                            ids = if (id in ids) ids - id else ids + id
                        }.padding(vertical = 10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Checkbox(checked = id in ids, onCheckedChange = null)
                            Text(track.title, Modifier.padding(start = 10.dp))
                        }
                    }
                }
                if (edit) Text("Folders stay on this device. Clear all selections to remove a folder.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = {
            if (edit) TextButton(enabled = draft.isNotBlank() && (draft.trim() == original || !prefs.contains(draft.trim())) && (ids.isNotEmpty() || original.isNotEmpty()), onClick = {
                val key = draft.trim()
                val editor = prefs.edit()
                if (original.isNotEmpty()) editor.remove(original)
                if (ids.isNotEmpty()) editor.putStringSet(key,ids)
                editor.apply()
                select(if (ids.isEmpty()) "" else key)
            }) { Text("Save") }
            else TextButton(onClick = { original = ""; draft = ""; ids = emptySet(); edit = true }) { Text("New folder") }
        }, dismissButton = { TextButton(onClick = { dialog = false }) { Text("Cancel") } })
}

@Composable
internal fun PersonalShelf(
    account: Any,
    hideVideos: Boolean,
    explore: Boolean,
    play: (List<moe.susil.sonora.data.model.Song>, Int) -> Unit,
    artist: (String, String) -> Unit,
) {
    val picks by produceState<List<moe.susil.sonora.data.model.Song>>(emptyList(), account, hideVideos, explore) {
        value = emptyList()
        try {
            val recent = moe.susil.sonora.data.stats.ListeningStats.summary(moe.susil.sonora.data.stats.ReplayPeriod.THIS_MONTH).songs
            val songs = if (explore) {
                val played = recent.map { it.song.videoId }.toSet()
                moe.susil.sonora.data.stats.ListeningStats.summary(moe.susil.sonora.data.stats.ReplayPeriod.ALL_TIME)
                    .songs.filterNot { it.song.videoId in played }
            } else recent.sortedByDescending { it.plays }
            value = songs.map { it.song }.filterNot { hideVideos && it.isVideo }
                .distinctBy { it.artist.ifBlank { it.videoId } }.take(12)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            value = emptyList()
        }
    }
    if (picks.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(if (explore) "Rediscover" else "On repeat", Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium)
            TextButton(onClick = { play(picks,0) }) { Text("Play all") }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            itemsIndexed(picks) { index, song ->
                Column(Modifier.width(148.dp)) {
                    coil3.compose.AsyncImage(song.thumbnailUrl, "Play " + song.title,
                        Modifier.size(148.dp).clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant).browseTap { play(picks,index) },
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    Text(song.title, Modifier.fillMaxWidth().clickable { play(picks,index) }.padding(top = 8.dp),
                        style = MaterialTheme.typography.titleMedium, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    val id = song.artistId
                    Text(song.artist, Modifier.fillMaxWidth().clickable(enabled = !id.isNullOrBlank()) {
                        if (id != null) artist(id,song.artist)
                    }.padding(vertical = 5.dp), maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
internal fun RoomBanner(count: Int, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        .clip(RoundedCornerShape(18.dp)).background(colors.primaryContainer)
        .browseTap(open).padding(16.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Listen Together", style = MaterialTheme.typography.titleMedium)
            Text(if (count == 1) "1 listener" else "$count listeners", style = MaterialTheme.typography.bodyMedium)
        }
        Text("Open room ↗", color = colors.onPrimaryContainer)
    }
}

@Composable
internal fun ArtistSpotlight(picks: List<moe.susil.sonora.data.model.TopPick>, open: (String, String) -> Unit) {
    val artists = remember(picks) {
        picks.filter { !it.artistBrowseId.isNullOrBlank() && !it.artistName.isNullOrBlank() &&
            it.images.isNotEmpty() && it.kind == moe.susil.sonora.data.model.TopPickKind.FEATURED_ARTIST }
            .distinctBy { it.artistBrowseId }
    }
    if (artists.isEmpty()) return
    Text("Artist spotlight", Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        style = MaterialTheme.typography.headlineMedium)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(artists) { _, pick ->
            Box(Modifier.width(286.dp).height(176.dp).clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .browseTap { open(pick.artistBrowseId.orEmpty(),pick.artistName.orEmpty()) }) {
                coil3.compose.AsyncImage(pick.images.first(), null, Modifier.matchParentSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(.8f)))))
                Text(pick.artistName.orEmpty(), Modifier.align(androidx.compose.ui.Alignment.BottomStart).padding(16.dp),
                    color = Color.White, style = MaterialTheme.typography.headlineMedium, maxLines = 2)
            }
        }
    }
}

@Composable
internal fun SearchDiscovery(title: String, languages: List<String>, history: List<moe.susil.sonora.data.model.SearchHistoryEntity>, submit: (String) -> Unit) {
    var group by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val groups = listOf("Language", "Mood", "Decade", "Genre")
    val options = when (group) {
        1 -> listOf("Focus", "Chill", "Party", "Romance", "Workout", "Sleep")
        2 -> listOf("2020s", "2010s", "2000s", "1990s", "1980s", "1970s")
        3 -> listOf("Indie", "Film scores", "Pop", "Classical", "Hip-hop", "Jazz", "Rock")
        else -> languages
    }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Column {
        Text(title, Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            style = MaterialTheme.typography.displayLarge)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(groups) { i, label ->
                FilterChip(selected = group == i, onClick = { group = i }, label = { Text(label) })
            }
        }
        key(group) {
            val covers = remember(options, history) {
                options.mapNotNull { label ->
                    history.firstOrNull { !it.artworkUrl.isNullOrBlank() &&
                        (it.title.contains(label, true) || it.subtitle.contains(label, true)) }
                        ?.artworkUrl?.let { label to it }
                }.toMap()
            }
            BrowseRail(options, covers) { i ->
                focus.clearFocus()
                submit(options[i] + " music")
            }
        }
    }
}

@Composable
internal fun RecentDownloads(
    songs: List<moe.susil.sonora.data.model.Song>,
    play: (List<moe.susil.sonora.data.model.Song>, Int) -> Unit,
) {
    if (songs.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Recently downloaded", style = MaterialTheme.typography.headlineMedium)
        songs.chunked(2).forEachIndexed { row, pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                pair.forEachIndexed { col, song ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .browseTap { play(songs, row * 2 + col) }) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = androidx.compose.ui.Alignment.Center) {
                            Text("♫", style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer)
                            coil3.compose.AsyncImage(song.thumbnailUrl, null, Modifier.matchParentSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        }
                        Text(song.title, Modifier.padding(top = 8.dp), maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium)
                        Text(song.artist, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Modifier.browseTap(onClick: () -> Unit): Modifier {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val down by interaction.collectIsPressedAsState()
    val reduced by moe.susil.sonora.data.settings.AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val haptics = moe.susil.sonora.ui.haptics.rememberHaptics()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (down && !reduced) .966f else 1f,
        animationSpec = if (reduced) androidx.compose.animation.core.snap()
            else androidx.compose.animation.core.spring(dampingRatio = .72f, stiffness = 680f),
        label = "Browse press",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current) {
            haptics.play(moe.susil.sonora.ui.haptics.Haptic.Select)
            onClick()
        }
}

@Composable
internal fun rememberBrowseBack(enabled: Boolean, reduced: Boolean, navigate: () -> Unit): Modifier {
    var progress by remember { mutableFloatStateOf(0f) }
    var tracking by remember { mutableStateOf(false) }
    androidx.activity.compose.PredictiveBackHandler(enabled = enabled && !reduced) { events ->
        tracking = true
        try {
            events.collect { event ->
                progress = event.progress * if (event.swipeEdge == androidx.activity.BackEventCompat.EDGE_LEFT) 1f else -1f
            }
            navigate()
        } finally {
            tracking = false
            progress = 0f
        }
    }
    val amount by androidx.compose.animation.core.animateFloatAsState(progress,
        animationSpec = if (tracking || reduced) androidx.compose.animation.core.snap()
            else androidx.compose.animation.core.spring(stiffness = 540f), label = "Browse back")
    return Modifier.graphicsLayer {
        val distance = kotlin.math.abs(amount)
        translationX = size.width * .09f * amount
        scaleX = 1f - .055f * distance
        scaleY = scaleX
        clip = distance > 0f
        shape = RoundedCornerShape((24f * distance).dp)
    }
}

/** Acknowledge a changed selection without animating the initial bind. */
@Composable
internal fun Modifier.selectionPulse(active: Boolean): Modifier {
    val reduced by moe.susil.sonora.data.settings.AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val scale = remember { androidx.compose.animation.core.Animatable(1f) }
    var previous by remember { mutableStateOf(active) }
    LaunchedEffect(active, reduced) {
        val changed = previous != active
        previous = active
        if (changed && !reduced) {
            scale.snapTo(if (active) 1.25f else .86f)
            scale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .58f, stiffness = 490f))
        } else scale.snapTo(1f)
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}
