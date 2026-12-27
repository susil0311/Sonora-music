package moe.susil.sonora.ui.onboarding

import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import moe.susil.sonora.ui.replay.cacheForSharing
import moe.susil.sonora.ui.replay.sendIntent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import moe.susil.sonora.R
import kotlin.math.*

@Composable
internal fun Modifier.auraMotion(enabled: Boolean, phase: Animatable<Float, AnimationVector1D>,
    reflection: MutableFloatState): Modifier {
    if (!enabled) return this
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    var device by remember { mutableStateOf(Offset.Zero) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    val x by animateFloatAsState(drag.x + device.x, spring(.72f, 340f), label = "Aura yaw")
    val y by animateFloatAsState(drag.y + device.y, spring(.72f, 340f), label = "Aura pitch")
    val arrival = remember { Animatable(0f) }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch { arrival.animateTo(1f, spring(.78f, 190f)) }
            launch {
                phase.snapTo(0f)
                phase.animateTo(1f, infiniteRepeatable(tween(8200, easing = LinearEasing)))
            }
            val manager = context.getSystemService(SensorManager::class.java) ?: return@repeatOnLifecycle
            val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: return@repeatOnLifecycle
            val listener = object : SensorEventListener {
                private var origin: Offset? = null
                override fun onSensorChanged(event: SensorEvent) {
                    val point = Offset(event.values[0], event.values[1])
                    val delta = point - (origin ?: point.also { origin = it })
                    device = Offset(delta.x.coerceIn(-4f, 4f), delta.y.coerceIn(-4f, 4f))
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            try {
                manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                awaitCancellation()
            } finally {
                manager.unregisterListener(listener)
                device = Offset.Zero
            }
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { x }.collect { reflection.floatValue = it }
    }
    return pointerInput(Unit) {
        detectHorizontalDragGestures(onDragEnd = { drag = Offset.Zero }, onDragCancel = { drag = Offset.Zero }) { change, _ ->
            val point = change.position
            drag = Offset((point.x / size.width - .5f).coerceIn(-.5f, .5f) * 28f,
                (point.y / size.height - .5f).coerceIn(-.5f, .5f) * 22f)
        }
    }.graphicsLayer {
        cameraDistance = density * 36f
        rotationY = x - (1f - arrival.value) * 32f
        rotationX = -y
        translationY = 3.dp.toPx() * sin(phase.value * 2f * PI).toFloat()
        scaleX = .9f + .1f * arrival.value
        scaleY = scaleX
    }
}

/** One timeline for the whole pass. Smoothstep leaves each layer stationary at both ends. */
internal fun auraStage(time: Float, start: Float): Float {
    val t = ((time - start) / .4f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@Composable
internal fun AuraCelebration(modifier: Modifier, tint: Color) {
    val burst = remember { Animatable(0f) }
    LaunchedEffect(Unit) { burst.animateTo(1f, tween(940, 600, LinearEasing)) }
    Canvas(modifier) {
        val t = burst.value
        if (t <= 0f || t >= 1f) return@Canvas
        val origin = Offset(size.width * .68f, size.height * .42f)
        val radius = size.height * (1f - (1f - t).pow(3))
        drawCircle(tint, radius * .62f, origin, (1f - t) * .55f, Stroke(2.dp.toPx()))
        repeat(24) { i ->
            val a = i * PI / 12
            val direction = Offset(cos(a).toFloat(), sin(a).toFloat())
            val p = origin + direction * (radius * (.52f + i % 5 * .11f)) + Offset(0f, t * t * size.height * .46f)
            drawLine(if (i % 2 == 0) tint else Color.White, p, p + direction * 5.dp.toPx(),
                strokeWidth = 2.dp.toPx(), alpha = 1f - t)
        }
    }
}

@Composable
internal fun ShareAura(layer: GraphicsLayer, enabled: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    TextButton(enabled = enabled && !busy, onClick = {
        busy = true
        scope.launch {
            try {
                val bitmap = layer.toImageBitmap().asAndroidBitmap()
                val uri = cacheForSharing(context, bitmap, "sonora-onboarding-aura.png")
                    ?: error("Cannot cache Aura")
                context.startActivity(Intent.createChooser(sendIntent(uri),
                    context.getString(R.string.soundprint_signature_label)))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(context, R.string.soundprint_card_action_failed, Toast.LENGTH_SHORT).show()
            } finally {
                busy = false
            }
        }
    }) { Text(stringResource(R.string.soundprint_card_share)) }
}
