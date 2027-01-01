package com.mochyy.mochymusic.importer

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeChannelParserTest {
    private fun parse(body: String) = YouTubeChannelParser.parse(body, "0", null)

    @Test fun bothChannelsAndGuardedResponse() {
        val rows = parse(")]}'\n" + SWITCHER)
        assertEquals(listOf(null, "113355"), rows.map { it.pageId })
        assertEquals("@ada", rows.first().handle)
        assertEquals("SESSION_A", rows.first().dataSyncId)
        assertEquals("Analytical Engine Radio", rows.last().name)
        assertEquals(rows.last().pageId, parse(SHUFFLED_TOKENS).single().pageId)
        assertTrue(parse(NO_TOKENS).isEmpty())
        assertTrue(parse("{}").isEmpty())
    }

    @Test fun personalOnlyTriggersAlternateRoute() = runBlocking {
        val calls = mutableListOf<Boolean>()
        val rows = discoverChannels("0", null, { parse(SWITCHER).take(1) }) { web ->
            calls.add(web)
            if (web) parse(SWITCHER) else emptyList()
        }
        assertEquals(listOf(false, true), calls)
        assertEquals(listOf(null, "113355"), rows.map { it.pageId })
    }

    @Test fun slowProviderDoesNotBlockCompleteMusicResponse() = runBlocking {
        val stopped = kotlinx.coroutines.CompletableDeferred<Unit>()
        val rows = kotlinx.coroutines.withTimeout(3_000L) {
            discoverChannels("0", null, {
                try { kotlinx.coroutines.awaitCancellation() } finally { stopped.complete(Unit) }
            }) { web ->
                check(!web)
                parse(SWITCHER)
            }
        }
        assertTrue(stopped.isCompleted)
        assertEquals(2, rows.size)
    }

    @Test fun completeProviderSkipsFallbacks() = runBlocking {
        val rows = discoverChannels("0", null, { parse(SWITCHER) }) { error("Unexpected lookup") }
        assertEquals(2, rows.size)
    }

    @Test fun completeResponseStopsEarly() = runBlocking {
        val rows = discoverChannels("0", null, { emptyList() }) { web ->
            check(!web)
            parse(SWITCHER)
        }
        assertEquals(2, rows.size)
    }

    @Test fun ignoresOtherLoginsAndOwners() = runBlocking {
        val other = parse(SHUFFLED_TOKENS).single()
        val rows = discoverChannels("0", "SESSION_A", { listOf(other.copy(authUser = "1", dataSyncId = null)) }) {
            listOf(other)
        }
        assertTrue(rows.isEmpty())
        assertTrue(parse(SWITCHER.replace("113355", "999").replace("true", "false")
            .replace("\"accountName\":", "\"authUser\":\"1\",\"accountName\":")).isEmpty())
    }

    @Test fun selectsOnlyCurrentSection() {
        val other = SWITCHER.replace("113355", "999").replace("true", "false")
        assertEquals(listOf(null, "113355"), parse("[$other,$SWITCHER]").map { it.pageId })
        assertTrue(parse("[$other,$other]").isEmpty())
    }

    private companion object {
        const val SWITCHER = """
        {"data":{"actions":[{"getMultiPageMenuAction":{"menu":{"multiPageMenuRenderer":{
          "sections":[{"accountSectionListRenderer":{"contents":[{"accountItemSectionRenderer":{
            "contents":[
              {"accountItem":{
                "accountName":{"simpleText":"Ada Lovelace"},
                "accountPhoto":{"thumbnails":[{"url":"https://x/s40","width":40}]},
                "isSelected":true,
                "channelHandle":{"simpleText":"@ada"},
                "serviceEndpoint":{"selectActiveIdentityEndpoint":{"supportedTokens":[
                  {"accountSigninToken":{"signinUrl":"https://accounts.google.com/x"}},
                  {"datasyncIdToken":{"datasyncIdToken":"SYNC_PERSONAL||SESSION_A"}}
                ]}}
              }},
              {"accountItem":{
                "accountName":{"runs":[{"text":"Analytical Engine Radio"}]},
                "accountPhoto":{"thumbnails":[{"url":"https://y/s40","width":40}]},
                "isSelected":false,
                "accountByline":{"simpleText":"Brand account"},
                "serviceEndpoint":{"selectActiveIdentityEndpoint":{"supportedTokens":[
                  {"pageIdToken":{"pageId":"113355"}},
                  {"datasyncIdToken":{"datasyncIdToken":"SYNC_BRAND||SESSION_B"}}
                ]}}
              }}
            ]}}]}}]}}}}]}}
        """

        const val SHUFFLED_TOKENS = """
        {"contents":[{"accountItem":{
          "accountName":{"simpleText":"Analytical Engine Radio"},
          "serviceEndpoint":{"selectActiveIdentityEndpoint":{"supportedTokens":[
            {"offlineCacheKeyToken":{"clientCacheKey":"CACHE"}},
            {"datasyncIdToken":{"datasyncIdToken":"SYNC_BRAND||SESSION_B"}},
            {"pageIdToken":{"pageId":"113355"}}
          ]}}
        }}]}
        """

        const val NO_TOKENS = """
        {"contents":[{"accountItem":{
          "accountName":{"simpleText":"Ada Lovelace"},
          "serviceEndpoint":{"signalServiceEndpoint":{"signal":"CLIENT_SIGNAL"}}
        }}]}
        """
    }
}
