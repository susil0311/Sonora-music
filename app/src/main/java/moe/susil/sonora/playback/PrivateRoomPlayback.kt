package moe.susil.sonora.playback

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import moe.susil.sonora.data.model.Song

/** A downloaded catalogue item keeps its catalogue ID and is still shareable. */
internal fun isDeviceFileId(id: String?): Boolean =
    id?.let { it.startsWith("content://") || it.startsWith("file://") } == true

internal fun Song.isDeviceFile(): Boolean = isDeviceFileId(videoId)

internal fun needsPrivatePlaybackConfirmation(
    inParty: Boolean,
    selectedId: String?,
    currentId: String?,
): Boolean = inParty && isDeviceFileId(selectedId) && !isDeviceFileId(currentId)

/** Rejoin is explicit: a private selection must not append the room's catalogue tracks. */
internal fun privateDeviceQueue(songs: List<Song>, selectedIndex: Int): Pair<List<Song>, Int> {
    require(songs.getOrNull(selectedIndex)?.isDeviceFile() == true)
    return songs.filter(Song::isDeviceFile) to songs.take(selectedIndex).count(Song::isDeviceFile)
}

internal fun shouldWaitForRoomStart(
    canSync: Boolean,
    clockSynced: Boolean,
    alreadyPlaying: Boolean,
    mediaId: String?,
): Boolean = canSync && clockSynced && !alreadyPlaying && !isDeviceFileId(mediaId)

/** Bound to the room and the exact private track from which the user asked to rejoin. */
internal data class PrivateRoomRejoin(
    val roomCode: String,
    val mediaId: String,
    val entryId: String?,
) {
    fun matches(roomCode: String?, mediaId: String?, entryId: String?): Boolean =
        this.roomCode == roomCode && this.mediaId == mediaId &&
            isDeviceFileId(mediaId) && (this.entryId == null || this.entryId == entryId)
}

/** In-process command from the phone UI to the service-owned room synchronizer. */
internal object PrivateRoomPlayback {
    private val _rejoinRequests = MutableSharedFlow<PrivateRoomRejoin>(extraBufferCapacity = 1)
    val rejoinRequests = _rejoinRequests.asSharedFlow()

    fun requestRejoin(roomCode: String, mediaId: String, entryId: String?) {
        if (isDeviceFileId(mediaId)) _rejoinRequests.tryEmit(PrivateRoomRejoin(roomCode, mediaId, entryId))
    }
}
