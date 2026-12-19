package moe.susil.sonora.ui.rooms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomAmbienceTest {
    private fun allowed(
        enabled: Boolean = true,
        visible: Boolean = true,
        playing: Boolean = true,
        exclusive: Boolean = false,
        party: Boolean = false,
        volume: Float = 0.16f,
    ) = shouldPlayRoomAmbience(enabled, visible, playing, exclusive, party, volume)

    @Test
    fun playsOnlyWhenOptedInAndMusicIsPlayingInTheVisibleRoom() {
        assertTrue(allowed())
        assertFalse(allowed(enabled = false))
        assertFalse(allowed(visible = false))
        assertFalse(allowed(playing = false))
    }

    @Test
    fun respectsExclusiveOutputAndSynchronizedListening() {
        assertFalse(allowed(exclusive = true))
        assertFalse(allowed(party = true))
    }

    @Test
    fun silenceAndInvalidVolumesDoNotOpenAnAudioDecoder() {
        assertFalse(allowed(volume = 0f))
        assertFalse(allowed(volume = -0.1f))
        assertFalse(allowed(volume = Float.NaN))
        assertFalse(allowed(volume = Float.POSITIVE_INFINITY))
    }

    @Test
    fun ambientVolumeCannotExceedQuietOverlayLimit() {
        assertEquals(0f, roomVolume(-1f), 0f)
        assertEquals(0f, roomVolume(Float.NaN), 0f)
        assertEquals(0.16f, roomVolume(0.16f), 0f)
        assertEquals(MAX_ROOM_VOLUME, roomVolume(1f), 0f)
    }
}
