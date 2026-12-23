package moe.susil.sonora.widget

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import moe.susil.sonora.AppIcon
import moe.susil.sonora.MainActivity
import moe.susil.sonora.R
import moe.susil.sonora.data.recognition.RecognitionLaunch

/**
 * Non-exported entry point reachable through the app's own immutable widget/tile
 * pending intents and its published launcher shortcut. Never records itself.
 * MainActivity's visible recognition dialog owns all capture and permissions.
 */
class RecognitionEntryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) {
            RecognitionLaunch.open()
        }
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}

internal object RecognitionEntrypoints {
    fun intent(context: Context): Intent =
        Intent(context, RecognitionEntryActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 0x5347, intent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun publishShortcut(context: Context, icon: AppIcon = AppIcon.current(context)) {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) return
        runCatching {
            val manager = context.getSystemService(ShortcutManager::class.java) ?: return
            val activity = ComponentName(context.packageName, "moe.susil.sonora." + icon.alias)
            if (manager.dynamicShortcuts.any { it.id == "recognize-song" && it.activity == activity }) return
            val shortcut = ShortcutInfo.Builder(context, "recognize-song")
                .setActivity(activity)
                .setShortLabel(context.getString(R.string.recognition_shortcut))
                .setLongLabel(context.getString(R.string.recognition_title))
                .setIcon(Icon.createWithResource(context, R.drawable.ic_recognition_mic))
                .setIntent(intent(context))
                .build()
            manager.addDynamicShortcuts(listOf(shortcut))
        }
    }
}

class RecognitionTile : TileService() {
    override fun onStartListening() {
        qsTile?.let { tile ->
            tile.state = if (packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE))
                Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
            tile.updateTile()
        }
    }

    override fun onClick() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) return
        if (isLocked) unlockAndRun { openRecognition() } else openRecognition()
    }

    @Suppress("DEPRECATION")
    private fun openRecognition() {
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(RecognitionEntrypoints.pendingIntent(this))
        } else {
            startActivityAndCollapse(RecognitionEntrypoints.intent(this))
        }
    }
}

class RecognitionWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_recognition).apply {
                setOnClickPendingIntent(R.id.recognition_widget_root, RecognitionEntrypoints.pendingIntent(context))
            }
            manager.updateAppWidget(id, views)
        }
    }
}
