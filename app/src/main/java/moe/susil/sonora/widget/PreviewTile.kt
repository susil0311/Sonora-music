package moe.susil.sonora.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import moe.susil.sonora.MainActivity
import moe.susil.sonora.R

/**
 * Quick Settings tile that opens Sonora straight into Laya-style Preview reels.
 */
class PreviewTileService : TileService() {

    override fun onStartListening() {
        val tile = qsTile ?: return
        tile.state = Tile.STATE_INACTIVE
        tile.label = getString(R.string.preview_tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_preview)
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = Intent(this, MainActivity::class.java)
            .putExtra(PreviewLink.EXTRA_OPEN_PREVIEW, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(
                    this,
                    4102,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

/** Relays Quick Settings tile and launcher shortcut intents to open Preview. */
object PreviewLink {
    const val EXTRA_OPEN_PREVIEW = "sonora.openPreview"

    private val _pending = MutableStateFlow(false)
    val pending: StateFlow<Boolean> = _pending.asStateFlow()

    fun consume(intent: Intent?) {
        if (intent == null || !intent.getBooleanExtra(EXTRA_OPEN_PREVIEW, false)) return
        intent.removeExtra(EXTRA_OPEN_PREVIEW)
        _pending.value = true
    }

    fun clear() {
        _pending.value = false
    }

    /** Publishes the dynamic launcher long-press shortcut for Preview. */
    fun publishShortcut(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(EXTRA_OPEN_PREVIEW, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val shortcut = ShortcutInfo.Builder(context, "open-preview")
            .setShortLabel(context.getString(R.string.preview_shortcut_label))
            .setLongLabel(context.getString(R.string.preview_open))
            .setIcon(Icon.createWithResource(context, R.drawable.ic_shortcut_preview))
            .setIntent(intent)
            .build()
        runCatching { manager.addDynamicShortcuts(listOf(shortcut)) }
    }
}
