package moe.susil.sonora.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import moe.susil.sonora.data.listentogether.SessionRecap
import moe.susil.sonora.ui.replay.cacheForSharing
import moe.susil.sonora.ui.replay.sendIntent
import moe.susil.sonora.ui.theme.rememberArtworkPalette
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private enum class CardFormat(val label: String, val height: Int) {
    Square("Square", 360), Portrait("Portrait", 450), Story("Story", 640)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SessionCard(summary: SessionRecap, close: () -> Unit, save: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layers = listOf(rememberGraphicsLayer(), rememberGraphicsLayer(), rememberGraphicsLayer())
    val reduced = rememberMixtapeReduceMotion()
    val pager = rememberPagerState(pageCount = { 3 })
    var format by remember { mutableStateOf(CardFormat.Portrait) }
    var includePhotos by remember(summary) { mutableStateOf(true) }
    var sharing by remember { mutableStateOf(false) }
    val top = remember(summary) { summary.tracks.maxBy { summary.playCounts[it.videoId] ?: 0 } }
    val color = rememberArtworkPalette(top.thumbnailUrl).accent
    val ink = lerp(color, Color.White, .68f)
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lerp(Color(0xFF141315), color, .08f), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Our session", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CardFormat.entries.forEach { choice ->
                    FilterChip(selected = format == choice, onClick = { format = choice }, label = { Text(choice.label) })
                }
            }
            HorizontalPager(state = pager, pageSpacing = 12.dp, modifier = Modifier.widthIn(max = 350.dp).fillMaxWidth()) { page ->
                val layer = layers[page]
                BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(360f / format.height).clip(RoundedCornerShape(24.dp))
                    .graphicsLayer {
                        val distance = abs(pager.currentPage - page + pager.currentPageOffsetFraction).coerceAtMost(1f)
                        if (!reduced) {
                            scaleX = 1f - distance * .06f
                            scaleY = scaleX
                            alpha = 1f - distance * .25f
                        }
                    }, contentAlignment = Alignment.Center) {
                    val fit = constraints.maxWidth / 1080f
                    // The preview scales the finished 1080px card, leaving the export at full size.
                    CompositionLocalProvider(LocalDensity provides Density(3f, 1f)) {
                        Column(Modifier.requiredSize(360.dp, format.height.dp).graphicsLayer {
                            scaleX = fit
                            scaleY = fit
                        }.drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }.background(Brush.linearGradient(listOf(lerp(Color(0xFF322037), color, .46f),
                            lerp(Color(0xFF171324), color, .17f), Color(0xFF100F16)))).padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween) {
                            Text("SONORA     /     LISTEN TOGETHER", color = ink, fontSize = 11.sp, letterSpacing = 1.8.sp)
                            Box(Modifier.size(if (format == CardFormat.Square) 132.dp else 180.dp), contentAlignment = Alignment.Center) {
                                val radius = if (format == CardFormat.Square) 51 else 74
                                PartyCover(top, Modifier.size(radius.dp * 1.48f))
                                if (includePhotos) {
                                    val faces = summary.people.take(10)
                                    faces.forEachIndexed { i, person ->
                                        val angle = Math.PI * 2 * i / faces.size - Math.PI / 2
                                        Box(Modifier.offset((radius * cos(angle)).dp, (radius * sin(angle)).dp)) {
                                            Portrait(person.displayName, person.avatarUrl, ink, 30.dp)
                                        }
                                    }
                                }
                            }
                            val seconds = summary.elapsedMs / 1000
                            val duration = if (seconds < 60) "$seconds sec" else "${seconds / 60} min"
                            val headline = when (page) {
                                0 -> "$duration together"
                                1 -> top.title
                                else -> summary.favourite ?: "Our highlights"
                            }
                            Text(when (page) {
                                0 -> "OUR SESSION"
                                1 -> "MOST PLAYED"
                                else -> if (summary.favourite != null) "MOST REACTED TO" else "SESSION HIGHLIGHTS"
                            }, color = ink, fontSize = 12.sp, letterSpacing = 2.sp)
                            Text(headline, fontSize = 26.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val details = when (page) {
                                0 -> listOf("${summary.people.size} listeners  ·  ${summary.plays} plays  ·  ${summary.tracks.size} songs")
                                1 -> listOf(top.artist, "${summary.playCounts[top.videoId] ?: 1} plays")
                                else -> summary.moments.ifEmpty { summary.tracks.takeLast(3).map { it.title } }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                details.forEach {
                                    Text(it, fontSize = 14.sp, lineHeight = 18.sp, color = ink,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
                repeat(3) { page ->
                    Box(Modifier.size(36.dp).clickable {
                        scope.launch { if (reduced) pager.scrollToPage(page) else pager.animateScrollToPage(page) }
                    }, contentAlignment = Alignment.Center) {
                        Box(Modifier.size(if (pager.currentPage == page) 20.dp else 6.dp, 6.dp)
                            .background(if (pager.currentPage == page) ink else Color.Gray, CircleShape))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(includePhotos, { includePhotos = it })
                Text("Include listener photos", fontSize = 13.sp)
            }
            Button(modifier = Modifier.fillMaxWidth(), enabled = !sharing && !pager.isScrollInProgress, onClick = {
                sharing = true
                val layer = layers[pager.currentPage]
                scope.launch {
                    try {
                        withFrameNanos { }
                        val image = layer.toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
                        val uri = checkNotNull(cacheForSharing(context, checkNotNull(image), fileName = "sonora-session.png"))
                        context.startActivity(Intent.createChooser(sendIntent(uri), "Share our session"))
                    } catch (failure: Exception) {
                        if (failure is kotlinx.coroutines.CancellationException) throw failure
                        Toast.makeText(context, "Couldn’t share this card", Toast.LENGTH_SHORT).show()
                    } finally { sharing = false }
                }
            }) { Text("Share this card") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = save) { Text("Save as playlist", color = ink) }
                TextButton(onClick = close) { Text("Done", color = ink) }
            }
        }
    }
}
