package moe.susil.sonora

import androidx.compose.foundation.background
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
    val main = if (dark) lerp(raw, Color.White, .20f) else lerp(raw, Color.Black, .31f)
    val floor = when {
        style == 1 && dark -> Color.Black
        style == 2 && !dark -> Color(0xFFFFFAF5)
        else -> lerp(if (dark) Color(0xFF08080C) else Color.White, seed, if (style >= 3) .105f else .025f)
    }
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
internal fun BrowseRail(labels: List<String>, choose: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(labels) { index, label ->
            val tint = listOf(scheme.primary, Color(0xFF6252BB), Color(0xFF147F83), Color(0xFFB64961))[index % 4]
            Box(Modifier.width(152.dp).heightIn(min = 94.dp).clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(lerp(tint,Color.Black,.2f),lerp(tint,Color.Black,.55f))))
                .clickable { choose(index) }.padding(14.dp)) {
                Text(label, color = Color.White, style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.align(androidx.compose.ui.Alignment.BottomStart))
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
