// YouTubeAccountSwitch.kt

package com.mochyy.mochymusic.importer

import android.content.Context
import com.mochyy.mochymusic.module.catalog.CatalogAccount

object YouTubeAccountSwitch {
    suspend fun switchTo(context: Context, account: CatalogAccount) {
        YouTubeSessions.channel(context, account)
    }
}
