package moe.susil.sonora.ui.player

import coil3.PlatformContext
import coil3.Image
import org.jetbrains.skia.Canvas
import kotlinx.coroutines.runBlocking
import coil3.memory.MemoryCache
import moe.susil.sonora.data.model.PLAYER_ART_MEMORY_CACHE_KEY_EXTRA
import moe.susil.sonora.data.model.PLAYER_ART_PX
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class PlayerArtworkHoldOverTest {
    private val previous = MemoryCache.Key("content://media/external/audio/albumart/1")

    @Test
    fun theNextCoverLoadsOverTheLastOne() {
        val art = PlayerArtwork("content://media/external/audio/albumart/2", PlatformContext.INSTANCE, previous)
        assertEquals(previous, art.request.placeholderMemoryCacheKey)
    }

    @Test
    fun playerArtworkUsesAResolutionSpecificMemoryCacheIdentity() {
        val art = PlayerArtwork("content://media/external/audio/albumart/2", PlatformContext.INSTANCE)
        assertEquals(PLAYER_ART_PX.toString(), art.request.memoryCacheKeyExtras[PLAYER_ART_MEMORY_CACHE_KEY_EXTRA])
        // The AutoMix prepared cover builds on the same request, so the player reads its decode.
        val prepared = playerCoverRequest(PlatformContext.INSTANCE, art.url).build()
        assertEquals(prepared.memoryCacheKeyExtras, art.request.memoryCacheKeyExtras)
    }

    @Test
    fun aCoverSkippedBeforeItLoadedPassesTheLastOneOn() {
        val skipped = PlayerArtwork("content://media/external/audio/albumart/2", PlatformContext.INSTANCE, previous)
        assertEquals(previous, skipped.lastCover)
    }

    @Test
    fun theFirstCoverHasNothingToStandOn() {
        val art = PlayerArtwork("content://media/external/audio/albumart/1", PlatformContext.INSTANCE)
        assertNull(art.request.placeholderMemoryCacheKey)
        assertNull(art.lastCover)
    }

    @Test
    fun decodedPreviousCoverSurvivesWithoutACacheEntry() {
        val old = frame()
        val art = PlayerArtwork("cover-b", PlatformContext.INSTANCE, holdOverFrame = old)
        assertTrue(art.hasVisibleCover)
        assertFalse(art.loaded)
        assertSame(old, art.frameForNext)
        assertEquals(0f, art.reveal.value)
    }

    @Test
    fun fastSkipKeepsTheDominantFrameUntilTheIncomingCoverIsVisible() = runBlocking {
        val old = frame()
        val next = frame()
        val art = PlayerArtwork("cover-b", PlatformContext.INSTANCE, holdOverFrame = old)
        art.noteDecodedCover(next, null, duringMix = null)
        assertSame(old, art.frameForNext)
        art.reveal.snapTo(0.75f)
        assertSame(next, art.frameForNext)
        art.releaseHoldOver()
        assertNull(art.previousFrame)
        assertSame(next, art.frameForNext)
    }

    @Test
    fun permanentlyMissingArtworkDoesNotCarryThePreviousCoverForward() {
        val old = frame()
        val art = PlayerArtwork(null, PlatformContext.INSTANCE, previous, old)
        assertNull(art.previousFrame)
        assertNull(art.lastCover)
        assertNull(art.request.placeholderMemoryCacheKey)
        assertFalse(art.hasVisibleCover)
    }

    @Test
    fun finalFailureCanReleaseHeldPixelsWithoutLeavingAStaleCacheKey() {
        val art = PlayerArtwork("missing", PlatformContext.INSTANCE, previous, frame())
        art.releaseHoldOver()
        assertNull(art.lastCover)
        assertNull(art.previousFrame)
        assertFalse(art.hasVisibleCover)
    }

    @Test
    fun autoMixPromotionDoesNotFadeAgain() {
        val incoming = frame()
        val art = PlayerArtwork("cover-b", PlatformContext.INSTANCE, previous, frame())
        art.noteDisplayedCover(incoming)
        assertSame(incoming, art.decodedCover)
        assertSame(incoming, art.frameForNext)
        assertNull(art.previousFrame)
        assertTrue(art.loaded)
    }

    private fun frame() = DecodedAutoMixCover(object : Image {
        override val width = 1
        override val height = 1
        override val size = 4L
        override val shareable = true
        override fun draw(canvas: Canvas) = error("Test checks ownership, not drawing")
    }, null)
}
