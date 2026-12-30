// LyricsScreenViewModel.kt

package moe.susil.sonora.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import moe.susil.sonora.db.MusicDatabase
import moe.susil.sonora.db.entities.LyricsEntity
import moe.susil.sonora.lyrics.LyricsHelper
import moe.susil.sonora.models.MediaMetadata
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LyricsScreenViewModel
@Inject
constructor(
    private val lyricsHelper: LyricsHelper,
    // exposed so the lyrics screen can hand it to the translation helper which saves a finished translation against the sogn row
    val database: MusicDatabase,
) : ViewModel() {
    private val requestedIds = mutableSetOf<String>()

    fun ensureLyricsLoaded(mediaMetadata: MediaMetadata) {
        val id = mediaMetadata.id
        if (!requestedIds.add(id)) return

        viewModelScope.launch(Dispatchers.IO) {
            val existing = database.lyrics(id).first()
            // youlyplus once cached syllables split by spaces ("wa nt yo u"), so a copy that still reads that way is fetched again once
            val staleSyllableSplit = existing != null &&
                existing.provider in SyllableFixedProviders &&
                moe.susil.sonora.lyrics.LyricsUtils.isSyllableSplit(existing.lyrics)
            // lyrics kept from a source the app no longer asks are fetched again from the ones it does
            val retiredSource = existing != null && existing.provider in RetiredProviders
            if (existing != null && existing.stillStands() && !staleSyllableSplit && !retiredSource) return@launch

            val lyricsWithProvider = lyricsHelper.getLyrics(mediaMetadata)
            // nothing was asked (offline or packs still loading): allow retry next time and don't poison the 7-day miss cache
            if (!moe.susil.sonora.lyrics.LyricsHelper.shouldCache(lyricsWithProvider)) {
                requestedIds.remove(id)
                return@launch
            }
            database.query {
                upsert(LyricsEntity.fromLookup(id, lyricsWithProvider.lyrics, lyricsWithProvider.provider))
            }
        }
    }
}

private val SyllableFixedProviders = setOf("YouLyPlus")

// sources taken out of the app; what they left in the lyrics cache is replaced the next time it's shown
private val RetiredProviders = setOf("Paxsenix")
