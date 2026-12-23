package moe.susil.sonora.playback

import moe.susil.sonora.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateRoomPlaybackTest {
    private fun song(id: String, downloadedUri: String? = null) =
        Song(videoId = id, title = id, artist = "Artist", thumbnailUrl = null, localUri = downloadedUri)

    @Test fun deviceFilesArePrivateButCatalogueDownloadsRemainShareable() {
        assertTrue(song("content://media/audio/1").isDeviceFile())
        assertTrue(song("file:///music/song.mp3").isDeviceFile())
        assertFalse(song("catalogue123", "file:///downloads/song.m4a").isDeviceFile())
    }

    @Test fun confirmationOnlyOnEnteringPrivatePlaybackInsideARoom() {
        val local = "content://media/audio/1"
        assertTrue(needsPrivatePlaybackConfirmation(true, local, "catalogue123"))
        assertTrue(needsPrivatePlaybackConfirmation(true, local, null))
        assertFalse(needsPrivatePlaybackConfirmation(false, local, "catalogue123"))
        assertFalse(needsPrivatePlaybackConfirmation(true, local, "file:///music/other.flac"))
        assertFalse(needsPrivatePlaybackConfirmation(true, "catalogue123", local))
    }

    @Test fun localFilesNeverWaitForAScheduledRoomResume() {
        assertFalse(shouldWaitForRoomStart(true, true, false, "file:///music/song.mp3"))
        assertFalse(shouldWaitForRoomStart(true, true, false, "content://media/audio/1"))
        assertTrue(shouldWaitForRoomStart(true, true, false, "catalogue123"))
        assertFalse(shouldWaitForRoomStart(false, true, false, "catalogue123"))
        assertFalse(shouldWaitForRoomStart(true, false, false, "catalogue123"))
        assertFalse(shouldWaitForRoomStart(true, true, true, "catalogue123"))
    }

    @Test fun privateQueueExcludesSharedMusicAndPreservesSelectedOccurrence() {
        val local = song("file:///music/song.mp3")
        val songs = listOf(song("catalogue123"), local, song("catalogue456"), local)
        val (queue, index) = privateDeviceQueue(songs, 3)
        assertEquals(listOf(local, local), queue)
        assertEquals(1, index)
    }

    @Test fun staleRejoinCannotReplaceAnotherSongOrAChangedRoom() {
        val local = "content://media/audio/1"
        val request = PrivateRoomRejoin("ROOM1", local, "entry1")
        assertTrue(request.matches("ROOM1", local, "entry1"))
        assertFalse(request.matches("ROOM2", local, "entry1"))
        assertFalse(request.matches("ROOM1", "file:///music/other.mp3", "entry1"))
        assertFalse(request.matches("ROOM1", local, "entry2"))
        assertFalse(request.matches("ROOM1", "catalogue123", "entry1"))
    }
}
