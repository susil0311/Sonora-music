package moe.susil.sonora

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.delay
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.stats.*
import moe.susil.sonora.ui.onboarding.OnboardingType
import org.json.JSONArray
import org.json.JSONObject

internal data class PassportEntry(
    val song: Song,
    val at: Long = 0,
    val opens: Long = 0,
    val key: String = UUID.randomUUID().toString(),
    val note: String = "",
)

private fun SharedPreferences.entries(): List<PassportEntry> {
    val rows = runCatching { JSONArray(getString("entries", "[]")) }.getOrNull() ?: return emptyList()
    return (0 until rows.length()).mapNotNull { i ->
        val row = rows.optJSONObject(i) ?: return@mapNotNull null
        fun optional(k: String) = row.optString(k).takeIf { it.isNotBlank() }
        val id = optional("id") ?: return@mapNotNull null
        PassportEntry(
            Song(id, row.optString("title"), row.optString("artist"), optional("art"),
                durationText = optional("length"), albumId = optional("albumId"),
                albumName = optional("album"), localUri = optional("uri"), localPath = optional("path"),
                isVideo = row.optBoolean("video"), isVideoOrigin = row.optBoolean("videoOrigin", row.optBoolean("video")),
                artistId = optional("artistId"), downloadFormat = optional("format")),
            row.optLong("at"), row.optLong("opens"), optional("key") ?: return@mapNotNull null,
            row.optString("note").take(280),
        )
    }
}

private fun SharedPreferences.store(rows: List<PassportEntry>) {
    val array = JSONArray()
    for (entry in rows) with(entry.song) {
        array.put(JSONObject().put("id", videoId).put("title", title).put("artist", artist)
            .put("art", thumbnailUrl).put("length", durationText).put("albumId", albumId)
            .put("album", albumName).put("uri", localUri).put("path", localPath).put("video", isVideo)
            .put("artistId", artistId).put("format", downloadFormat).put("videoOrigin", isVideoOrigin)
            .put("at", entry.at).put("opens", entry.opens).put("key", entry.key).put("note", entry.note))
    }
    edit().putString("entries", array.toString()).apply()
}

internal fun SharedPreferences.saveMoment(song: Song, position: Long) {
    val at = position.coerceAtLeast(0)
    val previous = entries()
    val matching = previous.firstOrNull {
        it.opens == 0L && it.song.videoId == song.videoId && it.at / 1000 == at / 1000
    }
    val entry = matching?.copy(song = song, at = at) ?: PassportEntry(song, at)
    store(listOf(entry) + previous.filterNot { it.key == entry.key })
}

internal fun SharedPreferences.rememberRoom(code: String, server: String) {
    if (!getBoolean("rememberRooms", false)) return
    val room = JSONObject().put("code", code).put("server", server).toString()
    val recent = getString("rooms", "").orEmpty().lines().filter { it.isNotBlank() && it != room }
    edit().putString("rooms", (listOf(room) + recent).take(5).joinToString("\n")).apply()
}

private fun Long.clock() = "${this / 60000}:" + (this / 1000 % 60).toString().padStart(2, '0')

@Composable
internal fun PassportLink(holder: String = "", open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        .clip(RoundedCornerShape(20.dp))
        .background(Brush.horizontalGradient(listOf(colors.primaryContainer, colors.surfaceVariant)))
        .clickable(onClick = open).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        if (holder.isNotBlank()) {
            Box(Modifier.size(46.dp).background(colors.primary, RoundedCornerShape(50)),
                contentAlignment = Alignment.Center) {
                Text(holder.trim().take(1).uppercase(), color = colors.onPrimary, style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(holder.ifBlank { "Sonora Passport" }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = OnboardingType.display(23, 28, italic = true), color = colors.onPrimaryContainer)
            Text(if (holder.isBlank()) "Moments, memories & mixes" else "View Sonora Passport", style = MaterialTheme.typography.bodySmall, color = colors.onPrimaryContainer)
        }
        Text("↗", style = MaterialTheme.typography.headlineSmall, color = colors.onSurfaceVariant)
    }
}

private enum class Page(val label: String) {
    Moments("Moments"), Capsule("Capsule"), Memories("Memories"), Mixes("Mixes"), Rooms("Rooms"), Profile("Profile")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ListeningPassport(
    prefs: SharedPreferences,
    reduceMotion: Boolean,
    name: String,
    current: Song?,
    position: () -> Long,
    roomSongs: List<Song>,
    inRoom: Boolean,
    onPlay: (List<Song>, Int, Long) -> Unit,
    onQueue: (List<Song>) -> Unit,
    onSwipeSong: (Song) -> Unit,
    onJoin: (String, String) -> Unit,
    scale: Float,
    center: Boolean,
    onLyrics: (Float, Boolean) -> Unit,
    close: () -> Unit,
) {
    var entries by remember(prefs) { mutableStateOf(prefs.entries()) }
    fun update(rows: List<PassportEntry>) { entries = rows; prefs.store(rows) }
    var page by remember { mutableStateOf(Page.Moments) }
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) {
        while (true) { delay(60000); today = LocalDate.now() }
    }
    var month by remember(today) { mutableStateOf<ReplaySummary?>(null) }
    var lifetime by remember(today) { mutableStateOf<ReplaySummary?>(null) }
    var past by remember(today) { mutableStateOf<List<ReplayMonthTop>?>(null) }
    var error by remember { mutableStateOf(false) }
    var mix by remember { mutableStateOf("On repeat") }
    val context = androidx.compose.ui.platform.LocalContext.current
    var downloaded by remember { mutableStateOf<List<Song>?>(null) }
    LaunchedEffect(today, prefs, page, mix) {
        try {
            error = false
            if (month == null) month = ListeningStats.summary(ReplayPeriod.THIS_MONTH)
            if (page == Page.Mixes && mix == "Recently added" && downloaded == null) {
                downloaded = moe.susil.sonora.download.Downloads.getDownloadedSongs(context)
                    .sortedByDescending { it.localDateAddedSeconds ?: 0L }.take(30)
            }
            if (lifetime == null && (page == Page.Profile || page == Page.Mixes && mix in listOf("After Dark", "Rediscover")))
                lifetime = ListeningStats.summary(ReplayPeriod.ALL_TIME)
            if (page == Page.Memories && past == null) past = listOf(today.year, today.year - 1).flatMap { ListeningStats.year(it).monthTops }
                .filter { it.month < YearMonth.from(today) }.sortedByDescending { it.month }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { error = true }
    }
    var cover by remember { mutableStateOf(prefs.getString("cover", null)) }
    var selected by remember(page, mix) { mutableStateOf(emptySet<String>()) }
    var newest by remember { mutableStateOf(true) }
    var days by remember { mutableIntStateOf(30) }
    var remove by remember { mutableStateOf<PassportEntry?>(null) }
    var shareStats by remember { mutableStateOf<ReplaySummary?>(null) }
    var reveal by remember { mutableStateOf<PassportEntry?>(null) }
    var editNote by remember { mutableStateOf<PassportEntry?>(null) }
    var capsuleDraft by remember { mutableStateOf("") }
    var savedMix by remember { mutableStateOf<Pair<String, List<Song>>?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) {
        if (notice != null) { delay(3000); notice = null }
    }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "entries") entries = prefs.entries()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var roomHistory by remember { mutableStateOf(prefs.getBoolean("rememberRooms", false)) }
    var search by remember(page) { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    val night = LocalTime.now().hour !in 6..18
    val rows = remember(page, entries, past, mix, month, lifetime, downloaded, roomSongs, newest, search, today) {
        val source = when (page) {
            Page.Moments, Page.Capsule -> entries.filter { (it.opens > 0) == (page == Page.Capsule) }
                .let { if (newest) it else it.reversed() }
            Page.Memories -> past.orEmpty().map { PassportEntry(it.song.song, key = it.month.toString()) }
            Page.Mixes -> {
                val favorites = lifetime?.songs.orEmpty()
                val songs = when (mix) {
                    "Recently added" -> downloaded.orEmpty()
                    "Blend" -> roomSongs
                    "After Dark" -> favorites.sortedByDescending { it.ms / it.plays.coerceAtLeast(1) }
                        .distinctBy { it.song.artist }.take(20).map { it.song }
                    "Rediscover" -> {
                        val recent = month?.songs.orEmpty().map { it.song.videoId }.toSet()
                        favorites.filterNot { it.song.videoId in recent }.take(30).map { it.song }
                    }
                    else -> month?.songs.orEmpty().sortedByDescending { it.plays }.take(30).map { it.song }
                }
                songs.distinctBy { it.videoId }.map { PassportEntry(it, key = it.videoId) }
            }
            else -> emptyList()
        }
        source.filter {
            search.isBlank() || if (it.opens > today.toEpochDay()) {
                "Sealed capsule".contains(search, true) || LocalDate.ofEpochDay(it.opens).toString().contains(search)
            } else {
                it.song.title.contains(search, true) || it.song.artist.contains(search, true)
            }
        }
    }
    val playable = remember(rows, today) { rows.filter { it.opens <= today.toEpochDay() } }
    val picked = remember(playable, selected) { playable.filter { it.key in selected }.map { it.song } }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.91f).imePadding()) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(22.dp))
                .background(if (night || mix == "After Dark" && page == Page.Mixes) Color(0xff302747) else colors.primary)) {
                cover?.let { AsyncImage(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
                Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(.4f), Color.Black.copy(.8f)))).padding(18.dp)) {
                    Text("SONORA PASSPORT   ·   ${today.format(DateTimeFormatter.ofPattern("MMM yyyy"))}", color = Color.White, style = OnboardingType.mono(11))
                    Text(name.ifBlank { "My music" }, style = OnboardingType.display(28, 35, italic = true), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    month?.let { Text("${it.minutes} min   ·   ${it.totalPlays} plays   ·   ${it.distinctArtists} artists", color = Color.White, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Page.entries.toList()) { tab -> FilterChip(page == tab, { page = tab }, { Text(tab.label) }) }
            }
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            LaunchedEffect(page, mix) { listState.scrollToItem(0) }
            LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (error) item { Text("Listening stats unavailable. Your saved moments are still here.") }
                when (page) {
                    Page.Moments -> item {
                        Text("Save the part you want to hear again. Moments stay on this device.")
                        if (current != null) Button({
                            prefs.saveMoment(current, position())
                            entries = prefs.entries()
                            newest = true
                            search = ""
                        }) { Text("Save moment · ${current.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    Page.Capsule -> item {
                        Text("Save the current track for your future self. Open it here on the date shown.")
                        if (current != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (n in listOf(1, 7, 30, 365)) FilterChip(days == n, { days = n }, { Text("${n}d") })
                            }
                            val opens = today.plusDays(days.toLong()).toEpochDay()
                            Text("Opens " + LocalDate.ofEpochDay(opens).format(DateTimeFormatter.ofPattern("dd MMM yyyy")),
                                style = MaterialTheme.typography.labelMedium, color = colors.primary)
                            OutlinedTextField(
                                capsuleDraft, { capsuleDraft = it.take(280) }, Modifier.fillMaxWidth(),
                                label = { Text("A note to your future self") }, maxLines = 3,
                                supportingText = { Text("${capsuleDraft.length}/280") },
                            )
                            Button({ update(listOf(PassportEntry(current, opens = opens, note = capsuleDraft.trim())) + entries)
                                capsuleDraft = ""; search = ""; newest = true; notice = "Capsule sealed" },
                                enabled = entries.none { it.opens == opens && it.song.videoId == current.videoId }) {
                                Text("Seal · ${current.title}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Page.Memories -> item { Text("Your most played track each month, going back to last year.") }
                    Page.Mixes -> item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf("On repeat", "Rediscover", "After Dark", "Blend", "Recently added")) { label ->
                                FilterChip(mix == label, { mix = label }, { Text(label) })
                            }
                        }
                        Text(when (mix) {
                            "Blend" -> "A mix from your room queue, alternating contributors. Save it before leaving."
                            "Recently added" -> "Your latest downloads, newest first."
                            "After Dark" -> "One song per artist, ordered by average listening time."
                            "Rediscover" -> "Old favourites outside this month’s top tracks."
                            else -> "This month’s most played songs."
                        })
                        if (mix == "After Dark" && rows.isNotEmpty() && !inRoom) {
                            TextButton({
                                moe.susil.sonora.playback.SleepTimer.start(30)
                                onPlay(rows.map { it.song }, 0, 0L)
                            }, enabled = !moe.susil.sonora.playback.SleepTimer.isRunning) { Text("Play with 30 min sleep timer") }
                        }
                        if (rows.isNotEmpty()) {
                            TextButton({
                                savedMix = "Sonora $mix" to picked.ifEmpty { rows.map { it.song } }
                            }) {
                                Text(if (picked.isEmpty()) "Save as playlist" else "Save selected as playlist")
                            }
                        }
                    }
                    Page.Rooms -> item {
                        Text("Keep the last five room codes on this device. Turning this off clears them.")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Remember rooms", Modifier.weight(1f))
                            Switch(roomHistory, {
                                roomHistory = it
                                val edit = prefs.edit().putBoolean("rememberRooms", it)
                                if (!it) edit.remove("rooms")
                                edit.apply()
                            })
                        }
                        if (roomHistory) {
                            val recent = prefs.getString("rooms", "").orEmpty().lines().filter { it.isNotBlank() }
                            if (recent.isEmpty()) Text("New rooms will appear here after you join.")
                            for (raw in recent) {
                                val room = runCatching { JSONObject(raw) }.getOrNull() ?: continue
                                val code = room.optString("code")
                                TextButton({ onJoin(code, room.optString("server")) }, enabled = !inRoom) { Text("Rejoin · $code") }
                            }
                        }
                    }
                    Page.Profile -> item {
                        val stats = lifetime
                        if (stats != null) {
                            val stamp = when {
                                stats.totalPlays == 0 -> "First boarding"
                                stats.distinctArtists >= 100 -> "Explorer"
                                stats.totalPlays >= stats.distinctSongs * 4 -> "On repeat"
                                else -> "Discoverer"
                            }
                            Text(stamp, style = OnboardingType.display(24, 30, italic = true))
                            Text("${stats.totalPlays} lifetime plays · ${stats.distinctSongs} tracks")
                            TextButton(onClick = {
                                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_TEXT, "My Sonora Passport · "+stats.totalPlays+" plays · "+stats.distinctSongs+" songs · "+stats.distinctArtists+" artists")
                                }
                                context.startActivity(android.content.Intent.createChooser(send, "Share listening stats"))
                            }) { Text("Share listening stats") }
                            if (!stats.isEmpty) OutlinedButton(onClick = { shareStats = stats }) { Text("Create a listening card") }
                            val levels = listOf(10, 50, 100, 500, 1000, 5000)
                            val stamps = levels.filter { it <= stats.totalPlays }
                            if (stamps.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(stamps) { n ->
                                        Text("✓ $n", style = OnboardingType.mono(12),
                                            modifier = Modifier.padding(vertical = 8.dp)
                                                .background(colors.secondaryContainer, RoundedCornerShape(8.dp))
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            color = colors.onSecondaryContainer)
                                    }
                                }
                            }
                            val goal = levels.firstOrNull { it > stats.totalPlays }
                            if (goal != null) {
                                LinearProgressIndicator(progress = { stats.totalPlays.toFloat() / goal }, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
                                Text("${goal - stats.totalPlays} plays until your $goal stamp")
                            } else Text("5,000 plays stamp earned")
                            Spacer(Modifier.height(14.dp))
                            Text("Favourite artists", style = MaterialTheme.typography.titleMedium)
                            stats.artists.take(5).forEachIndexed { i, artist -> Text("${i+1}   ${artist.title} · ${artist.plays} plays") }
                        }
                        TextButton({
                            cover = if (cover == null) current?.thumbnailUrl else null
                            prefs.edit().putString("cover", cover).apply()
                        }, enabled = cover != null || current?.thumbnailUrl != null) {
                            Text(if (cover == null) "Use current artwork as cover" else "Remove cover")
                        }
                        Text("Lyric size", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (factor in listOf(.85f, 1f, 1.15f)) FilterChip(scale == factor, { onLyrics(factor, center) },
                                { Text(when (factor) { 1f -> "Default"; .85f -> "Small"; else -> "Large" }) })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Center solo lyrics", Modifier.weight(1f))
                            Switch(center, { onLyrics(scale, it) })
                        }
                    }
                }
                if (page == Page.Capsule || page == Page.Moments) item {
                    OutlinedTextField(search, { search = it; selected = emptySet() }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(if (page == Page.Capsule) "Filter by song, artist or date" else "Filter by song or artist") })
                    TextButton({ newest = !newest }) { Text(if (newest) "Newest first ↓" else "Oldest first ↑") }
                }
                if (rows.isEmpty() && page != Page.Rooms && page != Page.Profile) item {
                    Text(when {
                        search.isNotBlank() -> "No matches"
                        page == Page.Moments -> "Play a track to save your first moment."
                        page == Page.Capsule -> "No capsules yet."
                        page == Page.Mixes && mix == "Blend" -> "Add songs in Listen Together to begin."
                        page == Page.Mixes && mix == "Recently added" && downloaded != null -> "Download a track to see it here."
                        !error && page == Page.Mixes && mix == "Recently added" -> "Loading downloads…"
                        !error && page == Page.Memories && past == null -> "Loading memories…"
                        !error && page == Page.Mixes && (if (mix == "On repeat") month == null else lifetime == null) -> "Loading listening history…"
                        else -> "Keep listening to build this collection."
                    }, color = colors.onSurfaceVariant)
                }
                items(rows, key = { it.key }) { row ->
                    val locked = row.opens > today.toEpochDay()
                    val saved = page == Page.Moments || page == Page.Capsule
                    val label = when (page) {
                        Page.Capsule -> (if (locked) "Opens " else "Opened ") + LocalDate.ofEpochDay(row.opens)
                        Page.Moments -> row.at.clock()
                        Page.Memories -> YearMonth.parse(row.key).format(DateTimeFormatter.ofPattern("MMM yyyy"))
                        else -> ""
                    }
                    val content: @Composable () -> Unit = {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(if (row.key in selected) colors.secondaryContainer else colors.surfaceVariant.copy(.32f))
                            .clickable(enabled = !locked) {
                                if (page == Page.Capsule) reveal = row else onPlay(listOf(row.song), 0, row.at)
                            }
                            .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!locked) Checkbox(row.key in selected, { selected = if (it) selected + row.key else selected - row.key })
                            else Spacer(Modifier.width(12.dp))
                            if (locked) {
                                Box(Modifier.size(44.dp).clip(RoundedCornerShape(9.dp)).background(colors.primaryContainer),
                                    contentAlignment = Alignment.Center) { Text("✦", color = colors.onPrimaryContainer) }
                            } else {
                                AsyncImage(row.song.thumbnailUrl, null, Modifier.size(44.dp).clip(RoundedCornerShape(9.dp)), contentScale = ContentScale.Crop)
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(if (locked) "Sealed capsule" else row.song.title, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                                Text(listOf(label, if (locked) "" else row.song.artist).filter { it.isNotBlank() }.joinToString(" · "),
                                    maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                if (!locked && row.note.isNotBlank()) Text(row.note,
                                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                if (saved && !locked) TextButton({ editNote = row }) {
                                    Text(if (row.note.isBlank()) "Add note" else "Edit note")
                                }
                            }
                            if (saved) TextButton({ remove = row }) { Text("Remove") }
                        }
                    }
                    if (locked || inRoom || selected.isNotEmpty()) content()
                    else moe.susil.sonora.ui.components.SwipeToQueueBox(
                        onSwipeToQueue = { onSwipeSong(row.song) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { content() }
                }
            }
            notice?.let {
                Text(it, Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                    color = colors.primary, style = MaterialTheme.typography.labelLarge)
            }
            if (playable.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (picked.isEmpty() && !inRoom && page != Page.Moments) Button({ onPlay(playable.map { it.song }, 0, playable.first().at) }) { Text("Play all") }
                    if (picked.isNotEmpty()) TextButton({ selected = emptySet() }) { Text("Clear") }
                    val queue = picked.ifEmpty { playable.map { it.song } }
                    OutlinedButton({ onQueue(queue) }) { Text("Queue ${queue.size} tracks") }
                }
            }
        }
    }
    shareStats?.let { summary ->
        ModalBottomSheet(onDismissRequest = { shareStats = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            moe.susil.sonora.ui.replay.ReplayShareSheet(summary = summary, holder = name,
                memberSince = null, page = null, onDismiss = { shareStats = null })
        }
    }
    reveal?.let { row ->
        val progress = remember(row.key) { androidx.compose.animation.core.Animatable(if (reduceMotion) 1f else 0f) }
        LaunchedEffect(row.key, reduceMotion) {
            if (reduceMotion) progress.snapTo(1f)
            else progress.animateTo(1f, androidx.compose.animation.core.tween(420))
        }
        AlertDialog(onDismissRequest = { reveal = null },
            title = { Text("Your time capsule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(row.song.thumbnailUrl, null, Modifier.fillMaxWidth().aspectRatio(1f)
                        .graphicsLayer {
                            rotationY = (1f - progress.value) * 76f
                            cameraDistance = 14f * density
                            alpha = progress.value
                        }
                        .clip(RoundedCornerShape(22.dp)), contentScale = ContentScale.Crop)
                    Text(row.song.title, style = MaterialTheme.typography.headlineMedium)
                    Text(row.song.artist)
                    if (row.note.isNotBlank()) Text(row.note, style = MaterialTheme.typography.bodyLarge)
                }
            },
            confirmButton = { TextButton(onClick = { reveal = null; onPlay(listOf(row.song), 0, row.at) }) { Text("Play") } },
            dismissButton = { TextButton(onClick = { reveal = null }) { Text("Close") } })
    }
    editNote?.let { row ->
        var draft by remember(row.key) { mutableStateOf(row.note) }
        AlertDialog(onDismissRequest = { editNote = null }, title = { Text("Your note") },
            text = {
                OutlinedTextField(draft, { draft = it.take(280) }, Modifier.fillMaxWidth(),
                    label = { Text("Remember this moment") }, maxLines = 4,
                    supportingText = { Text("${draft.length}/280") })
            }, confirmButton = {
                TextButton({
                    update(entries.map { if (it.key == row.key) it.copy(note = draft.trim()) else it })
                    editNote = null
                }) { Text("Save") }
            }, dismissButton = { TextButton({ editNote = null }) { Text("Cancel") } })
    }
    savedMix?.let { (suggested, tracks) ->
        var title by remember(suggested, tracks) { mutableStateOf(suggested) }
        AlertDialog(onDismissRequest = { savedMix = null }, title = { Text("Save mix") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${tracks.size} tracks · Saved to Library on this device")
                    OutlinedTextField(title, { title = it.take(100) }, Modifier.fillMaxWidth(),
                        label = { Text("Playlist name") }, singleLine = true)
                }
            }, confirmButton = {
                TextButton(enabled = title.isNotBlank(), onClick = {
                    moe.susil.sonora.data.spotify.LocalPlaylistStore.savePlaylist(title.trim(), tracks)
                    savedMix = null
                    notice = "Playlist saved to Library"
                }) { Text("Save") }
            }, dismissButton = { TextButton({ savedMix = null }) { Text("Cancel") } })
    }
    remove?.let { row ->
        AlertDialog(onDismissRequest = { remove = null }, title = { Text("Remove this save?") },
            text = { Text(if (row.opens > today.toEpochDay()) "This capsule is still sealed." else row.song.title) }, confirmButton = {
                TextButton({ update(entries - row); remove = null }) { Text("Remove") }
            }, dismissButton = { TextButton({ remove = null }) { Text("Cancel") } })
    }
}
