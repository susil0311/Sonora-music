package com.mochyy.mochymusic.modules

import com.mochyy.mochymusic.module.jiosaavn.JioSaavnModule
import org.junit.Assert.assertEquals
import org.junit.Test

class SourceOrderTest {
    @Test fun oldOrderGainsMissingSourceBeforeYoutube() {
        val order = SourceModules.completeOrder(listOf("custom", SourceModules.YouTubeId))
        assertEquals(listOf("custom", JioSaavnModule.Id, SourceModules.YouTubeId), order.take(3))
        assertEquals(order, SourceModules.completeOrder(order))
    }

    @Test fun explicitOrderSurvivesRestart() {
        val saved = listOf(SourceModules.YouTubeId, "custom", JioSaavnModule.Id)
        val order = SourceModules.completeOrder(saved)
        assertEquals(saved, order.take(saved.size))
        assertEquals(1, order.count { it == JioSaavnModule.Id })
    }
}
