package moe.susil.sonora.playback.audio

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.delay
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.settings.BitPerfectMode
import moe.susil.sonora.playback.audio.bitperfect.BitPerfectOutput

@Composable
internal fun CameraTrackingControl(s: StudioState) {
    val context = LocalContext.current
    val enabled by HeadMotion.enabled.collectAsStateWithLifecycle()
    val message by HeadMotion.message.collectAsStateWithLifecycle()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) HeadMotion.start() else HeadMotion.stop("Camera access denied. Static binaural audio is still available.")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Camera head tracking", Modifier.weight(1f))
        Switch(checked = enabled, enabled = enabled || (s.active && s[Dial.MONO] < .5f),
            modifier = Modifier.semantics { contentDescription = "Camera head tracking" },
            onCheckedChange = { on ->
                if (!on) HeadMotion.stop()
                else if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    HeadMotion.start()
                } else permission.launch(Manifest.permission.CAMERA)
            })
    }
    Text(when {
        !s.active -> "Enable Studio processing and turn off bypass to track."
        s[Dial.MONO] >= .5f -> "Turn off mono for directional sound."
        message.isNotBlank() -> message
        else -> "Use headphones. Face the screen and hold still when you switch tracking on."
    }, style = MaterialTheme.typography.bodySmall)
    Text("Uses the front camera while Sonora is open, including after you close this sheet. Images stay on device and are not saved. Leaving the app stops tracking.",
        style = MaterialTheme.typography.bodySmall)
    if (enabled) TextButton(onClick = { HeadMotion.recenter.value++ }) { Text("Recenter") }
}

/** Owned by the app screen, independent of the Studio sheet's lifetime. */
@Composable
internal fun HeadTrackingHost() {
    val requested by HeadMotion.enabled.collectAsState()
    if (!requested) return
    val owner = LocalLifecycleOwner.current
    val state by SoundStudio.state.collectAsState()
    val direct by BitPerfectOutput.status.collectAsState()
    val mode by AppSettings.bitPerfectMode.collectAsState()
    if (!state.active || state.scene != Scene.BINAURAL || mode != BitPerfectMode.OFF ||
        direct.active || state[Dial.MONO] >= .5f) {
        LaunchedEffect(Unit) { HeadMotion.stop() }
        return
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) HeadMotion.stop()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            if (HeadMotion.enabled.value) HeadMotion.stop()
        }
    }
    LiveCamera()
}

private class TrackingClock {
    var lastFace = SystemClock.elapsedRealtime()
    var lastFrame = 0L
    var busy = false
    var closed = false
    var generation = 0
    val filter = PoseFilter()
}

@Suppress("DEPRECATION")
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
private fun LiveCamera() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = LocalView.current
    val clock = remember(owner) { TrackingClock() }
    val centre by HeadMotion.recenter.collectAsState()
    val light by AppSettings.lightweightMotion.collectAsState()
    val interval by rememberUpdatedState(if (light) 125L else 65L)
    LaunchedEffect(centre, clock) {
        clock.generation++
        clock.filter.reset()
        HeadMotion.pose = null
        HeadMotion.message.value = "Face the screen and hold still to centre."
        clock.lastFace = SystemClock.elapsedRealtime()
    }
    LaunchedEffect(clock) {
        var paused = 0
        while (HeadMotion.enabled.value) {
            delay(250)
            if (!HeadMotion.enabled.value) break
            paused = if (SoundStudio.playing) 0 else paused + 1
            val age = SystemClock.elapsedRealtime() - clock.lastFace
            if (age > 15000 || paused >= 120) {
                HeadMotion.stop("Camera stopped after inactivity. Switch tracking on to resume.")
                break
            }
            if (age > 550) {
                HeadMotion.pose = null
                HeadMotion.message.value = "Waiting for one face · static sound"
            }
        }
    }
    DisposableEffect(owner, view) {
        val executor = ContextCompat.getMainExecutor(context)
        val analysis = ImageAnalysis.Builder().setTargetResolution(Size(640, 480))
            .setTargetRotation(view.display?.rotation ?: 0)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        var provider: ProcessCameraProvider? = null
        var detector: com.google.mlkit.vision.face.FaceDetector? = null
        fun live() = !clock.closed && HeadMotion.enabled.value
        fun fail() {
            if (live()) HeadMotion.stop("Could not start tracking. Check camera access and try again.")
        }
        runCatching {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (live()) runCatching {
                    val camera = future.get()
                    provider = camera
                    val model = FaceDetection.getClient(FaceDetectorOptions.Builder()
                        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                        .setMinFaceSize(.18f).build())
                    detector = model
                    analysis.setAnalyzer(executor) { frame ->
                        val now = SystemClock.elapsedRealtime()
                        val image = frame.image
                        if (image == null || !live() || clock.busy || now - clock.lastFrame < interval) {
                            frame.close()
                            return@setAnalyzer
                        }
                        clock.lastFrame = now
                        clock.busy = true
                        val generation = clock.generation
                        try {
                            val input = InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees)
                            model.process(input).addOnCompleteListener(executor) { task ->
                                try {
                                    if (live() && generation == clock.generation) {
                                        if (!task.isSuccessful) fail()
                                        else {
                                            val face = task.result.singleOrNull()
                                            if (face != null && SystemClock.elapsedRealtime() - now < 500) {
                                                clock.lastFace = now
                                                val pose = clock.filter.sample(face.headEulerAngleY, face.headEulerAngleX)
                                                HeadMotion.pose = pose
                                                HeadMotion.message.value = if (pose == null) "Hold still · centring"
                                                    else "Camera active · tracking head turns and tilt"
                                            }
                                        }
                                    }
                                } finally {
                                    frame.close()
                                    clock.busy = false
                                    if (clock.closed) model.close()
                                }
                            }
                        } catch (_: Exception) {
                            clock.busy = false
                            frame.close()
                            fail()
                        }
                    }
                    camera.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                }.onFailure { fail() }
            }, executor)
        }.onFailure { fail() }
        onDispose {
            clock.closed = true
            HeadMotion.pose = null
            analysis.clearAnalyzer()
            provider?.unbind(analysis)
            if (!clock.busy) detector?.close()
        }
    }
}
