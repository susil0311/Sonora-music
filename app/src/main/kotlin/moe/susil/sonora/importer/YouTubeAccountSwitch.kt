// YouTubeAccountSwitch.kt

package moe.susil.sonora.importer

import android.content.Context
import androidx.datastore.preferences.core.edit
import moe.susil.sonora.App
import moe.susil.sonora.backend.CatalogBackend
import moe.susil.sonora.constants.AccountChannelHandleKey
import moe.susil.sonora.constants.AccountEmailKey
import moe.susil.sonora.constants.AccountNameKey
import moe.susil.sonora.constants.AuthUserKey
import moe.susil.sonora.constants.DataSyncIdKey
import moe.susil.sonora.constants.PageIdKey
import moe.susil.sonora.constants.YtAccountIsPremiumKey
import com.mochyy.mochymusic.module.catalog.CatalogAccount
import com.mochyy.mochymusic.module.catalog.extractBrandPageId
import com.mochyy.mochymusic.module.catalog.normalizeDataSyncId
import moe.susil.sonora.utils.dataStore

// moves the youtube session onto another channel the same login can act as, saved the way sign in saves it
object YouTubeAccountSwitch {
    suspend fun switchTo(context: Context, account: CatalogAccount) {
        val authUser = account.authUser?.trim()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        val pageId = extractBrandPageId(account.pageId, account.dataSyncId)

        // the backend first, so the account details asked for below already come from the new channel
        authUser?.let { CatalogBackend.authUser = it }
        CatalogBackend.pageId = pageId
        CatalogBackend.dataSyncId = pageId ?: normalizeDataSyncId(account.dataSyncId)
        val info = CatalogBackend.accountInfo().getOrNull()

        context.dataStore.edit { settings ->
            authUser?.let { settings[AuthUserKey] = it }
            if (pageId != null) settings[PageIdKey] = pageId else settings.remove(PageIdKey)
            account.dataSyncId?.let { settings[DataSyncIdKey] = it } ?: settings.remove(DataSyncIdKey)
            settings[AccountNameKey] = info?.name ?: account.name
            settings[AccountEmailKey] = info?.email ?: account.email.orEmpty()
            settings[AccountChannelHandleKey] = info?.channelHandle ?: account.handle.orEmpty()
            info?.isPremium?.let { settings[YtAccountIsPremiumKey] = it } ?: settings.remove(YtAccountIsPremiumKey)
        }
        App.forgetYouTubeSyncState(context)
    }
}
