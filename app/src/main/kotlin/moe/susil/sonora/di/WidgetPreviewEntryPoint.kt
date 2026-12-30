// WidgetPreviewEntryPoint.kt

package moe.susil.sonora.di

import moe.susil.sonora.db.MusicDatabase
import moe.susil.sonora.widget.MochyWidgetManager
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

// the widget style picker isn't injected, it reaches the same drawing code the widgets use through this
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetPreviewEntryPoint {
    fun widgetManager(): MochyWidgetManager

    fun database(): MusicDatabase
}
