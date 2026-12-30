package moe.susil.sonora.di

import moe.susil.sonora.importer.ImportHistory
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** for the song menus and swipes, which aren't Hilt view models, to take a phone file out of the library */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface ImportHistoryEntryPoint {
    fun importHistory(): ImportHistory
}
