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
    val ink = remember { Animatable(if (still || written) 3f else 0f) }
    LaunchedEffect(still) {
        if (still) ink.snapTo(3f)
        else if (!written) {
            ink.animateTo(1f, tween(1450, easing = LinearEasing))
            kotlinx.coroutines.delay(130)
            ink.animateTo(2f, tween(320))
            kotlinx.coroutines.delay(90)
            ink.animateTo(3f, tween(100))
            kotlinx.coroutines.delay(2_000)
        }
        written = true
    }
    val revealed = written || still
    val fade by animateFloatAsState(if (revealed) 1f else 0f, tween(if (still) 0 else 360), label = "Welcome")
    // Reserve space while writing so the lettering stays in place during the reveal.
    val reveal = Modifier.graphicsLayer { alpha = fade }
        .then(if (revealed) Modifier else Modifier.clearAndSetSemantics {})
    Box(modifier.fillMaxSize().setupSky(still).safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(42.dp))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                ReadyInk { ink.value }
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.setup_opening_line), color = Color.White,
                    style = editorialHeading(26, 33, FontWeight.SemiBold), textAlign = TextAlign.Center,
                    modifier = reveal.semantics { heading() })
            }
            Button(next, reveal.padding(vertical = 14.dp).fillMaxWidth().heightIn(min = 54.dp),
                enabled = revealed, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                Text(stringResource(R.string.taste_continue), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

// Each unit of progress is one pen contact: connected script, question hook, dot.
@Composable
private fun ReadyInk(progress: () -> Float) {
    val word = remember {
        PathMeasure(Path().apply {
            moveTo(8f, 59f)
            // r
            quadTo(14f, 51f, 18f, 43f)
            cubicTo(19f, 54f, 38f, 44f, 30f, 58f)
            cubicTo(18f, 83f, 46f, 75f, 60f, 56f)
            // e
            cubicTo(75f, 34f, 47f, 43f, 45f, 61f)
            cubicTo(43f, 81f, 69f, 75f, 78f, 57f)
            // a
            cubicTo(88f, 39f, 103f, 45f, 98f, 55f)
            cubicTo(92f, 32f, 62f, 73f, 80f, 73f)
            quadTo(91f, 74f, 101f, 46f)
            cubicTo(88f, 83f, 109f, 79f, 122f, 56f)
            // d
            cubicTo(130f, 42f, 145f, 45f, 141f, 55f)
            cubicTo(133f, 34f, 106f, 76f, 124f, 73f)
            cubicTo(139f, 71f, 146f, 35f, 155f, 12f)
            cubicTo(147f, 39f, 121f, 106f, 170f, 46f)
            // y
            cubicTo(150f, 88f, 178f, 76f, 190f, 46f)
            cubicTo(183f, 67f, 174f, 111f, 164f, 104f)
            cubicTo(150f, 94f, 186f, 77f, 205f, 59f)
        }, false)
    }
    val hook = remember {
        PathMeasure(Path().apply {
            moveTo(226f, 30f)
            cubicTo(204f, 28f, 228f, 6f, 249f, 14f)
            cubicTo(267f, 23f, 251f, 39f, 237f, 40f)
            quadTo(219f, 43f, 225f, 52f)
        }, false)
    }
    val pen = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 7f
    } }
    val segment = remember { Path() }
    Canvas(Modifier.widthIn(max = 246.dp).fillMaxWidth().aspectRatio(266f / 116f)
        .semantics { contentDescription = "Ready?" }) {
        val phase = progress()
        val canvas = drawContext.canvas.nativeCanvas
        val save = canvas.save()
        try {
            canvas.scale(size.width / 266f, size.height / 116f)
            segment.rewind()
            word.getSegment(0f, word.length * phase.coerceIn(0f, 1f), segment, true)
            if (phase > 1f) {
                hook.getSegment(0f, hook.length * (phase - 1f).coerceAtMost(1f), segment, true)
            }
            canvas.drawPath(segment, pen)
            if (phase > 2f) {
                pen.strokeWidth = 9f * (phase - 2f)
                canvas.drawPoint(221f, 69f, pen)
                pen.strokeWidth = 7f
            }
        } finally {
            canvas.restoreToCount(save)
        }
    }
}
