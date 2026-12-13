package moe.susil.sonora.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import moe.susil.sonora.data.listentogether.SessionRecap
import moe.susil.sonora.ui.replay.cacheForSharing
import moe.susil.sonora.ui.replay.sendIntent

@Composable
internal fun SessionCard(summary: SessionRecap, close: () -> Unit, save: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val rose = Color(0xFFFFBDCD)
    var includePhotos by remember(summary) { mutableStateOf(true) }
    Dialog(onDismissRequest = close) {
        Surface(shape = RoundedCornerShape(26.dp), color = Color(0xFF17151B), contentColor = Color.White) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                Column(Modifier.fillMaxWidth().drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }.background(Brush.linearGradient(listOf(Color(0xFF85233F), Color(0xFF361B36), Color(0xFF171524))))
                    .padding(22.dp)) {
                    Text("SONORA    /    LISTEN TOGETHER", color = rose, fontSize = 11.sp, letterSpacing = 1.sp)
                    Text("Our session", fontWeight = FontWeight.Bold, fontSize = 31.sp, modifier = Modifier.padding(vertical = 14.dp))
                    if (includePhotos) Row(horizontalArrangement = Arrangement.spacedBy((-9).dp)) {
                        summary.people.take(7).forEach { Portrait(it.displayName, it.avatarUrl, rose, 38.dp) }
                    }
                    val seconds = summary.elapsedMs / 1000
                    val duration = if (seconds < 60) "$seconds sec" else "${seconds / 60} min"
                    Text("$duration together · ${summary.people.size} listeners", color = rose, modifier = Modifier.padding(top = 10.dp))
                    Text("${summary.plays} plays · ${summary.tracks.size} songs", fontWeight = FontWeight.SemiBold)
                    Text(if (summary.favourite != null) "MOST REACTED TO" else "FIRST SONG",
                        color = rose, fontSize = 11.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 22.dp))
                    Text(summary.favourite ?: summary.tracks.first().title, fontSize = 21.sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (summary.moments.isNotEmpty()) {
                        Text("SHARED MOMENTS", color = rose, fontSize = 11.sp, modifier = Modifier.padding(top = 18.dp))
                        summary.moments.forEach { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(includePhotos, { includePhotos = it })
                    Text("Include listener photos", fontSize = 13.sp)
                }
                Button(modifier = Modifier.fillMaxWidth(), onClick = {
                    scope.launch {
                        runCatching {
                            val image = layer.toImageBitmap().asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                            val uri = checkNotNull(cacheForSharing(context, checkNotNull(image), fileName = "sonora-session.png"))
                            context.startActivity(Intent.createChooser(sendIntent(uri), "Share our session"))
                        }.onFailure { Toast.makeText(context, "Couldn’t share this card", Toast.LENGTH_SHORT).show() }
                    }
                }) { Text("Share card") }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = save) { Text("Save as playlist") }
                    TextButton(onClick = close) { Text("Done") }
                }
            }
        }
    }
}
