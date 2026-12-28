package moe.susil.sonora.ui.onboarding

import android.app.NotificationManager
import android.media.AudioManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import moe.susil.sonora.data.model.Song

class OnboardingWelcomeCueTest {
    @Test
    fun `welcome metadata keeps catalogue credits and fills gaps only for the exact recording`() {
        val original = Song(ONBOARDING_WELCOME_VIDEO_ID, "Track", "", null)
        val other = Song("another", "Wrong", "Other", "other.jpg")
        val fallback = other.copy(videoId = ONBOARDING_WELCOME_VIDEO_ID, artist = "Artist")
        val merged = requireNotNull(mergeWelcomeMetadata(original, fallback))
        assertEquals("Track", merged.title)
        assertEquals("Artist", merged.artist)
        assertEquals("other.jpg", merged.thumbnailUrl)
        assertEquals(WELCOME_ART, mergeWelcomeMetadata(original, other)?.thumbnailUrl)
        assertEquals(fallback, mergeWelcomeMetadata(null, fallback))
        assertEquals(null, mergeWelcomeMetadata(null, other))
    }


    @Test
    fun `only the final card can start or resume welcome audio`() {
        for (page in SoundprintPage.entries) {
            assertEquals(page == SoundprintPage.READY,
                page.canStartWelcomeCue(muted = false, accepted = true, completing = false))
            assertFalse(page.canStartWelcomeCue(muted = true, accepted = true, completing = false))
            assertFalse(page.canStartWelcomeCue(muted = false, accepted = false, completing = false))
            assertFalse(page.canStartWelcomeCue(muted = false, accepted = true, completing = true))
        }
    }

    private fun normalEnv() = WelcomeCueEnvironment(
        alreadyPlayedInSession = false,
        alreadyPlayedPersisted = false,
        ringerMode = AudioManager.RINGER_MODE_NORMAL,
        interruptionFilter = NotificationManager.INTERRUPTION_FILTER_ALL,
        mediaAllowedInPriorityDnd = false,
        musicStreamVolume = 7,
        musicStreamMuted = false,
        otherMusicActive = false,
    )

    @Test
    fun `plays when first run and device allows gentle media playback`() {
        assertTrue(shouldPlayOnboardingWelcomeCue(normalEnv()))
    }

    @Test
    fun `does not replay within same onboarding session or after rotation`() {
        assertFalse(shouldPlayOnboardingWelcomeCue(normalEnv().copy(alreadyPlayedInSession = true)))
    }

    @Test
    fun `does not replay on subsequent app launches once persisted`() {
        assertFalse(shouldPlayOnboardingWelcomeCue(normalEnv().copy(alreadyPlayedPersisted = true)))
    }

    @Test
    fun `honors silent and vibrate ringer modes`() {
        assertFalse(shouldPlayOnboardingWelcomeCue(normalEnv().copy(ringerMode = AudioManager.RINGER_MODE_SILENT)))
        assertFalse(shouldPlayOnboardingWelcomeCue(normalEnv().copy(ringerMode = AudioManager.RINGER_MODE_VIBRATE)))
    }

    @Test
    fun `honors Do Not Disturb filters`() {
        assertFalse(
            shouldPlayOnboardingWelcomeCue(
                normalEnv().copy(interruptionFilter = NotificationManager.INTERRUPTION_FILTER_NONE),
            ),
        )
        assertFalse(
            shouldPlayOnboardingWelcomeCue(
                normalEnv().copy(interruptionFilter = NotificationManager.INTERRUPTION_FILTER_ALARMS),
            ),
        )
        assertFalse(
            shouldPlayOnboardingWelcomeCue(
                normalEnv().copy(
                    interruptionFilter = NotificationManager.INTERRUPTION_FILTER_PRIORITY,
                    mediaAllowedInPriorityDnd = false,
                ),
            ),
        )
        assertTrue(
            shouldPlayOnboardingWelcomeCue(
                normalEnv().copy(
                    interruptionFilter = NotificationManager.INTERRUPTION_FILTER_PRIORITY,
                    mediaAllowedInPriorityDnd = true,
                ),
            ),
        )
    }

    @Test
    fun `honors muted or zero media volume`() {
        assertFalse(shouldPlayOnboardingWelcomeCue(normalEnv().copy(musicStreamVolume = 0)))
        assertFalse(shouldPlayOnboardingWelcomeCue(normalEnv().copy(musicStreamMuted = true)))
    }

    @Test
    fun `does not interrupt existing music playback`() {
        assertFalse(shouldPlayOnboardingWelcomeCue(normalEnv().copy(otherMusicActive = true)))
    }

    @Test
    fun `welcome music streams the requested track from eleven seconds`() {
        assertEquals("dEppEN9N11E", ONBOARDING_WELCOME_VIDEO_ID)
        assertEquals(11_000L, ONBOARDING_WELCOME_START_MS)
    }

    @Test
    fun `welcome and regular playback use the same gain`() {
        assertEquals(1f, WELCOME_CUE_TARGET_VOLUME, 0f)
    }
}
