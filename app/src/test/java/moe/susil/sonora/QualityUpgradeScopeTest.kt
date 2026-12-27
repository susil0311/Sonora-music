package moe.susil.sonora

import moe.susil.sonora.playback.QualityUpgrade
import moe.susil.sonora.data.sources.SourceResolver
import moe.susil.sonora.data.sources.StreamFormat
import moe.susil.sonora.data.sources.SourceStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How long an upgrade verdict is allowed to stand.
 *
 * `asked` records that a track has had its second look, so the every-five-
 * seconds offer from the cached-track path stops pestering a track already
 * dealt with. That is the right scope *within one playback* and the wrong
 * scope across two: the upgraded bytes live under their own rendition key and
 * the marked item URI goes with the queue entry that carried it, so the next
 * play of the same song reads the base cache entry — the YouTube copy — while
 * the verdict from the previous play says the question is settled.
 *
 * Measured on a device, same process, one session:
 *
 * ```
 *   23:38:28  substituted: 'Gehra Hua' … over YouTube at Dolby Atmos
 *   23:44:07  TIMING track selected: i1o1p_DD6TU (reason=3)   ← Opus, and no lookup at all
 * ```
 */
class QualityUpgradeScopeTest {

    private val mediaId = "i1o1p_DD6TU"

    @Test
    fun `a swap needs buffered audio at and ahead of the current playhead`() {
        assertTrue(QualityUpgrade.bufferCoversSwap(5_000, 17_000, 15_500))
        assertFalse(QualityUpgrade.bufferCoversSwap(5_000, 17_000, 15_501))
        assertFalse(QualityUpgrade.bufferCoversSwap(5_000, 17_000, 4_999))
        assertFalse(QualityUpgrade.bufferCoversSwap(5_000, 17_000, 18_000))
    }

    @Test
    fun `two successive upgrades keep independent source bindings and auditions`() {
        val first = SourceStream("https://example.test/first", StreamFormat(codec = "aac"))
        val second = SourceStream("https://example.test/second", StreamFormat(codec = "flac"))
        val base = "sonora://stream?v=$mediaId&title=song"
        val firstUri = QualityUpgrade.upgradedUri(base, first)
        val secondUri = QualityUpgrade.upgradedUri(firstUri, second)
        val firstTag = firstUri.substringAfter("&q=")
        val secondTag = secondUri.substringAfter("&q=")
        assertEquals(1, QualityUpgrade.upgradeStage(firstTag))
        assertEquals(2, QualityUpgrade.upgradeStage(secondTag))
        assertFalse(QualityUpgrade.isLegacyUpgradeRendition(firstTag))
        assertFalse(QualityUpgrade.isLegacyUpgradeRendition(secondTag))
        assertTrue(QualityUpgrade.isLegacyUpgradeRendition("hifi-1-1234567890abcdef12345678"))
        assertTrue(QualityUpgrade.isLegacyUpgradeRendition("hifi-1-v4-1234567890abcdef12345678"))
        try {
            QualityUpgrade.force(mediaId, firstTag, first)
            QualityUpgrade.force(mediaId, secondTag, second)
            QualityUpgrade.beginAudition(mediaId, secondTag)
            assertFalse(QualityUpgrade.isAuditioning(mediaId, firstTag))
            assertTrue(QualityUpgrade.isAuditioning(mediaId, secondTag))
            assertEquals(first, QualityUpgrade.forcedStream(mediaId, firstTag))
            assertEquals(second, QualityUpgrade.forcedStream(mediaId, secondTag))
            QualityUpgrade.discardCandidate(mediaId, secondTag, second)
            assertEquals(first, QualityUpgrade.forcedStream(mediaId, firstTag))
            assertNull(QualityUpgrade.forcedStream(mediaId, secondTag))
        } finally {
            QualityUpgrade.forget(mediaId)
        }
    }

    @Test
    fun `different urls or headers cannot share the same upgrade cache key`() {
        val base = "sonora://stream?v=$mediaId&title=song"
        val first = SourceStream("https://example.test/one", headers = mapOf("X-Key" to "a"))
        assertEquals(QualityUpgrade.upgradedUri(base, first), QualityUpgrade.upgradedUri(base, first.copy()))
        assertNotEquals(QualityUpgrade.upgradedUri(base, first),
            QualityUpgrade.upgradedUri(base, first.copy(url = "https://example.test/two")))
        assertNotEquals(QualityUpgrade.upgradedUri(base, first),
            QualityUpgrade.upgradedUri(base, first.copy(headers = mapOf("X-Key" to "b"))))
    }

    @Test
    fun `proof bytes adapt to real bitrate with conservative bounds`() {
        assertEquals(64L * 1024, QualityUpgrade.proofByteFloor(80))
        assertEquals(160_000L, QualityUpgrade.proofByteFloor(320))
        assertEquals(1024L * 1024, QualityUpgrade.proofByteFloor(5000))
        assertEquals(1024L * 1024, QualityUpgrade.proofByteFloor(null))
    }

    @Test
    fun `fully buffered short recordings use a lower bounded proof floor`() {
        assertEquals(16L * 1024, QualityUpgrade.proofByteFloor(320, 1_000))
        assertEquals(40_000L, QualityUpgrade.proofByteFloor(320, 10_000))
        assertEquals(160_000L, QualityUpgrade.proofByteFloor(320, 90_000))
        assertEquals(160_000L, QualityUpgrade.proofByteFloor(320))
    }

    @Test
    fun `a fresh play re-opens a verdict reached on the previous one`() {
        QualityUpgrade.markAnsweredForTest(mediaId)
        assertTrue(QualityUpgrade.hasAnsweredFor(mediaId))

        // The item a listener gets by queueing the song again: no marker on it,
        // because the marked URI belonged to the entry that was swapped.
        QualityUpgrade.onPlaybackStarted(mediaId, rendition = null)

        assertFalse(
            "a second play reads the base cache entry, so last play's yes does not describe it",
            QualityUpgrade.hasAnsweredFor(mediaId),
        )
    }

    /**
     * The upgraded item itself must not re-open the question — that would have
     * the swap that just happened searched for all over again. It is refused on
     * its own terms by the marker rule in `couldStillUpgrade`; this only checks
     * that the verdict is left standing for it.
     */
    @Test
    fun `the upgraded item does not re-open its own verdict`() {
        QualityUpgrade.markAnsweredForTest(mediaId)

        QualityUpgrade.onPlaybackStarted(mediaId, rendition = "hifi")

        assertTrue(QualityUpgrade.hasAnsweredFor(mediaId))
    }

    /** A hand-reverted track is playing `q=original`, which is equally not a fresh copy. */
    @Test
    fun `a reverted item does not re-open its own verdict either`() {
        QualityUpgrade.markAnsweredForTest(mediaId)

        QualityUpgrade.onPlaybackStarted(mediaId, rendition = "original")

        assertTrue(QualityUpgrade.hasAnsweredFor(mediaId))
    }

    /** One track's replay says nothing about another's. */
    @Test
    fun `re-opening one track leaves the rest alone`() {
        QualityUpgrade.markAnsweredForTest(mediaId)
        QualityUpgrade.markAnsweredForTest("other")

        QualityUpgrade.onPlaybackStarted(mediaId, rendition = null)

        assertFalse(QualityUpgrade.hasAnsweredFor(mediaId))
        assertTrue(QualityUpgrade.hasAnsweredFor("other"))
    }

    @Test
    fun `only verified top tier formats shorten the source comparison window`() {
        assertTrue(SourceResolver.isStrongUpgrade(StreamFormat(codec = "flac", bitDepth = 24, sampleRateHz = 192_000)))
        assertTrue(SourceResolver.isStrongUpgrade(StreamFormat(codec = "eac3-joc")))
        assertFalse(SourceResolver.isStrongUpgrade(StreamFormat(codec = "flac", bitDepth = 16, sampleRateHz = 44_100)))
        assertFalse(SourceResolver.isStrongUpgrade(StreamFormat(codec = "aac", bitDepth = 24, sampleRateHz = 192_000)))
        assertFalse(SourceResolver.isStrongUpgrade(StreamFormat(codec = "flac")))
    }
}
