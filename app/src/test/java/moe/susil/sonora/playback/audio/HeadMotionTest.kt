package moe.susil.sonora.playback.audio

import org.junit.Assert.*
import org.junit.Test

class HeadMotionTest {
    @Test fun calibrationRejectsInvalidSamplesAndSuppressesJitter() {
        val filter = PoseFilter()
        assertNull(filter.sample(Float.NaN, 0f))
        repeat(5) { assertNull(filter.sample(6f, -4f)) }
        assertEquals(HeadPose(0f, 0f), filter.sample(7f, -5f))
        val pose = requireNotNull(filter.sample(40f, 25f))
        assertTrue(pose.pan in .01f..0.5f)
        assertTrue(pose.elevation < 0f)
        filter.reset()
        repeat(5) { assertNull(filter.sample(40f, 25f)) }
        assertEquals(HeadPose(0f, 0f), filter.sample(40f, 25f))
    }

    @Test fun yawChangesTheFarEarOnlyInBinauralMode() {
        fun render(scene: Scene, pan: Float): FloatArray {
            val processor = ConsoleProcessor()
            processor.configure(48000, 2)
            HeadMotion.pose = HeadPose(pan, 0f)
            val block = FloatArray(48000) { .25f }
            processor.process(block, block.size, StudioState(enabled = true, scene = scene), false)
            return block
        }
        try {
            val left = render(Scene.BINAURAL, 1f)
            val right = render(Scene.BINAURAL, -1f)
            assertTrue(left[47998] < left[47999])
            assertTrue(right[47998] > right[47999])
            assertArrayEquals(render(Scene.AIR, 0f), render(Scene.AIR, 1f), 0f)
        } finally {
            HeadMotion.stop()
        }
    }
}
