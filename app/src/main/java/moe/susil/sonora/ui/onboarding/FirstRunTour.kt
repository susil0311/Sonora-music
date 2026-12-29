package moe.susil.sonora.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import moe.susil.sonora.R
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.settings.AudioQuality
import moe.susil.sonora.data.settings.BitPerfectMode
import moe.susil.sonora.playback.audio.Dial
import moe.susil.sonora.playback.audio.SoundStudio

private val pages = listOf(
    "Welcome to Sonora" to "A quick look around before your first song.",
    "Home" to "Find your mixes, recent favourites and new releases. Speed dial keeps familiar songs close.",
    "Radio" to "Start with a song you love and see where the next one takes you.",
    "Replay" to "Revisit the songs and artists that defined your month.",
    "Library" to "Your playlists, saved albums, downloads and music on this device live here.",
    "Search" to "Look up songs, albums, artists and playlists.",
    "The player" to "Tap the song at the bottom of the screen to open the full player.",
    "Swipe the cover" to "Swipe left for the next song, right for the previous one and down to close.",
    "Sound quality" to "Open the audio details to check the format and bitrate of the current stream.",
    "The ••• menu" to "Save a song, add it to a playlist or share it with friends.",
    "Lyrics" to "Follow along with synced lyrics when available. Tap a timed line to jump there.",
    "Sound" to "Choose how Sonora plays your music. You can fine-tune it later.",
    "Make it yours" to "Choose how your player looks.",
    "More to try" to "These features are waiting whenever you need them."
)

@Composable
internal fun FirstRunTour(modifier: Modifier, still: Boolean, finish: () -> Unit, transfer: @Composable () -> Unit) {
    val pager = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val index = pager.currentPage
    fun move(delta: Int) {
        if (pager.isScrollInProgress) return
        val next = index + delta
        if (next >= pages.size) { finish(); return }
        scope.launch {
            if (still) pager.scrollToPage(next.coerceAtLeast(0))
            else pager.animateScrollToPage(next.coerceAtLeast(0), animationSpec = tween(340))
        }
    }
    BackHandler(index > 0) { move(-1) }
    val gradient = Brush.verticalGradient(listOf(Color(0xffb8163c), Color(0xff540d26),
        Color(0xff200711), Color(0xff090407)))
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xffffb2c4), onSurface = Color.White)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Box(modifier.fillMaxSize().background(gradient).safeDrawingPadding(), contentAlignment = Alignment.Center) {
                Column(Modifier.widthIn(max = 520.dp).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (index > 0) IconButton({ move(-1) }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(finish) { Text(stringResource(R.string.taste_skip), color = Color.White) }
                    }
                    HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i ->
                        val (title, body) = pages[i]
                        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                            val h = (maxHeight * .73f).coerceIn(180.dp, minOf(490.dp, maxWidth * 2f).coerceAtLeast(180.dp))
                            val pairHeight = minOf(h * .55f, maxWidth * .88f)
                            val reveal = remember { Animatable(if (i == 0 && !still) 0f else 1f) }
                            LaunchedEffect(still) {
                                if (still) reveal.snapTo(1f)
                                else if (i == 0) reveal.animateTo(1f, tween(1350, easing = LinearEasing))
                            }
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                when (i) {
                                    0 -> Text("ready?", fontFamily = FontFamily(Font(R.font.sessions_caveat)),
                                        fontSize = 72.sp, lineHeight = 92.sp, modifier = Modifier.drawWithContent {
                                            clipRect(right = size.width * (reveal.value * 1.4f).coerceAtMost(1f)) {
                                                this@drawWithContent.drawContent()
                                            }
                                        })
                                    in 1..10 -> TourPhone(i, h, !still && pager.settledPage == i)
                                    11 -> Text("♫", fontSize = 44.sp, lineHeight = 54.sp)
                                    12 -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TourPhone(1, pairHeight, false)
                                        TourPhone(6, pairHeight, false)
                                    }
                                }
                                val fade = Modifier.graphicsLayer { alpha = (reveal.value * 3f - 2f).coerceIn(0f,1f) }
                                Text(title, fontSize = 29.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center, modifier = fade.semantics { heading() })
                                Text(body, color = Color.White.copy(.78f), fontSize = 15.sp, lineHeight = 20.sp,
                                    textAlign = TextAlign.Center, modifier = fade.widthIn(max = 330.dp))
                                when (i) {
                                    11 -> SoundChoices()
                                    12 -> PlayerChoices()
                                    13 -> { Extras(); transfer() }
                                }
                                Spacer(Modifier.height(2.dp))
                            }
                        }
                    }
                    if (index in 1..10) {
                        val pos = (index - 1) % 5
                        Row(Modifier.padding(vertical = 12.dp).semantics { stateDescription = "${pos+1} of 5" },
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(5) { dot ->
                                val width by animateDpAsState(if (dot == pos) 30.dp else 6.dp,
                                    animationSpec = tween(if (still) 0 else 210), label = "Tour progress")
                                Box(Modifier.size(width, 6.dp).background(Color.White.copy(if (dot == pos) 1f else .32f), CircleShape))
                            }
                        }
                    }
                    Button({ move(1) }, Modifier.padding(horizontal = 22.dp, vertical = 14.dp)
                        .fillMaxWidth().heightIn(min = 54.dp), shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                        Text(stringResource(R.string.taste_continue), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable private fun TourSwitch(label: String, note: String, checked: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color.White.copy(.085f), RoundedCornerShape(18.dp))
        .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(label, fontWeight = FontWeight.SemiBold)
            Text(note, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(.72f))
        }
        Switch(checked, set, Modifier.semantics { contentDescription = label })
    }
}

@Composable private fun SoundChoices() {
    val context = LocalContext.current
    val quality by AppSettings.audioQualityCellular.collectAsStateWithLifecycle()
    val mix by AppSettings.smartFadeEnabled.collectAsStateWithLifecycle()
    val exact by AppSettings.bitPerfectMode.collectAsStateWithLifecycle()
    val studio by SoundStudio.state.collectAsStateWithLifecycle()
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(context) {
        withContext(Dispatchers.IO) { SoundStudio.load(context) }
        loaded = true
    }
    var previous by rememberSaveable { mutableStateOf(if (quality == AudioQuality.LOW) AudioQuality.HIGH else quality) }
    if (loaded && exact == BitPerfectMode.OFF) {
        TourSwitch("Treble enhancement", "Use Sound Studio to add subtle highs on compressed audio.",
            studio.enabled && studio[Dial.DETAIL] > 0f) { on ->
            SoundStudio.change { it.copy(enabled = on || it.enabled, controls = it.controls +
                (Dial.DETAIL to if (on) .55f else 0f)) }
        }
        TourSwitch("AutoMix", "Use tempo and energy to blend tracks.", mix, AppSettings::setSmartFadeEnabled)
    }
    TourSwitch("Save mobile data", "Use low quality on cellular. Wi-Fi stays unchanged.", quality == AudioQuality.LOW) {
        if (it) previous = quality
        AppSettings.setAudioQualityCellular(if (it) AudioQuality.LOW else previous)
    }
}

@Composable private fun PlayerChoices() {
    val full by AppSettings.fullBleedArtwork.collectAsStateWithLifecycle()
    val hidden by AppSettings.hideLyricsPreview.collectAsStateWithLifecycle()
    TourSwitch("Full-screen cover art", "Extend the cover to the edges of the player.", full, AppSettings::setFullBleedArtwork)
    TourSwitch("Lyrics preview", "Show the current line beside the playback controls.", !hidden) {
        AppSettings.setHideLyricsPreview(!it)
    }
}

@Composable private fun Extras() {
    listOf("Share cards" to "Turn a favourite lyric into a picture.",
        "Karaoke" to "Reduce the vocals and take the lead.",
        "Sound Studio" to "Shape the sound with EQ, spatial effects and presets.",
        "Listen Together" to "Invite friends to share a queue.",
        "Recognition" to "Identify a song playing nearby."
    ).forEachIndexed { i, (name, note) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).previewCover(i % 3))
            Column(Modifier.padding(start = 14.dp)) {
                Text(name, fontWeight = FontWeight.Bold)
                Text(note, color = Color.White.copy(.74f), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable private fun TourPhone(page: Int, height: Dp, moving: Boolean) {
    val art by AppSettings.fullBleedArtwork.collectAsStateWithLifecycle()
    val lyrics by AppSettings.hideLyricsPreview.collectAsStateWithLifecycle()
    val phase = remember(page) { Animatable(0f) }
    LaunchedEffect(moving) {
        if (!moving || (page != 7 && page != 10)) phase.snapTo(0f)
        else phase.animateTo(1f, infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart))
    }
    val density = LocalDensity.current
    Box(Modifier.size(height * .47f, height).clearAndSetSemantics { }
        .clip(RoundedCornerShape(height * .065f)).background(Color.Black)
        .border(1.dp, Color.White.copy(.32f), RoundedCornerShape(height * .065f)).padding(3.dp)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val scale = maxWidth.value * density.density / 320f
            CompositionLocalProvider(LocalDensity provides Density(scale.coerceAtLeast(.01f), 1f)) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(36.dp)).background(
                    Brush.verticalGradient(listOf(Color(0xff462542),Color(0xff161120),Color(0xff08070b))))) {
                    if (page <= 5) BrowseDemo(page) else PlayerDemo(page, art, lyrics, phase)
                    Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(10.dp)
                        .background(Color.Black, CircleShape))
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp).size(108.dp, 4.dp)
                        .background(Color.White, CircleShape))
                }
            }
        }
    }
}

@Composable private fun BrowseDemo(page: Int) {
    val names = when (page) {
        1 -> listOf("Speed dial","Recently played")
        2 -> listOf("Stations for you","Start a radio")
        3 -> listOf("Your month","Top albums")
        4 -> listOf("Playlists","Saved albums")
        else -> listOf("Browse genres","Discover")
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 38.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(pages[page].first, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 36.sp)
        if (page == 5) Text("⌕    Songs, artists, albums", Modifier.fillMaxWidth()
            .background(Color.White.copy(.14f),CircleShape).padding(12.dp))
        else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("All","Relax","Energy","Sleep").forEachIndexed { i, title ->
                Text(title, Modifier.background(if (i == 0) Color(0xff834bfa) else Color.White.copy(.12f),
                    CircleShape).padding(horizontal = 12.dp, vertical = 6.dp), fontSize = 12.sp)
            }
        }
        names.forEachIndexed { section, title ->
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            val count = if (section == 0 && page == 1) 3 else 2
            repeat(if (count == 3) 3 else 1) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(count) { i ->
                        val slot = (page + i + row + section) % 3
                        Box(Modifier.weight(1f).aspectRatio(if (page == 1) 1f else .86f)
                            .clip(RoundedCornerShape(12.dp)).previewCover(slot)) {
                            Text(listOf("Sunset","Echo","Orbit")[slot], Modifier.align(Alignment.BottomStart)
                                .fillMaxWidth().background(Color.Black.copy(.44f)).padding(6.dp),
                                fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(14.dp).padding(bottom = 13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)) {
        Row(Modifier.fillMaxWidth().background(Color(0xff342d3b),CircleShape).padding(9.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).previewCover(0))
            Text("  Sunset", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Text("Ⅱ     ▶▶   ", fontSize = 14.sp)
        }
        Row(Modifier.fillMaxWidth().background(Color(0xff201a26),CircleShape).padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween) {
            (1..5).forEach { i ->
                Text(pages[i].first, fontSize = 11.sp, color = if (i == page) Color.White else Color.LightGray)
            }
        }
    }
}

@Composable private fun PlayerDemo(page: Int, full: Boolean, hideLyrics: Boolean, phase: Animatable<Float, AnimationVector1D>) {
    Column(Modifier.fillMaxSize(),horizontalAlignment = Alignment.CenterHorizontally) {
        if (page == 10) {
            Column(Modifier.fillMaxWidth().height(392.dp).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)) {
                Text("Sunset   ·   Sonora", style = MaterialTheme.typography.titleMedium)
                listOf("Welcome to Sonora", "Your music,", "your way.", "Let’s get started.").forEachIndexed { i, line ->
                    Text(line, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.graphicsLayer { alpha = if ((phase.value * 4).toInt() == i) 1f else .35f })
                }
            }
        } else {
            Box(Modifier.fillMaxWidth().height(320.dp).padding(if (full) 0.dp else 24.dp)
                .clip(RoundedCornerShape(if (full) 0.dp else 20.dp))) {
                repeat(if (page == 7) 2 else 1) { slot ->
                    Box(Modifier.matchParentSize().graphicsLayer {
                        if (page == 7) translationX = size.width * (slot - FastOutSlowInEasing.transform(
                            ((phase.value - .25f) * 3f).coerceIn(0f,1f)))
                    }.previewCover(slot))
                }
            }
            Row(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(if (page == 7 && phase.value > .42f) "Echo" else "Sunset",
                    Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("♡    •••", fontSize = 22.sp)
            }
        }
        if (!hideLyrics && page != 10) Text("Your music, your way.   ›", Modifier.fillMaxWidth().padding(horizontal = 22.dp))
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(5.dp).background(Color.Gray,CircleShape)) {
            Box(Modifier.fillMaxWidth(.48f).fillMaxHeight().background(Color.White,CircleShape))
        }
        Text("1:28                          −1:36",fontSize = 12.sp)
        Text("Opus  ·  48 kHz", fontSize = 14.sp, color = Color.LightGray)
        Row(Modifier.padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(42.dp)) {
            Text("◀◀")
            Box(Modifier.size(72.dp).background(Color(0xffffd9db),RoundedCornerShape(22.dp)),contentAlignment = Alignment.Center) {
                Text("Ⅱ",color = Color.Black,fontSize = 30.sp,fontWeight = FontWeight.Black)
            }
            Text("▶▶")
        }
        Text("Lyrics             Sound             Queue",fontSize = 13.sp)
    }
    if (page == 8 || page == 9) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(.44f)),contentAlignment = Alignment.Center) {
            Column(Modifier.width(236.dp).background(Color(0xff392832),RoundedCornerShape(22.dp)).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(17.dp)) {
                val rows = if (page == 8) listOf("Audio details","Source   ·   Opus","Sample rate   ·   48 kHz","Output   ·   Stereo")
                    else listOf("Sunset", "♡   Save to library", "+   Add to playlist", "↗   Share", "↓   Download")
                rows.forEach { Text(it, fontWeight = if (it == rows.first()) FontWeight.Bold else FontWeight.Normal) }
            }
        }
    }
}
