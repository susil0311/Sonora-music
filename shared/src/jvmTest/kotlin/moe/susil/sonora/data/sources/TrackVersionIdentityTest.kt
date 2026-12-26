package moe.susil.sonora.data.sources

import moe.susil.sonora.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrackVersionIdentityTest {
    private fun song(
        title: String = "Example Recording",
        album: String? = null,
        isrc: String? = null,
    ) = Song(
        videoId = "example",
        title = title,
        artist = "Example Artist",
        thumbnailUrl = null,
        durationText = "3:20",
        albumName = album,
        isrc = isrc,
    )

    @Test
    fun versionIdentityIsSymmetricEvenAtIdenticalDuration() {
        val tracks = listOf(
            song(),
            song("Example Recording (Instrumental)"),
            song("Example Recording (Karaoke)"),
            song("Example Recording (Backing Track)"),
            song("Example Recording (Vocals Only)"),
            song("Example Recording (Remix)"),
            song("Example Recording (Live)"),
            song("Example Recording (Acoustic)"),
        )
        for ((index, requested) in tracks.withIndex()) {
            for ((otherIndex, candidate) in tracks.withIndex()) {
                val target = TrackMatcher.targetOf(requested)
                val description = "${requested.title} -> ${candidate.title}"
                assertEquals(index == otherIndex, TrackMatcher.score(candidate, target) != null, description)
                assertEquals(
                    index == otherIndex,
                    TrackMatcher.bestOfficialAudioForVideo(listOf(candidate), target.copy(isVideo = true)) != null,
                    "Video fallback: $description",
                )
            }
        }
    }

    @Test
    fun titleAndAlbumVersionLabelsAreInterchangeableInBothDirections() {
        val releases = listOf(
            song("Example Recording (Instrumental)") to song(album = "Example Release Instrumental Edition"),
            song("Example Recording (Karaoke)") to song(album = "Karaoke Hits"),
            song("Example Recording (A Cappella)") to song(album = "Example Release (Vocals Only)"),
        )
        for ((explicit, albumOnly) in releases) {
            assertNotNull(TrackMatcher.score(albumOnly, TrackMatcher.targetOf(explicit)))
            assertNotNull(TrackMatcher.score(explicit, TrackMatcher.targetOf(albumOnly)))
            assertNull(TrackMatcher.score(song(), TrackMatcher.targetOf(albumOnly)))
            assertNull(TrackMatcher.score(albumOnly, TrackMatcher.targetOf(song())))
            assertNull(TrackMatcher.bestOfficialAudioForVideo(listOf(albumOnly), TrackMatcher.targetOf(song())))
            assertNull(TrackMatcher.bestOfficialAudioForVideo(listOf(song()), TrackMatcher.targetOf(albumOnly)))
        }
        val queries = TrackMatcher.queries(TrackMatcher.targetOf(releases.first().second))
        assertTrue(queries.first().contains("instrumental"))
        assertTrue(queries.any { it == "example recording" })
    }

    @Test
    fun aliasesDoNotMakeDifferentTakesInterchangeable() {
        val groups = listOf(
            listOf("Instrumental", "Instrumental Version", "No Vocals", "Without Vocals", "Inst"),
            listOf("Karaoke", "Koraoke", "Karoke", "Karaoke Version", "Karaoke Instrumental", "カラオケ"),
            listOf("A Cappella", "Acapella", "Acappella", "Vocals Only", "Isolated Vocals"),
            listOf("Backing Track", "Backing"),
        )
        for (group in groups) {
            val target = TrackMatcher.targetOf(song("Example Recording (${group.first()})"))
            for (alias in group) {
                assertNotNull(TrackMatcher.score(song("Example Recording ($alias)"), target), alias)
                assertNotNull(TrackMatcher.score(song("Example Recording $alias"), target), "Bare $alias")
                assertNull(TrackMatcher.score(song("Example Recording ($alias)"), TrackMatcher.targetOf(song())), alias)
            }
        }
    }

    @Test
    fun optionalRecordingIdIsEvidenceNotAnOverrideForConflictingVersions() {
        val code = "USABC2400001"
        val target = TrackMatcher.targetOf(song("Example Recording (Instrumental)", isrc = code))
        val unlabeled = song(isrc = "us-abc-24-00001")
        assertNotNull(TrackMatcher.score(unlabeled, target))
        assertTrue(TrackMatcher.sameIsrc(target, unlabeled))
        assertNull(TrackMatcher.score(song(), target))
        assertNull(TrackMatcher.score(song("Example Recording (Karaoke)", isrc = code), target))
        assertNull(TrackMatcher.score(song("Example Recording (Original Version)", isrc = code), target))
        assertNull(TrackMatcher.score(song("Example Recording (Instrumental)", isrc = code), TrackMatcher.targetOf(song(isrc = code))))
        assertNull(TrackMatcher.normalizedIsrc("not-an-isrc"))
        assertEquals(code, TrackMatcher.normalizedIsrc("us-abc-24-00001"))
        // A valid ordinary metadata match works without an identifier.
        assertNotNull(TrackMatcher.score(song(), TrackMatcher.targetOf(song(isrc = code))))
    }

    @Test
    fun ordinaryTitlesAndReleasePackagingStaySelectable() {
        assertNotNull(TrackMatcher.score(song(album = "Party Remixes 2024"), TrackMatcher.targetOf(song())))
        assertNotNull(TrackMatcher.score(song("Example Recording (Original Version)"), TrackMatcher.targetOf(song())))
        assertNotNull(TrackMatcher.score(song("Example Recording (Vocal Version)"), TrackMatcher.targetOf(song())))
        assertNotNull(TrackMatcher.score(song("Karaoke"), TrackMatcher.targetOf(song("Karaoke", album = "Karaoke"))))
        assertFalse(TrackMatcher.sameIsrc(TrackMatcher.targetOf(song()), song()))
        assertNotNull(TrackMatcher.score(song("絆ノ奇跡 インスト"), TrackMatcher.targetOf(song("絆ノ奇跡 (Instrumental)"))))
    }

    @Test
    fun neutralPackagingAndTakeVersionLabelsMatchSymmetrically() {
        val plain = TrackMatcher.targetOf(song())
        assertNotNull(TrackMatcher.score(song("Example Recording (2023 Remastered Version)"), plain))
        assertNotNull(TrackMatcher.score(song("Example Recording (2024 Stereo Mix)"), plain))
        assertNotNull(TrackMatcher.score(song("Example Recording (Film Version)"), plain))
        assertNotNull(TrackMatcher.score(song("Example Recording (Single Edit)"), plain))
        assertNotNull(TrackMatcher.score(song("Example Recording (Remix Version)"), TrackMatcher.targetOf(song("Example Recording (Remix)"))))
        assertNotNull(TrackMatcher.score(song("Example Recording (Acoustic Version)"), TrackMatcher.targetOf(song("Example Recording (Acoustic)"))))
        assertNotNull(TrackMatcher.score(song("Example Recording (Live Version)"), TrackMatcher.targetOf(song("Example Recording (Live)"))))
        assertNotNull(TrackMatcher.score(song("Example Recording (Unplugged Version)"), TrackMatcher.targetOf(song("Example Recording (Unplugged)"))))
        // Different takes and unverified clean editions stay guarded.
        assertNull(TrackMatcher.score(song("Example Recording (Clean Version)"), plain))
        assertNull(TrackMatcher.score(song("Example Recording (2024 Remix)"), plain))
        assertNull(TrackMatcher.score(song("Example Recording (Live Version)"), plain))
    }
}
