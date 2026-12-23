/*
 * Copyright (C) 2026 Sonora Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */

package moe.susil.sonora.playback.audio

import moe.susil.sonora.data.NerdStats
import moe.susil.sonora.data.TelemetryProvenance
import moe.susil.sonora.data.sources.StreamFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Stats for nerds must describe the stream actually playing: no snapshot from a
 * track that has been replaced, no bitrate borrowed from a stream that was
 * upgraded away from, and no tier guess passed off as a measured figure.
 */
class NerdStatsRegressionTest {

    @Before
    fun setUp() {
        NerdStats.forgetLastSession()
    }

    private fun snapshot(mediaId: String?, mime: String = "audio/opus", kbps: Int? = 160) =
        NerdStats.Snapshot(
            mimeType = mime,
            bitrateKbps = kbps,
            sampleRateHz = 48_000,
            channels = 2,
            mediaId = mediaId,
        )

    // ── Publishing ───────────────────────────────────────────────────────────

    @Test
    fun trackTransition_clearsSnapshotUntilTheNewTrackPublishes() {
        NerdStats.onTrackTransition("trackA")
        assertTrue(NerdStats.publish(snapshot("trackA"), NerdStats.currentGeneration))
        assertNotNull(NerdStats.current.value)

        NerdStats.onTrackTransition("trackB")
        assertNull(NerdStats.current.value)

        assertTrue(NerdStats.publish(snapshot("trackB", "audio/flac", null), NerdStats.currentGeneration))
        assertEquals("trackB", NerdStats.current.value?.mediaId)
    }

    @Test
    fun publishOvertakenByTrackChange_isDropped() {
        NerdStats.onTrackTransition("track1")
        val startedUnder = NerdStats.currentGeneration
        NerdStats.onTrackTransition("track2")

        assertFalse(NerdStats.publish(snapshot("track1"), startedUnder))
        assertNull(NerdStats.current.value)
    }

    @Test
    fun snapshotForAnotherItem_cannotReplaceThePlayingOne() {
        NerdStats.onTrackTransition("playing")
        val gen = NerdStats.currentGeneration
        assertTrue(NerdStats.publish(snapshot("playing", "audio/flac", null), gen))

        // The standby deck's incoming track during a crossfade.
        assertFalse(NerdStats.publish(snapshot("incoming"), gen))
        assertEquals("playing", NerdStats.current.value?.mediaId)
    }

    @Test
    fun forgetLastSession_invalidatesPublishesStartedBeforeIt() {
        NerdStats.onTrackTransition("track")
        val oldGen = NerdStats.currentGeneration
        NerdStats.forgetLastSession()

        assertTrue(NerdStats.currentGeneration > oldGen)
        assertFalse(NerdStats.publish(snapshot("track"), oldGen))
        assertNull(NerdStats.current.value)
    }

    // ── What the resolver recorded survives the transition ───────────────────

    @Test
    fun readAheadDeclaration_survivesTheTrackBecomingCurrent() {
        // The resolver opens the next item before it becomes current.
        NerdStats.onSourceStream("next", StreamFormat(codec = "eac3-joc", kbps = 768), "Addon")
        NerdStats.onStreamPicked("next", 160)

        NerdStats.onTrackTransition("next")

        assertTrue(NerdStats.declaredFormat("next")?.isDolbyAtmos == true)
        assertEquals("Addon", NerdStats.sourceFor("next"))
        assertEquals(160, NerdStats.pickedBitrateKbps("next"))
    }

    // ── Which bitrate describes the stream ───────────────────────────────────

    @Test
    fun losslessUpgradeWithoutABitrate_doesNotInheritThePickedOpus() {
        NerdStats.onStreamPicked("track", 160, "YouTube")
        NerdStats.onSourceStream("track", StreamFormat(codec = "flac", sampleRateHz = 96_000, bitDepth = 24), "Tidal")

        assertNull(NerdStats.sourceBitrate("track") { null })
        assertEquals(4_000 to TelemetryProvenance.MEASURED, NerdStats.sourceBitrate("track") { 4_000 })
    }

    @Test
    fun revertedUpgrade_fallsBackToThePickedStream() {
        NerdStats.onStreamPicked("track", 160, "YouTube")
        NerdStats.onSourceStream("track", StreamFormat(codec = "flac"), "Tidal")

        NerdStats.clearDeclared("track")

        assertEquals(160 to TelemetryProvenance.AUTHORITATIVE, NerdStats.sourceBitrate("track") { null })
    }

    @Test
    fun statedBitrate_isReportedUntilMeasured() {
        NerdStats.onSourceStream("track", StreamFormat(codec = "mp3", kbps = 256), "Addon")

        assertEquals(256 to TelemetryProvenance.REPORTED, NerdStats.sourceBitrate("track") { null })
        assertEquals(129 to TelemetryProvenance.MEASURED, NerdStats.sourceBitrate("track") { 129 })
    }

    @Test
    fun tierGuessedBitrate_givesWayToTheMeasuredOne() {
        // HIGH asked for, nothing stated, server walked down to a 128 copy.
        NerdStats.onStreamPicked("track", 160, "YouTube")
        NerdStats.onSourceStream("track", StreamFormat(codec = "mp3", kbps = 320, kbpsInferred = true), "Addon")

        assertEquals(129 to TelemetryProvenance.MEASURED, NerdStats.sourceBitrate("track") { 129 })
    }

    @Test
    fun tierGuessedBitrate_isNotReportedUntilMeasured() {
        NerdStats.onStreamPicked("track", 160, "YouTube")
        NerdStats.onSourceStream("track", StreamFormat(codec = "mp3", kbps = 320, kbpsInferred = true), "Addon")

        assertNull(NerdStats.sourceBitrate("track") { null })
    }

    @Test
    fun abandonedLosslessClaim_cannotDescribeAnOpusFallback() {
        NerdStats.onSourceStream("track", StreamFormat(codec = "flac", kbps = 1500), "Addon")
        assertNull(NerdStats.sourceBitrate("track", "audio/opus") { null })
    }

    @Test
    fun providerClaim_doesNotConfirmHighQuality() {
        val stats = NerdStats.Snapshot("audio/mp4a-latm", 320, 44_100, 2,
            bitrateProvenance = TelemetryProvenance.REPORTED)
        assertFalse(stats.isHiQuality)
        assertEquals("320 kbps (reported)", stats.encodedBitrateLabel)
    }

    @Test
    fun losslessSourceDepthAndPlaybackDepthAreIndependent() {
        val stats = NerdStats.Snapshot("audio/flac", 382, 44_100, 2,
            bitDepth = 24, pcmDataRateKbps = 2116,
            playbackBitDepth = 16, playbackSampleRateHz = 44_100)
        assertTrue(stats.isLossless)
        assertFalse(stats.isHiRes)
        assertTrue(stats.playbackReduced)
        assertEquals("382 kbps", stats.qualityBitrateLabel)
        assertEquals(2116, stats.pcmDataRateKbps)
        assertEquals("382 kbps", stats.encodedBitrateLabel)
    }

    @Test
    fun unknownFlacBitrate_doesNotSubstitutePcmThroughput() {
        val stats = NerdStats.Snapshot("audio/flac", null, 44_100, 2,
            bitDepth = 16, pcmDataRateKbps = 1411)
        assertNull(stats.qualityBitrateLabel)
        assertEquals(1411, stats.pcmDataRateKbps)
    }

    @Test
    fun genuineHiResWithoutOutputReductionKeepsItsBadge() {
        val stats = NerdStats.Snapshot("audio/flac", 1800, 96_000, 2,
            bitDepth = 24, pcmDataRateKbps = 4608,
            playbackBitDepth = 24, playbackSampleRateHz = 96_000)
        assertTrue(stats.isHiRes)
        assertFalse(stats.playbackReduced)
    }

    @Test
    fun nothingRecorded_usesTheMeasuredSize() {
        assertEquals(170 to TelemetryProvenance.MEASURED, NerdStats.sourceBitrate("cached") { 170 })
        assertNull(NerdStats.sourceBitrate("cached") { null })
    }

    // ── Snapshot labels ──────────────────────────────────────────────────────

    @Test
    fun hiResFollowsTheMeasuredRate() {
        for (rate in listOf(44_100, 48_000, 96_000, 176_400, 192_000)) {
            val s = NerdStats.Snapshot(
                mimeType = "audio/flac",
                bitrateKbps = null,
                sampleRateHz = rate,
                channels = 2,
                bitDepth = 16,
            )
            assertTrue(s.isLossless)
            assertEquals("$rate Hz", rate > 48_000, s.isHiRes)
        }
    }
}
