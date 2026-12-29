package moe.susil.sonora.ui.onboarding

import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import androidx.compose.animation.core.Animatable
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

@Composable
internal fun ReadyIntro(modifier: Modifier, still: Boolean, next: () -> Unit) {
    var written by rememberSaveable { mutableStateOf(false) }
    val ink = remember { Animatable(if (still || written) 1f else 0f) }
    LaunchedEffect(still) {
        if (still) ink.snapTo(1f)
        else if (!written) ink.animateTo(1f, tween(1900, easing = LinearEasing))
        written = true
    }
    Box(modifier.fillMaxSize().background(setupGradient).safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            TextButton(next, Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.taste_skip), color = Color.White)
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                ReadyInk { ink.value }
                Spacer(Modifier.height(16.dp))
                Text("Welcome to Sonora", color = Color.White, fontSize = 29.sp, lineHeight = 36.sp,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(12.dp))
                Text("Let’s set up your first listen.", color = Color.White.copy(alpha = .78f),
                    fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
            }
            Button(next, Modifier.padding(vertical = 14.dp).fillMaxWidth().heightIn(min = 54.dp),
                shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                Text(stringResource(R.string.taste_continue), fontWeight = FontWeight.Bold)
            }
        }
    }
}

// Separate pen lifts keep the cross strokes and punctuation in writing order.
@Composable private fun ReadyInk(progress: () -> Float) {
    val strokes = remember {
        listOf(
            Path().apply {
                moveTo(22f,54f); quadTo(12f,78f,8f,99f)
                cubicTo(12f,78f,38f,60f,51f,60f)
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
            Path().apply {
                moveTo(285f,35f); cubicTo(275f,9f,324f,-1f,315f,25f)
                cubicTo(308f,42f,284f,46f,281f,75f)
            },
            Path().apply { moveTo(278f,95f); lineTo(274f,99f) }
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
    Canvas(Modifier.widthIn(max = 170.dp).fillMaxWidth().aspectRatio(326f/148f)
        .semantics { contentDescription = "ready?" }) {
        var distance = total * progress()
        val canvas = drawContext.canvas.nativeCanvas
        val save = canvas.save()
        try {
            canvas.scale(size.width / 326f, size.height / 148f)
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
