package moe.susil.sonora.ui.onboarding

import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.composed
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import moe.susil.sonora.R

internal val setupGradient = Brush.verticalGradient(
    0f to Color(0xffaf173b), .4f to Color(0xff4c0e22),
    .67f to Color(0xff1c0710), 1f to Color(0xff090508)
)

internal fun Modifier.setupSky(still: Boolean, finale: Boolean = false) = composed {
    val drift = remember { Animatable(0f) }
    val shade by animateFloatAsState(if (finale) .46f else 0f, tween(if (still) 0 else 800), label = "Listening dusk")
    LaunchedEffect(still) {
        if (still) drift.snapTo(0f)
        else drift.animateTo(1f, infiniteRepeatable(tween(9700), RepeatMode.Reverse))
    }
    val glow = remember { Brush.radialGradient(listOf(Color(0x40ff486f), Color.Transparent)) }
    background(setupGradient).drawBehind {
        if (!still) {
            val x = size.width * (drift.value - .5f)
            translate(left = x, top = -size.height * .35f) {
                drawRect(glow)
            }
        }
        if (shade > 0f) drawRect(Color.Black, alpha = shade)
    }
}

@Composable
internal fun ReadyIntro(modifier: Modifier, still: Boolean, next: () -> Unit) {
    var written by rememberSaveable { mutableStateOf(false) }
    val ink = remember { Animatable(if (still || written) 1f else 0f) }
    LaunchedEffect(still) {
        if (still) ink.snapTo(1f)
        else if (!written) ink.animateTo(1f, tween(1580, easing = LinearEasing))
        written = true
    }
    Box(modifier.fillMaxSize().setupSky(still).safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(42.dp))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                ReadyInk { ink.value }
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.setup_opening_line), color = Color.White, fontSize = 21.sp, lineHeight = 28.sp,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() })
            }
            val fade by animateFloatAsState(if (written || still) 1f else 0f, tween(if (still) 0 else 320), label = "Begin")
            Button(next, Modifier.graphicsLayer { alpha = fade }.padding(vertical = 14.dp).fillMaxWidth().heightIn(min = 54.dp),
                enabled = written || still, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                Text(stringResource(R.string.taste_continue), fontWeight = FontWeight.Bold)
            }
        }
    }
}

// Separate pen lifts keep the cross strokes in writing order.
@Composable private fun ReadyInk(progress: () -> Float) {
    val strokes = remember {
        listOf(
            Path().apply {
                moveTo(12f,99f); quadTo(21f,61f,34f,21f)
            },
            Path().apply {
                moveTo(13f,34f)
                cubicTo(56f,0f,94f,38f,23f,61f)
                quadTo(44f,75f,50f,100f)
            },
            Path().apply {
                moveTo(56f,79f); cubicTo(87f,78f,99f,48f,78f,54f)
                cubicTo(55f,61f,42f,116f,81f,93f)
            },
            Path().apply {
                moveTo(133f,64f); cubicTo(123f,30f,78f,110f,109f,96f)
                quadTo(124f,88f,135f,59f); quadTo(122f,115f,145f,91f)
            },
            Path().apply {
                moveTo(192f,65f); cubicTo(177f,48f,151f,75f,156f,96f)
                cubicTo(166f,113f,201f,51f,213f,19f)
                quadTo(186f,76f,190f,100f)
            },
            Path().apply {
                moveTo(219f,60f); cubicTo(231f,63f,207f,111f,229f,91f)
                quadTo(242f,80f,253f,62f); quadTo(228f,112f,218f,137f)
            },
        ).map { PathMeasure(it, false) }
    }
    val total = remember(strokes) { strokes.sumOf { it.length.toDouble() }.toFloat() }
    val pen = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 7.4f
    } }
    val segment = remember { Path() }
    Canvas(Modifier.widthIn(max = 170.dp).fillMaxWidth().aspectRatio(266f/148f)
        .semantics { contentDescription = "Ready" }) {
        var distance = total * progress()
        val canvas = drawContext.canvas.nativeCanvas
        val save = canvas.save()
        try {
            canvas.scale(size.width / 266f, size.height / 148f)
            for (stroke in strokes) {
                if (distance <= 0f) break
                segment.rewind()
                stroke.getSegment(0f, minOf(stroke.length, distance), segment, true)
                canvas.drawPath(segment, pen)
                distance -= stroke.length
            }
        } finally {
            canvas.restoreToCount(save)
        }
    }
}
