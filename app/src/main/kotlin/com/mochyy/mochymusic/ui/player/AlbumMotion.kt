package com.mochyy.mochymusic.ui.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.mochyy.mochymusic.LocalAppContentObscured
import com.mochyy.mochymusic.constants.CanvasThumbnailAnimationKey
import com.mochyy.mochymusic.constants.CanvasWifiOnlyKey
import com.mochyy.mochymusic.ui.utils.AppMotion
import com.mochyy.mochymusic.utils.rememberDataSaverActive
import com.mochyy.mochymusic.utils.rememberPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
internal fun AlbumMotion(
    id: String, title: String, artist: String, duration: Int, atTop: () -> Boolean,
) {
    val context = LocalContext.current
    val enabled = rememberPreference(CanvasThumbnailAnimationKey, defaultValue = true).value
    val wifiOnly = rememberPreference(CanvasWifiOnlyKey, defaultValue = true).value
    if (!enabled || !AppMotion.enabled || rememberDataSaverActive() || id.isBlank() ||
        title.isBlank() || artist.isBlank()) return
    val obscured = LocalAppContentObscured.current
    val active = !obscured.value && atTop()
    var url by remember(id, title, artist, wifiOnly) { mutableStateOf<String?>(null) }
    var resolved by remember(id, title, artist, wifiOnly) { mutableStateOf(false) }
    LaunchedEffect(id, title, artist, wifiOnly, active) {
        if (!active || resolved) return@LaunchedEffect
        delay(420)
        url = try {
            findPlaybackCanvas(context, id, title, artist, wifiOnly, duration.takeIf { it > 0 })
                ?.preferredAnimationUrl
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            null
        }
        resolved = true
    }
    if (active && url != null) {
        CanvasArtworkPlayer(
            primaryUrl = url, fallbackUrl = null, isPlaying = true,
            modifier = Modifier.fillMaxSize(), maxSizePx = 1080,
        )
    }
}
