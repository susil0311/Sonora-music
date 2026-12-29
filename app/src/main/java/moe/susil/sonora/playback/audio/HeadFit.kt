package moe.susil.sonora.playback.audio

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.PointF
import android.media.FaceDetector
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** Relative image spans cancel the display scale. This is an estimate, not a measured HRTF. */
internal fun estimatedWidthCm(eyeGap: Float, headSpan: Float, pupilMm: Float): Float? {
    if (eyeGap !in .04f..0.65f || headSpan !in .2f..1f || pupilMm !in 45f..80f) return null
    return (headSpan * pupilMm / (10f * eyeGap)).takeIf { it in 13f..20f }
}

private data class Eyes(val x: Float, val y: Float, val gap: Float)

@Suppress("DEPRECATION")
private fun locateEyes(image: Bitmap): Eyes? {
    val w = minOf(image.width, 640) and -2
    if (w < 2) return null
    val h = (image.height.toLong() * w / image.width).toInt().coerceAtLeast(2)
    val small = Bitmap.createScaledBitmap(image, w, h, true)
    val rgb = small.copy(Bitmap.Config.RGB_565, false) ?: return null
    return try {
        val faces = arrayOfNulls<FaceDetector.Face>(2)
        if (FaceDetector(w, h, 2).findFaces(rgb, faces) != 1) return null
        val face = faces[0] ?: return null
        val centre = PointF()
        face.getMidPoint(centre)
        Eyes(centre.x / w, centre.y / h, face.eyesDistance() / w)
            .takeIf { it.gap in .04f..0.65f && it.x in .1f..0.9f && it.y in 0f..1f }
    } finally {
        rgb.recycle()
        if (small !== image) small.recycle()
    }
}

@Composable
internal fun HeadFit(initial: Float, onDismiss: () -> Unit, applyWidth: (Float) -> Unit) {
    val context = LocalContext.current
    var manual by remember { mutableFloatStateOf(initial) }
    var live by remember { mutableStateOf(false) }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var eyes by remember { mutableStateOf(Eyes(.5f, .44f, .23f)) }
    var span by remember { mutableFloatStateOf(.56f) }
    var pupil by remember { mutableFloatStateOf(63f) }
    var analysing by remember { mutableStateOf(false) }
    var aligned by remember { mutableStateOf(false) }
    var estimate by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        live = granted
        error = if (granted) null else "Camera access is off. You can enter your width manually."
    }
    val still = frame
    LaunchedEffect(still) {
        if (still == null) return@LaunchedEffect
        val found = withContext(Dispatchers.Default) { runCatching { locateEyes(still) }.getOrNull() }
        eyes = found ?: Eyes(.5f, .44f, .23f)
        span = .56f
        aligned = false
        error = if (found == null) "No clear eye pair. Align the guides manually or retake." else null
        analysing = false
        estimate = true
    }
    val fitsFrame = eyes.x >= span / 2 && eyes.x <= 1f - span / 2
    val result = if (estimate) estimatedWidthCm(eyes.gap, span, pupil)?.takeIf { fitsFrame } else manual
    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(
            securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn,
        ),
        onDismissRequest = onDismiss,
        title = { Text(if (still == null) "Fit to my head" else "Check your fit") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    live -> {
                        Text("Face the camera straight on. Centre your head with both ears visible.")
                        CapturePreview(onFrame = {
                            analysing = true
                            frame = it
                            live = false
                        }, failure = {
                            live = false
                            error = "Front camera unavailable. Use manual width."
                        })
                        TextButton(onClick = { live = false }) { Text("Use manual width") }
                    }
                    still != null -> {
                        Box(Modifier.fillMaxWidth().aspectRatio(still.width.toFloat() / still.height)) {
                            Image(still.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                            Canvas(Modifier.fillMaxSize()) {
                                for (side in listOf(-1f, 1f)) {
                                    val x = (eyes.x + side * span / 2) * size.width
                                    drawLine(Color.Cyan, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                                    drawCircle(Color.Yellow, 6.dp.toPx(),
                                        Offset((eyes.x + side * eyes.gap / 2) * size.width, eyes.y * size.height),
                                        style = Stroke(2.dp.toPx()))
                                }
                            }
                        }
                        if (analysing) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else {
                            Text("Place the yellow rings over your pupils and the blue lines at the sides of your head. The default pupil distance is an assumption.")
                            FitSlider("Horizontal centre", eyes.x, .1f..0.9f) { eyes = eyes.copy(x = it) }
                            FitSlider("Eye height", eyes.y, 0f..1f) { eyes = eyes.copy(y = it) }
                            FitSlider("Eye spacing", eyes.gap, .04f..0.65f) { eyes = eyes.copy(gap = it) }
                            FitSlider("Head span", span, .2f..1f) { span = it; aligned = true }
                            FitSlider("Pupil distance · %.1f mm".format(Locale.ROOT, pupil), pupil, 45f..80f) { pupil = it }
                            if (!aligned) Text("Adjust the head span before applying the estimate.")
                            Row {
                                TextButton(onClick = { frame = null; live = true; estimate = false; error = null }) { Text("Retake") }
                                TextButton(onClick = {
                                    manual = result ?: manual
                                    estimate = false
                                    frame = null
                                    error = null
                                }) { Text("Edit manually") }
                            }
                        }
                    }
                    else -> {
                        Text("Enter your head width or use a front-camera photo to estimate it. Processing stays on this device. The image is discarded when you leave. Only the width is saved.")
                        FitSlider("Width in centimetres", manual, 13f..20f) { manual = it }
                        OutlinedButton(onClick = {
                            error = null
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) live = true
                            else permission.launch(Manifest.permission.CAMERA)
                        }) { Text("Use front camera") }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!live && !analysing) Text(result?.let { "Head width · %.1f cm".format(Locale.ROOT, it) }
                    ?: "Outside the supported 13–20 cm range. Adjust the guides or enter a width.")
            }
        },
        confirmButton = {
            TextButton(enabled = !live && !analysing && result != null && (!estimate || aligned), onClick = { result?.let(applyWidth) }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable private fun FitSlider(title: String, v: Float, range: ClosedFloatingPointRange<Float>, update: (Float) -> Unit) {
    Text(title, style = MaterialTheme.typography.labelMedium)
    Slider(value = v, onValueChange = update, valueRange = range, modifier = Modifier.semantics { contentDescription = title })
}

@Composable private fun CapturePreview(onFrame: (Bitmap) -> Unit, failure: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val view = remember(context) { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    val fail by rememberUpdatedState(failure)
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(ready) {
        if (!ready) {
            kotlinx.coroutines.delay(12000L)
            if (!ready) fail()
        }
    }
    DisposableEffect(view, lifecycle) {
        var disposed = false
        var provider: ProcessCameraProvider? = null
        val preview = Preview.Builder().build()
        val observer = androidx.lifecycle.Observer<PreviewView.StreamState> { ready = it == PreviewView.StreamState.STREAMING }
        view.previewStreamState.observe(lifecycle, observer)
        runCatching {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (!disposed) runCatching {
                    val camera = future.get()
                    provider = camera
                    preview.setSurfaceProvider(view.surfaceProvider)
                    camera.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_FRONT_CAMERA, preview)
                }.onFailure { fail() }
            }, ContextCompat.getMainExecutor(context))
        }.onFailure { fail() }
        onDispose {
            disposed = true
            view.previewStreamState.removeObserver(observer)
            provider?.unbind(preview)
        }
    }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxWidth().aspectRatio(.9f))
    Button(enabled = ready, onClick = { view.bitmap?.let(onFrame) ?: fail() }) { Text("Capture for fit") }
}
