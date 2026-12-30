// CloudShare.kt

package moe.susil.sonora.link.phone

import android.content.Context
import android.os.Build
import moe.susil.sonora.BuildConfig
import moe.susil.sonora.backup.BackupNames
import moe.susil.sonora.backup.CloudBackupManager
import moe.susil.sonora.backup.CloudBackupSchedule
import moe.susil.sonora.backup.CloudKind
import moe.susil.sonora.constants.CloudBackupAutoKey
import moe.susil.sonora.constants.CloudBackupEveryMinutesKey
import moe.susil.sonora.di.CloudBackupEntryPoint
import moe.susil.sonora.utils.dataStore
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import org.json.JSONObject

// the backup cloud this phone is signed in to, handed to a paired computer so the two keep in step through it while they're apart
internal object CloudShare {
    fun manager(context: Context): CloudBackupManager =
        EntryPointAccessors.fromApplication(context.applicationContext, CloudBackupEntryPoint::class.java).cloudBackupManager()

    // null with no cloud, or one a computer can't sign in to without its own microsoft app
    suspend fun payload(context: Context): JSONObject? {
        val account = manager(context).account.value ?: return null
        if (account.kind == CloudKind.OneDrive) return null
        val prefs = context.dataStore.data.first()
        return JSONObject()
            .put("kind", account.kind.name)
            .put("serverUrl", account.serverUrl)
            .put("username", account.username)
            .put("password", account.password)
            .put("accessToken", account.accessToken)
            .put("refreshToken", account.refreshToken)
            .put("expiresAt", account.expiresAt)
            // dropbox renews a login only for the app that made it, so the computer asks as this one
            .put("appKey", if (account.kind == CloudKind.Dropbox) BuildConfig.DROPBOX_APP_KEY else "")
            .put("auto", prefs[CloudBackupAutoKey] ?: false)
            .put("everyMinutes", everyMinutes(context))
            .put("phone", BackupNames.thisDevice(Build.MODEL))
    }

    suspend fun everyMinutes(context: Context): Int = context.dataStore.data.first()[CloudBackupEveryMinutesKey] ?: CloudBackupSchedule.DefaultEveryMinutes
}
