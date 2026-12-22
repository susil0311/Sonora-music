package moe.susil.sonora.widget

import android.content.Context
import moe.susil.sonora.R

internal enum class WidgetPalette(val label: Int, val tint: Int) {
    ARTWORK(R.string.widget_artwork_style, 0x00000000),
    MIDNIGHT(R.string.widget_midnight_style, 0x8830384A.toInt()),
    CRIMSON(R.string.widget_crimson_style, 0x883E091C.toInt()),
}

internal object WidgetAppearance {
    private const val PREFS = "widget_appearance"

    fun get(context: Context): WidgetPalette {
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("palette", null)
        return WidgetPalette.entries.firstOrNull { it.name == name } ?: WidgetPalette.ARTWORK
    }

    fun set(context: Context, palette: WidgetPalette) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("palette", palette.name).apply()
        MediaWidget.refresh(context)
    }
}
