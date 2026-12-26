package moe.susil.sonora.data.innertube

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InnertubeSessionEpochTest {
    @AfterTest
    fun clearSession() {
        Innertube.cookie = null
        Innertube.selectChannel(null, null)
    }

    @Test
    fun cookieRotationInvalidatesInFlightRequests() {
        Innertube.cookie = "fixture-one"
        val first = Innertube.sessionEpoch
        Innertube.cookie = "fixture-one"
        assertEquals(first, Innertube.sessionEpoch)
        Innertube.cookie = "fixture-two"
        assertTrue(Innertube.sessionEpoch > first)
        val second = Innertube.sessionEpoch
        Innertube.cookie = "fixture-one"
        assertTrue(Innertube.sessionEpoch > second)
    }

    @Test
    fun channelSwitchAdvancesEpochWithoutCookieChange() {
        Innertube.cookie = "fixture-account"
        val first = Innertube.sessionEpoch
        Innertube.selectChannel("fixture-page", "fixture-sync", "1")
        val selected = Innertube.sessionEpoch
        assertTrue(selected > first)
        Innertube.selectChannel("fixture-page", "fixture-sync", "1")
        assertEquals(selected, Innertube.sessionEpoch)
        Innertube.selectChannel("fixture-page", "fixture-sync", "2")
        assertTrue(Innertube.sessionEpoch > selected)
    }

    @Test
    fun adoptedBrowserProfileChangeInvalidatesOldRequest() {
        Innertube.cookie = "fixture-account"
        Innertube.adoptSessionScope("page-a", "sync-a", "0", "visitor-a", "1.0", true)
        val previous = Innertube.sessionEpoch
        Innertube.adoptSessionScope("page-b", "sync-b", "1", "visitor-b", "1.0", true)
        assertTrue(Innertube.sessionEpoch > previous)
    }
}
