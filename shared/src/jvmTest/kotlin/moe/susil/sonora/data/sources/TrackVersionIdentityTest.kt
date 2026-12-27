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
            song("Example Recording (Instrumental)") to song(album = "Example Release (BGM)"),
            song("Example Recording (Music Only)") to song(album = "Example Release Background Score"),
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
            listOf("Instrumental", "Instrumental Version", "No Vocals", "Without Vocals", "Inst",
                "BGM", "BGM Version", "Music Only", "Background Score", "Background Music", "No Singing", "Without Voice"),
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
        assertEquals(TrackMatcher.Rejection.RECORDING_ID,
            TrackMatcher.assess(song(isrc = "USABC2400002"), TrackMatcher.targetOf(song(isrc = code))).rejection)
        assertNull(TrackMatcher.bestOfficialAudioForVideo(listOf(song(isrc = "USABC2400002")),
            TrackMatcher.targetOf(song(isrc = code)).copy(isVideo = true)))
    }

    @Test
    fun separateVersionAndAmbiguousReleaseMetadataAreHandledBeforeQuality() {
        val original = song(album = "Example Release", isrc = "USABC2400001")
        val other = song(album = "Other Release", isrc = "USABC2400002")
        val unlabeled = TrackMatcher.targetOf(song())
        assertTrue(TrackMatcher.unambiguousCatalogueRows(listOf(original, other), unlabeled).isEmpty())
        assertEquals(listOf(original), TrackMatcher.unambiguousCatalogueRows(listOf(other, original),
            TrackMatcher.targetOf(song(album = "Example Release"))))
        assertEquals(listOf(original), TrackMatcher.unambiguousCatalogueRows(listOf(other, original),
            TrackMatcher.targetOf(original)))
        assertTrue(TrackMatcher.unambiguousCatalogueRows(listOf(original, other.copy(albumName = original.albumName)), unlabeled).isEmpty())
        assertEquals("BGM", TrackMatcher.withRecordingVersion("", "BGM"))
        assertEquals("Example Recording (BGM)", TrackMatcher.withRecordingVersion("Example Recording", "BGM"))
        assertEquals("Example Recording (BGM)", TrackMatcher.withRecordingVersion("Example Recording (BGM)", "BGM"))
        assertNull(TrackMatcher.score(song(TrackMatcher.withRecordingVersion("Example Recording", "BGM")), unlabeled))
    }

    @Test
    fun ordinaryTitlesAndReleasePackagingStaySelectable() {
        assertNotNull(TrackMatcher.score(song(album = "Party Remixes 2024"), TrackMatcher.targetOf(song())))
        assertNotNull(TrackMatcher.score(song("Example Recording (Original Version)"), TrackMatcher.targetOf(song())))
        assertNotNull(TrackMatcher.score(song("Example Recording (Vocal Version)"), TrackMatcher.targetOf(song())))
        assertNotNull(TrackMatcher.score(song("Karaoke"), TrackMatcher.targetOf(song("Karaoke", album = "Karaoke"))))
        assertNotNull(TrackMatcher.score(song("BGM"), TrackMatcher.targetOf(song("BGM", album = "BGM"))))
        assertNotNull(TrackMatcher.score(song("Example Recording"),
            TrackMatcher.targetOf(song("Example Recording (From \"Background Score\")"))))
        assertNotNull(TrackMatcher.score(song(album = "Original Motion Picture Soundtrack"), TrackMatcher.targetOf(song())))
        assertFalse(TrackMatcher.sameIsrc(TrackMatcher.targetOf(song()), song()))
        assertNotNull(TrackMatcher.score(song("絆ノ奇跡 インスト"), TrackMatcher.targetOf(song("絆ノ奇跡 (Instrumental)"))))
    }

    @Test
    fun soundtrackFromTitleIsReleaseEvidenceWhenAlbumIsMissing() {
        val requested = song("Oru Paarvaiyil (From \"Siva Manasula Sakthi\")").copy(
            artist = "Yuvan Shankar Raja, Na.Muthukumar, Ranjith Govind",
        )
        val target = TrackMatcher.targetOf(requested)
        val original = song("Oru Paarvaiyil", "Siva Manasula Sakthi (Original Motion Picture Soundtrack)", "USABC2400001")
            .copy(artist = "Yuvan Shankar Raja")
        val compilation = original.copy(albumName = "Popular Film Songs", isrc = "USABC2400002")
        val unbracketed = original.copy(albumName = "Siva Manasula Sakthi - Original Motion Picture Soundtrack")
        assertNotNull(TrackMatcher.score(original, target))
        assertFalse(TrackMatcher.hasCorroboratedCredit(target, original.copy(artist = "Different Artist")))
        assertTrue(TrackMatcher.hasCorroboratedCredit(target.copy(album = "Siva Manasula Sakthi"),
            original.copy(artist = "Different Artist")))
        assertTrue(TrackMatcher.score(original, target)!! > TrackMatcher.score(compilation, target)!!)
        assertEquals(listOf(original), TrackMatcher.unambiguousCatalogueRows(listOf(compilation, original), target))
        assertEquals(listOf(unbracketed), TrackMatcher.unambiguousCatalogueRows(listOf(compilation, unbracketed), target))
        assertEquals(listOf(compilation), TrackMatcher.unambiguousCatalogueRows(listOf(original, compilation),
            target.copy(album = compilation.albumName)))
        // An explicit code conflict and an instrumental label are never overridden by the film.
        assertNull(TrackMatcher.score(original, target.copy(isrc = compilation.isrc)))
        assertNull(TrackMatcher.score(original.copy(title = "Oru Paarvaiyil (BGM)"), target))
        assertTrue(TrackMatcher.unambiguousCatalogueRows(listOf(original, original.copy(isrc = "USABC2400003")), target).isEmpty())
        assertTrue(TrackMatcher.unambiguousCatalogueRows(listOf(original, compilation),
            target.copy(title = "Oru Paarvaiyil (From \"Siva Manasula Sakthi\") (From \"Popular Film Songs\")")).isEmpty())
    }

}
