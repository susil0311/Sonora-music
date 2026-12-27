package moe.susil.sonora

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.sources.MusicSource
import moe.susil.sonora.data.sources.SourceHealth
import moe.susil.sonora.data.sources.SourceKind
import moe.susil.sonora.data.sources.SourceResolver
import moe.susil.sonora.data.sources.SourceStream
import moe.susil.sonora.data.sources.StreamFormat
import moe.susil.sonora.data.sources.StreamLengthProbe
import moe.susil.sonora.data.sources.StreamRequest
import moe.susil.sonora.data.sources.TrackMatcher
import moe.susil.sonora.data.sources.addon.AddonStream
import moe.susil.sonora.data.sources.addon.AddonTrack
import moe.susil.sonora.data.sources.module.ModuleSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonMatchingRegressionTest {
    private val target = TrackMatcher.Target("Evening Sky", "Example Artist", 180, "Example Release")

    private fun row(id: String, artist: String = target.artist, album: String? = target.album) = Song(
        videoId = id,
        title = target.title,
        artist = artist,
        thumbnailUrl = null,
        albumName = album,
        durationText = "3:00",
        sourceQuality = "LOSSLESS",
    )

    private class Catalogue(
        override val configId: String = "addon",
        private val results: suspend (String, TrackMatcher.Target?) -> List<Song>,
        private val streams: Map<String, SourceStream>,
        override val kind: SourceKind = SourceKind.ADDON,
    ) : MusicSource {
        override val displayName = configId
        val calls = mutableListOf<Pair<String, Boolean>>()
        override suspend fun health() = SourceHealth.Ok()
        override suspend fun search(
            query: String,
            limit: Int,
            waitForAll: Boolean,
            request: StreamRequest?,
            target: TrackMatcher.Target?,
        ): List<Song> {
            calls += query to (target != null)
            return results(query, target).take(limit)
        }

        override suspend fun stream(trackId: String, request: StreamRequest) = streams[trackId]
    }

    private fun flac(id: String) = SourceStream("https://example.invalid/$id", StreamFormat("flac"), durationSec = 180)
    private fun aac(id: String) = SourceStream("https://example.invalid/$id", StreamFormat("aac", kbps = 320), durationSec = 180)

    @Test
    fun `automatic addon lookup retries the manual protocol and scores rows beyond fifteen`() = runBlocking {
        val source = Catalogue(
            results = { _, hints ->
                if (hints != null) emptyList() else
                    List(18) { i -> row("wrong-$i").copy(title = "Unrelated recording $i") } + row("correct")
            },
            streams = mapOf("correct" to flac("correct")),
        )
        val chosen = SourceResolver.bestAcross(listOf(source), target, StreamRequest.Lossless)
        assertEquals("https://example.invalid/correct", chosen?.second?.url)
        assertTrue(source.calls.first().second)
        assertTrue(source.calls.any { !it.second })
    }

    @Test
    fun `Qobuz cannot prefer a high resolution BGM over the vocal recording`() = runBlocking {
        val bgm = row("bgm").copy(title = "Evening Sky (BGM)", sourceHiRes = true)
        val instrumentalAlbum = row("album").copy(albumName = "Example Release (Music Only)", sourceHiRes = true)
        val original = row("vocal")
        val qobuz = Catalogue(
            kind = SourceKind.QOBUZ_EXTENSION,
            results = { _, _ -> listOf(bgm, instrumentalAlbum, original) },
            streams = mapOf("bgm" to flac("bgm"), "album" to flac("album"), "vocal" to flac("vocal")),
        )
        val chosen = SourceResolver.bestAcross(listOf(qobuz), target, StreamRequest.Lossless)
        assertEquals("https://example.invalid/vocal", chosen?.second?.url)
        val onlyBgm = Catalogue(kind = SourceKind.QOBUZ_EXTENSION, results = { _, _ -> listOf(bgm) },
            streams = mapOf("bgm" to flac("bgm")))
        assertNull(SourceResolver.bestAcross(listOf(onlyBgm), target, StreamRequest.Lossless))
        assertEquals("https://example.invalid/bgm",
            SourceResolver.bestAcross(listOf(onlyBgm), target.copy(title = "Evening Sky (Instrumental)"),
                StreamRequest.Lossless)?.second?.url)
    }

    @Test
    fun `an ambiguous first search cannot be rescued by hiding the competing recording`() = runBlocking {
        val first = row("a").copy(isrc = "USABC1234567")
        val second = row("b").copy(isrc = "USABC1234568")
        val source = Catalogue(
            results = { _, hints -> if (hints != null) listOf(first, second) else listOf(first) },
            streams = mapOf("a" to flac("a"), "b" to flac("b")),
        )
        assertNull(SourceResolver.bestAcross(listOf(source), target, StreamRequest.Lossless))
        assertEquals(1, source.calls.size)
    }

    @Test
    fun `patient lookup does not let a lossy primary answer hide an alternate lossless row`() = runBlocking {
        val source = Catalogue(
            results = { _, hints -> if (hints != null) listOf(row("aac")) else listOf(row("flac")) },
            streams = mapOf("aac" to aac("aac"), "flac" to flac("flac")),
        )
        val chosen = SourceResolver.bestAcross(
            listOf(source), target, StreamRequest.Lossless, waitForAll = true,
            strictLength = true, requireSharedArtist = true,
        )
        assertEquals(true, chosen?.second?.format?.isLossless)
    }

    @Test
    fun `patient timeout retains the already playable same-source fallback`() = runBlocking {
        val source = Catalogue(
            results = { _, hints ->
                if (hints != null) listOf(row("aac")) else { delay(2_000); emptyList() }
            },
            streams = mapOf("aac" to aac("aac")),
        )
        val timedOut = java.util.concurrent.atomic.AtomicBoolean(false)
        val chosen = SourceResolver.bestAcross(
            listOf(source), target, StreamRequest.Lossless, waitForAll = true,
            strictLength = true, timeoutMs = 500,
            onBudgetExhausted = { timedOut.set(true) },
        )
        assertEquals("https://example.invalid/aac", chosen?.second?.url)
        assertTrue(timedOut.get())
    }

    @Test
    fun `definitive empty search does not report deadline exhaustion`() = runBlocking {
        val source = Catalogue(results = { _, _ -> emptyList() }, streams = emptyMap())
        val timedOut = java.util.concurrent.atomic.AtomicBoolean(false)
        assertNull(SourceResolver.bestAcross(
            listOf(source), target, StreamRequest.Lossless, waitForAll = true,
            timeoutMs = 2_000, onBudgetExhausted = { timedOut.set(true) },
        ))
        assertFalse(timedOut.get())
    }

    @Test
    fun `matcher distinguishes upload and soundtrack packaging from alternate recordings`() {
        fun score(title: String, expected: String = target.title) =
            TrackMatcher.score(row("candidate").copy(title = title), target.copy(title = expected))
        assertTrue(score("Evening Sky Official Music Video") != null)
        assertTrue(score("Evening Sky", "Evening Sky (From \"Cover Story\")") != null)
        assertTrue(score("Evening Sky", "Evening Sky (From \"Live Wire\")") != null)
        assertTrue(score("Evening Sky (RMX)", "Evening Sky (Remix Version)") != null)
        assertNull(score("Evening Sky Cover"))
        assertNull(score("Evening Sky Live"))
        assertNull(score("Evening Sky (Karaoke)"))
        assertNull(score("Evening Sky (DJ Blue Remix)", "Evening Sky (DJ Red Remix)"))
        assertTrue(score("Take Cover", "Take Cover") != null)
        assertTrue(score("Let Me Live", "Let Me Live") != null)
        assertNull(score("கல்", "கால்"))
    }

    @Test
    fun `identical recording code and close duration can bridge an omitted remix label only`() {
        val code = "USABC1234567"
        val remix = target.copy(title = "Evening Sky (Remix)", isrc = code)
        val candidate = row("same").copy(isrc = code)
        assertTrue(TrackMatcher.score(candidate, remix) != null)
        assertNull(TrackMatcher.score(candidate.copy(isrc = "USABC1234568"), remix))
        assertNull(TrackMatcher.score(candidate.copy(durationText = "3:10"), remix))
        assertNull(TrackMatcher.score(candidate.copy(title = "Evening Sky (Cover)"), remix))
        assertEquals(TrackMatcher.Rejection.VERSION, TrackMatcher.assess(candidate.copy(title = "Evening Sky Cover"), target).rejection)
    }

    @Test
    fun `direct preference keeps waiting for verified lossless but ordinary startup stays fast`() = runBlocking {
        val quick = Catalogue("quick", { _, _ -> listOf(row("aac")) }, mapOf("aac" to aac("aac")))
        val slow = Catalogue("slow", { _, _ -> delay(100); listOf(row("flac")) }, mapOf("flac" to flac("flac")))
        val fast = SourceResolver.bestAcross(listOf(quick, slow), target, StreamRequest.Lossless)
        assertEquals("quick", fast?.first?.configId)
        val direct = SourceResolver.bestAcross(
            listOf(quick, slow), target, StreamRequest.Lossless,
            preferRequestedTier = true, timeoutMs = 2_000,
        )
        assertEquals("slow", direct?.first?.configId)
    }

    @Test
    fun `composer and singer can match with an independently corroborated release`() = runBlocking {
        val credited = row("same", artist = "Example Singer")
        assertTrue(TrackMatcher.hasCorroboratedCredit(target, credited))
        assertFalse(TrackMatcher.hasCorroboratedCredit(target, credited.copy(albumName = "Unrelated album")))
        val source = Catalogue(results = { _, _ -> listOf(credited) }, streams = mapOf("same" to flac("same")))
        val chosen = SourceResolver.bestAcross(
            listOf(source), target, StreamRequest.Lossless, strictLength = true, requireSharedArtist = true,
        )
        assertEquals(true, chosen?.second?.format?.isLossless)
    }

    @Test
    fun `untimed exact ISRC may be opened but contradictory stream duration is rejected`() = runBlocking {
        val code = "USABC1234567"
        val identified = row("same", artist = "Example Singer").copy(durationText = null, isrc = code)
        val source = Catalogue(
            results = { _, _ -> listOf(identified) },
            streams = mapOf("same" to flac("same").copy(durationSec = 220)),
        )
        val chosen = SourceResolver.bestAcross(
            listOf(source), target.copy(isrc = code), StreamRequest.Lossless,
            strictLength = true, requireSharedArtist = true,
        )
        assertNull(chosen)
    }

    @Test
    fun `direct mode includes both lossless extensions and respects lossy source boundaries`() {
        assertTrue(SourceResolver.directSourceKind(SourceKind.ADDON))
        assertTrue(SourceResolver.directSourceKind(SourceKind.QOBUZ_EXTENSION))
        assertTrue(SourceResolver.directSourceKind(SourceKind.LOSSLESS_FLAC_EXTENSION))
        assertFalse(SourceResolver.directSourceKind(SourceKind.MORNYE_JIOSAAVN))
        assertFalse(SourceResolver.directSourceKind(SourceKind.YOUTUBE))
    }

    @Test
    fun `a lossless provider that supplied a lossy stream is still eligible for a patient upgrade`() {
        val source = Catalogue(results = { _, _ -> emptyList() }, streams = emptyMap())
        assertTrue(SourceResolver.shouldAskForUpgrade(source, source.configId, StreamFormat("aac"), StreamRequest.Lossless))
        assertFalse(SourceResolver.shouldAskForUpgrade(source, source.configId, StreamFormat("flac"), StreamRequest.Lossless))
    }

    @Test
    fun `header based lossless detection requires an explicit codec MIME`() {
        assertEquals("flac", StreamLengthProbe.losslessCodecFromMime("audio/x-flac; charset=binary"))
        assertEquals("alac", StreamLengthProbe.losslessCodecFromMime("audio/alac"))
        assertNull(StreamLengthProbe.losslessCodecFromMime("audio/mp4"))
        assertNull(StreamLengthProbe.losslessCodecFromMime("application/octet-stream"))
    }

    @Test
    fun `separate provider version labels and recording identifiers survive decoding`() {
        val addon = Json.decodeFromString<AddonTrack>("""{"title":"Evening Sky","version":"Music Only","albumVersion":"BGM","isrc":"USABC1234567"}""")
        assertEquals("Music Only", addon.version)
        assertEquals("BGM", addon.albumVersion)
        val module = Json.decodeFromString<ModuleSearchResult>("""{"title":"Evening Sky","version":"BGM","isrc":"USABC1234567"}""")
        assertEquals("BGM", module.version)
        assertEquals("USABC1234567", module.isrc)
        val malformed = Json.decodeFromString<AddonTrack>("""{"title":"Evening Sky","version":42}""")
        assertNull(malformed.version)
        val stream = Json.decodeFromString<AddonStream>("""{"url":"https://example.invalid/track","isrc":"USABC1234568"}""")
        assertTrue(TrackMatcher.conflictingIsrc(addon.isrc, stream.isrc))
    }

    @Test
    fun `addon duration fields tolerate explicitly named milliseconds and invalid optional metadata`() {
        assertEquals(180, AddonTrack(durationMsValue = JsonPrimitive(180_000)).durationSec)
        assertEquals(181, AddonStream(durationValue = JsonPrimitive("181")).durationSec)
        assertEquals(180, AddonStream(durationMsValue = JsonPrimitive("180000")).durationSec)
        assertNull(AddonStream(durationValue = JsonPrimitive("unknown")).durationSec)
    }
}
