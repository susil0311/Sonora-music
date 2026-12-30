// HistoryViewModel.kt

package moe.susil.sonora.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import moe.susil.sonora.backend.CatalogBackend
import com.mochyy.mochymusic.module.catalog.HistoryPage
import moe.susil.sonora.constants.HideVideoSongsKey
import moe.susil.sonora.constants.HistorySource
import moe.susil.sonora.constants.YtPullHistoryKey
import moe.susil.sonora.db.MusicDatabase
import moe.susil.sonora.utils.SyncUtils
import moe.susil.sonora.utils.dataStore
import moe.susil.sonora.utils.get
import moe.susil.sonora.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    val database: MusicDatabase,
    private val syncUtils: SyncUtils,
) : ViewModel() {
    var historySource = MutableStateFlow(HistorySource.LOCAL)

    val historyPage = MutableStateFlow<HistoryPage?>(null)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            if (context.dataStore.get(YtPullHistoryKey, true) && syncUtils.hasYouTubeAccount()) {
                syncUtils.syncHistory()
            }
        }
    }

    val events =
        context.dataStore.data
            .map { it[HideVideoSongsKey] ?: false }
            .distinctUntilChanged()
            .flatMapLatest { hideVideoSongs ->
                // all of it, not just the newest plays: the search, the totals and play all cover the whole history
                database
                    .events()
                    .map { events ->
                        events
                            .filter { !hideVideoSongs || !it.song.song.isVideo }
                            // one group per day, newest first, each headed by its own date
                            .groupBy { it.event.timestamp.toLocalDate() }
                            .toSortedMap(compareByDescending { it })
                            .mapValues { entry ->
                                entry.value.distinctBy { it.song.id }
                            }
                    }
            // null until the first read, so a page can tell loading from never played
            }.flowOn(Dispatchers.Default).stateIn<Map<LocalDate, List<moe.susil.sonora.db.entities.EventWithSong>>?>(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // only fetch remote YouTube history on demand; HistoryScreen reads local synced events directly
    fun fetchRemoteHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            CatalogBackend.musicHistory().onSuccess {
                historyPage.value = it
            }.onFailure {
                reportException(it)
            }
        }
    }
}
