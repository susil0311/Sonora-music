package moe.susil.sonora.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerMotionPolicyTest {
    @Test fun fullTravelUsesSameTimingAsSleeveCollapse() {
        assertEquals(playerPanelTravelMs(false), queueTravelDurationMs(0f, 1f, false))
        assertEquals(playerPanelTravelMs(true), queueTravelDurationMs(0f, 1f, true))
    }

    @Test fun constrainedProfileShortensTravelWithoutBreakingDragProgress() {
        assertEquals(210, queueTravelDurationMs(0f, 0.5f, false))
        assertEquals(105, queueTravelDurationMs(0f, 0.5f, true))
        assertEquals(105, queueTravelDurationMs(1f, 0.5f, true))
    }

    @Test fun settledPanelsDoNotAnimateAndDurationIsBounded() {
        assertEquals(0, queueTravelDurationMs(1f, 1f, false))
        assertEquals(210, queueTravelDurationMs(-1f, 2f, true))
    }
}
