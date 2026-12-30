// YouTubeBrowseViewModel.kt

package moe.susil.sonora.viewmodels

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import moe.susil.sonora.backend.CatalogBackend
import com.mochyy.mochymusic.module.catalog.BrowseResult
import moe.susil.sonora.constants.HideExplicitKey
import moe.susil.sonora.constants.HideVideoSongsKey
import moe.susil.sonora.constants.HideYoutubeShortsKey
import moe.susil.sonora.utils.dataStore
import moe.susil.sonora.utils.get
import moe.susil.sonora.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class YouTubeBrowseViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val browseId = savedStateHandle.get<String>("browseId")
    private val params = savedStateHandle.get<String>("params")

    val result = MutableStateFlow<BrowseResult?>(null)

    init {
        viewModelScope.launch {
            val id = browseId?.takeIf { it.isNotBlank() }
            if (id == null) {
                result.value = BrowseResult(title = null, items = emptyList())
                return@launch
            }
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
            val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, true)
            CatalogBackend
                .browse(id, params)
                .onSuccess {
                    result.value = it
                        .filterExplicit(hideExplicit)
                        .filterVideoSongs(hideVideoSongs)
                        .filterYoutubeShorts(hideYoutubeShorts)
                }.onFailure {
                    reportException(it)
                    result.value = BrowseResult(title = null, items = emptyList())
                }
        }
    }
}
