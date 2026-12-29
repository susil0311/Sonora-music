package moe.susil.sonora.playback.audio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlin.math.*

internal val Scene.tint get() = when (this) {
    Scene.STEREO -> Color(0xFFACC6FF)
    Scene.AIR -> Color(0xFFAE91FF)
    Scene.RESONANCE -> Color(0xFFF583D6)
    Scene.FOCUS -> Color(0xFF77DCFF)
    Scene.CINEMA -> Color(0xFFFF7469)
    Scene.WARM -> Color(0xFFFFB858)
    Scene.REFERENCE -> Color(0xFF66EAC0)
    Scene.BINAURAL -> Color(0xFFC996FF)
}

@Composable
internal fun ProfileReveal(scene: Scene, reduced: Boolean, status: String, close: () -> Unit) {
    val phase = remember(scene) { Animatable(0f) }
    val finish by rememberUpdatedState(close)
    LaunchedEffect(scene, reduced) {
        if (reduced) {
            phase.snapTo(.55f)
            delay(1200L)
        } else {
            phase.animateTo(1f, tween(2350, easing = LinearEasing))
            delay(250L)
        }
        finish()
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                Color(0xFF090912), lerp(Color(0xFF080810), scene.tint, .23f), Color(0xFF06060C)
            ))).safeDrawingPadding().padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TextButton(onClick = close, modifier = Modifier.align(Alignment.End)) { Text("Done", color = Color.White) }
            Canvas(Modifier.weight(1f).fillMaxWidth()) { profileArt(scene, phase.value) }
            Text(scene.title, color = Color.White, style = MaterialTheme.typography.headlineLarge)
            Text(scene.detail, color = scene.tint, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 12.dp))
            // A visual countdown, never a claim that the decoder is loading.
            if (!reduced) Canvas(Modifier.width(164.dp).height(4.dp)) {
                val step = size.width / 4
                repeat(4) { i ->
                    val start = Offset(i * step, center.y)
                    val length = step * .88f
                    drawLine(Color.White.copy(alpha = .2f), start, start + Offset(length, 0f), 2.dp.toPx())
                    drawLine(scene.tint, start, start + Offset(length * (phase.value * 4 - i).coerceIn(0f, 1f), 0f), 2.dp.toPx())
                }
            }
            Text(status, color = Color.White, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 20.dp, bottom = 28.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

internal fun DrawScope.profileArt(scene: Scene, time: Float) {
    val r = size.minDimension * .42f
    if (r < 1f) return
    val ink = scene.tint
    val phase = time * 2f * PI.toFloat()
    val origin = center
    fun point(x: Float, y: Float) = origin + Offset(x * r, y * r)
    fun glow(p: Offset) {
        drawCircle(Brush.radialGradient(listOf(ink, Color.Transparent), p, r * .13f), r * .13f, p)
        drawCircle(Color.White, r * .017f, p)
    }
    val line = 1.25.dp.toPx()
    drawCircle(Brush.radialGradient(listOf(ink.copy(alpha = .16f), Color.Transparent), origin, r), r)
    when (scene) {
        Scene.STEREO -> for (side in listOf(-1, 1)) {
            val p = point(side * .34f, 0f)
            repeat(5) { i ->
                val t = (time + i / 5f) % 1f
                drawCircle(ink.copy(alpha = 1f - t), r * t * .58f, p, style = Stroke(line))
            }
            glow(p)
        }
        Scene.AIR -> {
            repeat(4) { i ->
                val h = (i - 1.5f) * .28f
                drawOval(ink.copy(alpha = .38f), point(-.88f, h - .23f),
                    androidx.compose.ui.geometry.Size(1.76f * r, .46f * r), style = Stroke(line))
                val a = phase + i * 1.57f
                glow(point(.88f * cos(a), h + .23f * sin(a)))
            }
            drawCircle(Color.White, r * .085f, point(0f, -.04f))
            drawArc(Color.White, 180f, 180f, true, point(-.16f, .08f), androidx.compose.ui.geometry.Size(.32f*r, .24f*r))
        }
        Scene.RESONANCE -> {
            repeat(9) { j ->
                val t = (time + j / 9f) % 1f
                val path = Path()
                for (i in 0..120) {
                    val a = i * PI.toFloat() / 60
                    val radius = (.08f + .87f * t) * (1f + .055f * sin(a * 7 + phase + j))
                    val p = point(radius * cos(a), radius * sin(a))
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                drawPath(path, ink.copy(alpha = 1f - t), style = Stroke(line))
            }
            glow(origin)
        }
        Scene.CINEMA -> {
            repeat(6) { j ->
                val t = (j / 6f + time) % 1f
                val w = .24f + .72f * t
                drawRect(ink.copy(alpha = .6f * (1f - t)), point(-w, -.64f*w),
                    androidx.compose.ui.geometry.Size(2*r*w, 1.28f*r*w), style = Stroke(line))
            }
            for (x in listOf(-1f, 1f)) for (y in listOf(-.64f, .64f)) {
                drawLine(ink.copy(alpha = .5f), point(x,y), point(x*.24f,y*.24f), line)
            }
            repeat(3) { i -> glow(point(.68f * sin(phase + i*2f), .4f * cos(phase*2 + i))) }
        }
        Scene.BINAURAL -> {
            val turn = .64f * sin(phase)
            for (j in -10..10) {
                val latitude = j * .135f
                repeat(32) { i ->
                    val a = i * PI.toFloat() / 16 + turn
                    val depth = cos(a) * cos(latitude)
                    val y = sin(latitude)
                    val x = (.73f - .14f * max(y, 0f)) * cos(latitude) * sin(a)
                    drawCircle(ink.copy(alpha = .52f + .43f * depth), line * .73f, point(x, y + depth * .06f))
                }
            }
            for (side in listOf(-1f, 1f)) glow(point(side * .79f * cos(turn), .04f))
        }
        else -> {
            val lines = if (scene == Scene.FOCUS) 1 else 7
            repeat(lines) { j ->
                val path = Path()
                for (i in 0..100) {
                    val x = i / 50f - 1f
                    val y = when (scene) {
                        Scene.FOCUS -> .31f * sin(x*5 + phase) + .12f * cos(x*13 - phase)
                        Scene.WARM -> (j-3)*.22f + .14f * cos(32*x + phase+j) * exp(-10*x*x)
                        else -> (j-3)*.2f * cos(x*1.6f + phase) + .05f * sin(7*x + j + phase)
                    }
                    val p = point(x, y)
                    if (i == 0) path.moveTo(p.x,p.y) else path.lineTo(p.x,p.y)
                    if (lines == 1) {
                        drawLine(ink.copy(alpha = .2f), p, point(x,.72f))
                        if (i == (time*100).toInt()) glow(p)
                    }
                }
                drawPath(path, ink.copy(alpha = if (lines == 1) 1f else .48f + .07f*j), style = Stroke(line))
            }
        }
    }
}
