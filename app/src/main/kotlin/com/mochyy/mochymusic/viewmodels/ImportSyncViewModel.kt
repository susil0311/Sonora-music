// ImportSyncViewModel.kt

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.App
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.constants.SelectedYtmPlaylistsKey
import com.mochyy.mochymusic.constants.YtSyncHoldKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.importer.ImportOptions
import com.mochyy.mochymusic.importer.ImportProgress
import com.mochyy.mochymusic.importer.LinkImportException
import com.mochyy.mochymusic.importer.LinkImporter
import com.mochyy.mochymusic.importer.MusicImportService
import com.mochyy.mochymusic.importer.MochyCsvExporter
import com.mochyy.mochymusic.importer.ParsedImport
import com.mochyy.mochymusic.importer.YouTubeSyncManager
import com.mochyy.mochymusic.importer.YtSyncState
import com.mochyy.mochymusic.importer.parseImportCsv
import com.mochyy.mochymusic.module.catalog.CatalogAccount
import com.mochyy.mochymusic.module.catalog.extractBrandPageId
import com.mochyy.mochymusic.utils.SyncState
import com.mochyy.mochymusic.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

sealed interface PendingImport {
    data object Idle : PendingImport
    data class Loading(val label: String) : PendingImport
    data class Ready(val parsed: ParsedImport, val sourceLabel: String) : PendingImport
    data class Failed(val message: String) : PendingImport
}

@HiltViewModel
class ImportSyncViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val importService: MusicImportService,
    private val youTubeSync: YouTubeSyncManager,
) : ViewModel() {

    val importProgress: StateFlow<ImportProgress> = importService.progress
    val youTubeState: StateFlow<YtSyncState> = youTubeSync.state
    val liveSyncState: StateFlow<SyncState> = youTubeSync.liveSyncState

    private val _pending = MutableStateFlow<PendingImport>(PendingImport.Idle)
    val pending: StateFlow<PendingImport> = _pending.asStateFlow()

    private val _exportMessage = MutableStateFlow<String?>(null)
    val exportMessage: StateFlow<String?> = _exportMessage.asStateFlow()

    private val _exporting = MutableStateFlow(false)
    val exporting: StateFlow<Boolean> = _exporting.asStateFlow()

    private var loadJob: Job? = null

    fun loadLink(link: String) {
        val source = LinkImporter.detect(link)?.label ?: context.getString(R.string.sweep_ui1_link_source)
        loadJob?.cancel()
        _pending.value = PendingImport.Loading(context.getString(R.string.sweep_ui1_reading_source_playlist, source))
        loadJob = viewModelScope.launch(Dispatchers.IO) {
            _pending.value = try {
                PendingImport.Ready(LinkImporter.fetch(link), source)
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinkImportException) {
                PendingImport.Failed(e.message ?: context.getString(R.string.msg_couldnt_read_link))
            } catch (e: Exception) {
                Timber.e(e, "Link import failed")
                PendingImport.Failed(context.getString(R.string.msg_couldnt_read_link))
            }
        }
    }

    /** [sourceLabel] is only for the review dialog ("Mochy backup", "TuneMyMusic"). */
    fun loadFile(uri: Uri, sourceLabel: String) {
        loadJob?.cancel()
        _pending.value = PendingImport.Loading(context.getString(R.string.sweep_ui1_reading_file))
        loadJob = viewModelScope.launch(Dispatchers.IO) {
            _pending.value = try {
                val size = queryColumn(uri, OpenableColumns.SIZE)?.toLongOrNull()
                if (size != null && size > MAX_CSV_BYTES) {
                    PendingImport.Failed(context.getString(R.string.sweep_ui1_file_too_big))
                } else {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException(context.getString(R.string.sweep_ui1_couldnt_open_file))
                    val fileName = queryColumn(uri, OpenableColumns.DISPLAY_NAME)
                        ?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: context.getString(R.string.imported_playlist)
                    val parsed = parseImportCsv(text, fallbackPlaylistName = fileName)
                    if (parsed.totalSongs == 0 && parsed.totalPlaylists == 0) {
                        PendingImport.Failed(context.getString(R.string.sweep_ui1_no_songs_in_file))
                    } else {
                        PendingImport.Ready(parsed, sourceLabel)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "File import failed")
                PendingImport.Failed(context.getString(R.string.sweep_ui1_couldnt_read_csv))
            }
        }
    }

    /** Something already read elsewhere (an account import) goes straight to the review dialog. */
    fun offer(parsed: ParsedImport, sourceLabel: String) {
        loadJob?.cancel()
        _pending.value = PendingImport.Ready(parsed, sourceLabel)
    }

    fun dismissPending() {
        loadJob?.cancel()
        _pending.value = PendingImport.Idle
    }

    /** False when another import is still running. */
    fun startImport(parsed: ParsedImport, mirrorToYouTube: Boolean): Boolean {
        val started = importService.startImport(parsed, ImportOptions(mirrorToYouTube = mirrorToYouTube))
        if (started) _pending.value = PendingImport.Idle
        return started
    }

    fun cancelImport() = importService.cancel()

    fun clearFinishedImport() = importService.clearFinished()

    fun export(uri: Uri) {
        _exporting.value = true
        _exportMessage.value = context.getString(R.string.import_sync_exporting)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val (csv, summary) = MochyCsvExporter.build(database)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    // the BOM makes Excel read names in any script correctly; our reader skips it
                    out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                    out.write(csv.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException(context.getString(R.string.sweep_ui1_couldnt_write_file))
                _exportMessage.value = context.getString(
                    R.string.sweep_ui1_export_done,
                    summary.likedSongs,
                    summary.playlists,
                    summary.playlistSongs,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Export failed")
                _exportMessage.value = context.getString(
                    R.string.sweep_ui1_export_failed,
                    e.message ?: context.getString(R.string.error_unknown),
                )
            } finally {
                _exporting.value = false
            }
        }
    }

    fun clearExportMessage() {
        _exportMessage.value = null
    }

    fun syncNow() = youTubeSync.syncNow()
    fun pullHistoryNow() = youTubeSync.pullHistoryNow()
    fun uploadLocalPlaylists() = youTubeSync.uploadLocalPlaylists()
    fun undoLastSync(withYouTube: Boolean) = youTubeSync.undoLastSync(withYouTube)
    suspend fun lostLikesCount() = youTubeSync.lostLikesCount()
    fun bringBackLikes() = youTubeSync.bringBackLikes()
    fun clearYouTubeMessage() = youTubeSync.clearMessage()
    fun refreshYouTubeMeta() = youTubeSync.refreshMeta()

    // the channels the youtube login can switch to, null while they're being asked for
    private val _ytAccounts = MutableStateFlow<List<CatalogAccount>?>(null)
    val ytAccounts: StateFlow<List<CatalogAccount>?> = _ytAccounts.asStateFlow()

    // the channel being switched to, so its row can spin and the others wait
    val ytSwitchingTo: StateFlow<CatalogAccount?> = _ytSwitchingTo.asStateFlow()

    // the signed-in channel's picture for the page's header
    private val _ytAvatar = MutableStateFlow<String?>(null)
    val ytAvatar: StateFlow<String?> = _ytAvatar.asStateFlow()

    private var accountJob: Job? = null

    private var loadingLibrary = -1L

    fun loadYouTubeAccounts() = requestYouTubeAccounts(refresh = false)

    fun requestYouTubeAccounts(refresh: Boolean) {
        val library = com.mochyy.mochymusic.importer.YouTubeSessions.libraryChanges.value
        if (accountJob?.isActive == true && loadingLibrary == library && !refresh) return
        accountJob?.cancel()
        loadingLibrary = library
        _ytAccounts.value = null
        accountJob = viewModelScope.launch {
            val accounts = try {
                com.mochyy.mochymusic.importer.YouTubeSessions.discover(context, refresh)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList<CatalogAccount>()
            }
            if (library != com.mochyy.mochymusic.importer.YouTubeSessions.libraryChanges.value) return@launch
            val marked = markCurrent(accounts)
            _ytAccounts.value = marked
            val avatar = marked.firstOrNull { it.selected }?.thumbnailUrl
                ?: withContext(Dispatchers.IO) { CatalogBackend.accountInfo().getOrNull()?.thumbnailUrl }
            if (library == com.mochyy.mochymusic.importer.YouTubeSessions.libraryChanges.value) _ytAvatar.value = avatar
        }
    }

    // youtube's own tick can lag a switch, so the channel the session points at now wins when exactly one matches it
    private fun markCurrent(accounts: List<CatalogAccount>): List<CatalogAccount> {
        val authUser = CatalogBackend.authUser ?: "0"
        val pageId = CatalogBackend.pageId
        val current = accounts.filter { (it.authUser ?: "0") == authUser && extractBrandPageId(it.pageId, it.dataSyncId) == pageId }
        if (current.size != 1) return accounts.map { it.copy(selected = false) }
        return accounts.map { it.copy(selected = it === current.first()) }
    }

    fun switchYouTubeAccount(account: CatalogAccount, onSwitched: () -> Unit) {
        requestSwitch(account, null, onSwitched)
    }

    internal fun switchSavedChannel(channel: com.mochyy.mochymusic.importer.SavedChannel, dismiss: () -> Unit = {}) {
        if (!channel.active) requestSwitch(channel.asAccount(), channel.id, dismiss)
    }

    private fun requestSwitch(account: CatalogAccount, savedId: String?, dismiss: () -> Unit) {
        if (!_ytSwitchingTo.compareAndSet(null, account)) return
        accountJob?.cancel()
        // The sheet can disappear immediately. Session staging moves library work to IO.
        viewModelScope.launch {
            try {
                if (savedId == null) {
                    com.mochyy.mochymusic.importer.YouTubeSessions.channel(context, account)
                } else {
                    com.mochyy.mochymusic.importer.YouTubeSessions.select(context, savedId)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                android.widget.Toast.makeText(context, R.string.yt_login_failed, android.widget.Toast.LENGTH_SHORT).show()
                return@launch
            }
            _ytAccounts.value = null
            _ytAvatar.value = account.thumbnailUrl
            refreshYouTubeMeta()
        }.invokeOnCompletion { _ytSwitchingTo.value = null }
        dismiss()
    }

    fun cleanupDuplicatePlaylists() = youTubeSync.cleanupDuplicates()
    fun clearSyncedContent() = youTubeSync.clearSyncedContent()

    fun resetSelectedPlaylists() {
        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.edit {
                it.remove(SelectedYtmPlaylistsKey)
                it[YtSyncHoldKey] = false
            }
            youTubeSync.refreshMeta()
            youTubeSync.syncNow()
        }
    }

    fun resumePausedSync() {
        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.edit { it[YtSyncHoldKey] = false }
            youTubeSync.syncNow()
        }
    }

    /** Signs out but keeps everything already synced in the library. */
    fun signOut() {
        viewModelScope.launch(Dispatchers.IO) {
            App.forgetAccount(context)
            youTubeSync.refreshMeta()
        }
    }

    private fun queryColumn(uri: Uri, column: String): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
        }
    }.getOrNull()

    companion object {
        // Share one pending selection across sheets and avatar swipes.
        private val _ytSwitchingTo = MutableStateFlow<CatalogAccount?>(null)
        internal val pendingChannel = _ytSwitchingTo.asStateFlow()
        private const val MAX_CSV_BYTES = 40L * 1024 * 1024
    }
}
