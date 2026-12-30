// ArtistItemsViewModel.kt

package moe.susil.sonora.viewmodels

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import moe.susil.sonora.backend.CatalogBackend
import com.mochyy.mochymusic.module.catalog.BrowseEndpoint
import com.mochyy.mochymusic.module.catalog.filterExplicit
import com.mochyy.mochymusic.module.catalog.filterVideoSongs
import moe.susil.sonora.constants.HideExplicitKey
import moe.susil.sonora.constants.HideVideoSongsKey
import moe.susil.sonora.models.ItemsPage
import moe.susil.sonora.utils.dataStore
import moe.susil.sonora.utils.get
import moe.susil.sonora.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ArtistItemsViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val artistId: String? = savedStateHandle.get<String>("artistId")
    private val browseId = savedStateHandle.get<String>("browseId")!!
    private val params = savedStateHandle.get<String>("params")

    val title = MutableStateFlow("")
    val itemsPage = MutableStateFlow<ItemsPage?>(null)
    val loadFailed = MutableStateFlow(false)
    private var loadingMore = false

    init {
        load()
    }

    fun retry() {
        loadFailed.value = false
        load()
    }

    private fun load() {
        viewModelScope.launch {
            CatalogBackend
                .artistItems(
                    BrowseEndpoint(
                        browseId = browseId,
                        params = params,
                    ),
                ).onSuccess { artistItemsPage ->
                    val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                    val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                    title.value = artistItemsPage.title
                    itemsPage.value =
                        ItemsPage(
                            items = artistItemsPage.items
                                .distinctBy { it.id }
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs),
                            continuation = artistItemsPage.continuation,
                        )
                }.onFailure {
                    loadFailed.value = true
                    reportException(it)
                }
        }
    }

    fun loadMore() {
        // the list asks again on every frame the last row is in view; one page at a time
        if (loadingMore) return
        val oldItemsPage = itemsPage.value ?: return
        val continuation = oldItemsPage.continuation ?: return
        loadingMore = true
        viewModelScope.launch {
            CatalogBackend
                .artistItemsContinuation(continuation)
                .onSuccess { artistItemsContinuationPage ->
                    val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                    val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                    itemsPage.update {
                        ItemsPage(
                            items =
                            (oldItemsPage.items + artistItemsContinuationPage.items)
                                .distinctBy { it.id }
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs),
                            continuation = artistItemsContinuationPage.continuation,
                        )
                    }
                }.onFailure {
                    reportException(it)
                }
            loadingMore = false
        }
    }
}
