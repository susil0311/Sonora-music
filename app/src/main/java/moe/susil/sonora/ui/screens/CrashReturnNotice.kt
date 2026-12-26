package moe.susil.sonora.ui.screens

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.susil.sonora.ui.personality.MemeCopy

// Process-only flag. A recreation or a trip to the background isn't a crash.
private var checkedPreviousExit = false

@Composable
internal fun CrashReturnNotice(enabled: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !enabled) return
    val app = LocalContext.current.applicationContext
    LaunchedEffect(app) {
        if (checkedPreviousExit) return@LaunchedEffect
        checkedPreviousExit = true
        // Only check the latest exit of this app. No crash reports or traces are read.
        val crashed = withContext(Dispatchers.IO) {
            runCatching {
                val manager = app.getSystemService(ActivityManager::class.java) ?: return@runCatching false
                val previous = manager.getHistoricalProcessExitReasons(app.packageName, 0, 1)
                    .firstOrNull() ?: return@runCatching false
                previous.processName == Application.getProcessName() &&
                    (previous.reason == ApplicationExitInfo.REASON_CRASH ||
                        previous.reason == ApplicationExitInfo.REASON_CRASH_NATIVE)
            }.getOrDefault(false)
        }
        if (crashed) Toast.makeText(app, MemeCopy.RECOVERED, Toast.LENGTH_SHORT).show()
    }
}
